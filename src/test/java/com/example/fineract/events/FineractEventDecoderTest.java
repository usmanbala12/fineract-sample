package com.example.fineract.events;

import org.apache.avro.Schema;
import org.apache.avro.SchemaNormalization;
import org.apache.avro.generic.GenericData;
import org.apache.avro.generic.GenericDatumWriter;
import org.apache.avro.generic.GenericRecord;
import org.apache.avro.io.EncoderFactory;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Decoding a message the way Fineract writes it: Avro single-object encoding,
 * an envelope, and an Avro payload named by the envelope's {@code dataschema}.
 */
class FineractEventDecoderTest {

    private static final String SAVINGS_TRANSACTION =
            "org.apache.fineract.avro.savings.v1.SavingsAccountTransactionDataV1";
    private static final String CLIENT =
            "org.apache.fineract.avro.client.v1.ClientDataV1";

    private final FineractSchemas schemas = new FineractSchemas();
    private final FineractEventDecoder decoder = new FineractEventDecoder(schemas);

    @Test
    void decodesTheEnvelope() {
        byte[] message = message("ClientCreateBusinessEvent", "Client", CLIENT,
                payload(CLIENT, record -> record.put("id", 11L)));

        FineractEvent event = decoder.decode(message);

        assertThat(event.eventId()).isEqualTo(42L);
        assertThat(event.type()).isEqualTo("ClientCreateBusinessEvent");
        assertThat(event.category()).isEqualTo("Client");
        assertThat(event.tenantId()).isEqualTo("default");
        assertThat(event.idempotencyKey()).isEqualTo("key-42");
        assertThat(event.occurredAt()).isNotNull();
        assertThat(event.businessDate()).isNotNull();
        assertThat(event.payloadJson()).isNotBlank();
    }

    @Test
    void identifiesAnAccountFromItsOwnId() {
        FineractEvent event = decoder.decode(message("ClientCreateBusinessEvent", "Client", CLIENT,
                payload(CLIENT, record -> record.put("id", 11L))));

        assertThat(event.entityReference()).contains(EntityReference.of("Client", 11L));
    }

    /**
     * A transaction's own id identifies the transaction, not the account it moved
     * money on. Reading {@code id} here would file a deposit against a savings
     * account that does not exist — which is exactly what happened before
     * {@code accountId} was preferred.
     */
    @Test
    void attributesATransactionToItsAccountRatherThanToItself() {
        FineractEvent event = decoder.decode(message(
                "SavingsDepositBusinessEvent", "Savings", SAVINGS_TRANSACTION,
                payload(SAVINGS_TRANSACTION, record -> {
                    record.put("id", 10L);          // the transaction
                    record.put("accountId", 9L);    // the account it belongs to
                })));

        assertThat(event.entityReference()).contains(EntityReference.of("Savings", 9L));
    }

    @Test
    void rejectsAMessageThatIsNotSingleObjectEncoded() {
        assertThatThrownBy(() -> decoder.decode(new byte[]{1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11}))
                .isInstanceOf(EventDecodingException.class)
                .hasMessageContaining("not Avro single-object encoded");
    }

    /** A changed envelope must fail loudly rather than be misread field by field. */
    @Test
    void rejectsAMessageWrittenWithADifferentEnvelopeSchema() {
        byte[] message = message("ClientCreateBusinessEvent", "Client", CLIENT,
                payload(CLIENT, record -> record.put("id", 11L)));
        message[3] ^= 0x7F;  // corrupt the schema fingerprint

        assertThatThrownBy(() -> decoder.decode(message))
                .isInstanceOf(EventDecodingException.class)
                .hasMessageContaining("schema has changed");
    }

    /** An unknown payload schema still leaves a usable record of what happened. */
    @Test
    void recordsTheEnvelopeWhenThePayloadSchemaIsUnknown() {
        byte[] message = message("SomethingNewBusinessEvent", "Loan",
                "org.apache.fineract.avro.nope.v1.NotAThingV1", new byte[]{0});

        FineractEvent event = decoder.decode(message);

        assertThat(event.type()).isEqualTo("SomethingNewBusinessEvent");
        assertThat(event.payloadJson()).isNull();
        assertThat(event.entityReference()).isEmpty();
    }

    // --- building messages the way Fineract does -------------------------------

    private byte[] message(String type, String category, String dataschema, byte[] data) {
        Schema envelope = schemas.envelope();
        GenericRecord record = new GenericData.Record(envelope);
        record.put("id", 42L);
        record.put("source", "test");
        record.put("type", type);
        record.put("category", category);
        record.put("createdAt", "2026-08-16T11:33:07.392313");
        record.put("businessDate", "2026-08-16");
        record.put("tenantId", "default");
        record.put("idempotencyKey", "key-42");
        record.put("dataschema", dataschema);
        record.put("data", ByteBuffer.wrap(data));

        byte[] body = serialize(envelope, record);
        long fingerprint = SchemaNormalization.parsingFingerprint64(envelope);

        ByteBuffer buffer = ByteBuffer.allocate(2 + Long.BYTES + body.length);
        buffer.put((byte) 0xC3).put((byte) 0x01);
        buffer.order(ByteOrder.LITTLE_ENDIAN).putLong(fingerprint);
        buffer.put(body);
        return buffer.array();
    }

    /** A payload with only the named fields set; everything else stays null. */
    private byte[] payload(String schemaName, java.util.function.Consumer<GenericRecord> fields) {
        Schema schema = schemas.find(schemaName).orElseThrow();
        GenericRecord record = new GenericData.Record(schema);
        fields.accept(record);
        return serialize(schema, record);
    }

    private static byte[] serialize(Schema schema, GenericRecord record) {
        try {
            var out = new ByteArrayOutputStream();
            var encoder = EncoderFactory.get().binaryEncoder(out, null);
            new GenericDatumWriter<GenericRecord>(schema).write(record, encoder);
            encoder.flush();
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
