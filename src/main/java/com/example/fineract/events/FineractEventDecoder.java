package com.example.fineract.events;

import org.apache.avro.Schema;
import org.apache.avro.SchemaNormalization;
import org.apache.avro.generic.GenericData;
import org.apache.avro.generic.GenericDatumReader;
import org.apache.avro.generic.GenericRecord;
import org.apache.avro.generic.GenericDatumWriter;
import org.apache.avro.io.DecoderFactory;
import org.apache.avro.io.EncoderFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * Turns a Kafka message into a {@link FineractEvent}.
 *
 * <p>Fineract writes Avro <em>single-object encoding</em>: two magic bytes,
 * an eight-byte fingerprint of the writer's schema, then the binary payload.
 * The fingerprint is checked rather than skipped — if Fineract's envelope ever
 * changes shape, that turns a silent misparse into a clear failure.
 */
@Component
public class FineractEventDecoder {

    private static final Logger log = LoggerFactory.getLogger(FineractEventDecoder.class);

    /** Avro's single-object encoding marker. */
    private static final byte MAGIC_0 = (byte) 0xC3;
    private static final byte MAGIC_1 = (byte) 0x01;
    private static final int HEADER_LENGTH = 2 + Long.BYTES;

    private final FineractSchemas schemas;
    private final long envelopeFingerprint;

    public FineractEventDecoder(FineractSchemas schemas) {
        this.schemas = schemas;
        this.envelopeFingerprint = SchemaNormalization.parsingFingerprint64(schemas.envelope());
    }

    public FineractEvent decode(byte[] message) {
        GenericRecord envelope = readEnvelope(message);

        String type = string(envelope, "type");
        String category = string(envelope, "category");
        String dataschema = string(envelope, "dataschema");

        GenericRecord payload = readPayload(envelope, dataschema);

        return new FineractEvent(
                (Long) envelope.get("id"),
                string(envelope, "idempotencyKey"),
                type,
                category,
                string(envelope, "tenantId"),
                parseCreatedAt(string(envelope, "createdAt")),
                parseBusinessDate(string(envelope, "businessDate")),
                entityOf(category, payload),
                toJson(payload));
    }

    private GenericRecord readEnvelope(byte[] message) {
        if (message == null || message.length < HEADER_LENGTH) {
            throw new EventDecodingException("Message is too short to be Avro single-object encoded");
        }
        if (message[0] != MAGIC_0 || message[1] != MAGIC_1) {
            throw new EventDecodingException("Message is not Avro single-object encoded");
        }

        long fingerprint = ByteBuffer.wrap(message, 2, Long.BYTES)
                .order(ByteOrder.LITTLE_ENDIAN)
                .getLong();
        if (fingerprint != envelopeFingerprint) {
            throw new EventDecodingException(
                    "Message envelope schema does not match the vendored " + FineractSchemas.ENVELOPE
                            + " — Fineract's schema has changed and the copy in classpath:avro/ is stale");
        }

        return read(schemas.envelope(), message, HEADER_LENGTH, message.length - HEADER_LENGTH);
    }

    /**
     * The payload travels as bytes inside the envelope, named by {@code dataschema}.
     * An unknown schema is survivable: the envelope still says what happened and
     * to which category, so the event is recorded without its detail rather than
     * dropped.
     */
    private GenericRecord readPayload(GenericRecord envelope, String dataschema) {
        Schema schema = schemas.find(dataschema).orElse(null);
        if (schema == null) {
            log.warn("No vendored schema for {}; recording the envelope only", dataschema);
            return null;
        }

        byte[] data = toByteArray((ByteBuffer) envelope.get("data"));
        try {
            // Payloads may or may not carry their own single-object header.
            if (data.length >= HEADER_LENGTH && data[0] == MAGIC_0 && data[1] == MAGIC_1) {
                return read(schema, data, HEADER_LENGTH, data.length - HEADER_LENGTH);
            }
            return read(schema, data, 0, data.length);
        } catch (RuntimeException e) {
            log.warn("Could not decode {} payload; recording the envelope only", dataschema, e);
            return null;
        }
    }

    /**
     * Render the payload as JSON for storage.
     *
     * <p>Avro's own JSON encoding is used rather than {@code toString()}, which is
     * a debugging representation and not guaranteed to parse.
     *
     * <p>Escaped NUL characters are then stripped. Avro writes {@code bytes} and
     * decimal fields as strings whose arbitrary byte values become backslash-u
     * escapes, and PostgreSQL's {@code jsonb} rejects an escaped code point zero
     * outright — it is the one code point the type cannot store. Dropping it
     * costs nothing here (these are numeric fields whose readable form appears
     * elsewhere in the record) and is the difference between storing the payload
     * and losing the event.
     *
     * <p>Note that the escape sequence cannot be written literally in this
     * comment: Java resolves unicode escapes in source text before parsing,
     * comments included.
     */
    private static String toJson(GenericRecord payload) {
        if (payload == null) {
            return null;
        }
        try {
            Schema schema = payload.getSchema();
            var out = new ByteArrayOutputStream();
            var encoder = EncoderFactory.get().jsonEncoder(schema, out);
            new GenericDatumWriter<GenericRecord>(schema).write(payload, encoder);
            encoder.flush();
            return out.toString(java.nio.charset.StandardCharsets.UTF_8).replace("\\u0000", "");
        } catch (IOException | RuntimeException e) {
            log.warn("Could not render {} as JSON; storing the event without its payload",
                    payload.getSchema().getFullName(), e);
            return null;
        }
    }

    private static GenericRecord read(Schema schema, byte[] bytes, int offset, int length) {
        var reader = new GenericDatumReader<GenericRecord>(schema, schema, GenericData.get());
        try {
            return reader.read(null, DecoderFactory.get().binaryDecoder(bytes, offset, length, null));
        } catch (IOException e) {
            throw new EventDecodingException("Failed to decode " + schema.getFullName(), e);
        }
    }

    /**
     * Fields naming the account a payload belongs to, most specific first.
     *
     * <p>Order matters. A transaction payload's own {@code id} is the id of the
     * transaction, not of the account it moved money on — so attributing a
     * deposit to "Savings 10" when 10 is the transaction would silently file it
     * against the wrong account, or against no account at all. Account payloads
     * carry none of these fields and fall through to {@code id}, which for them
     * is correct.
     */
    private static final String[] ACCOUNT_FIELDS = {"accountId", "loanId", "savingsId"};

    /**
     * What the event was about: the account where the payload names one, and
     * otherwise the payload's own id. The envelope's category says which kind of
     * thing that is.
     */
    private static EntityReference entityOf(String category, GenericRecord payload) {
        if (payload == null) {
            return null;
        }
        Schema schema = payload.getSchema();

        for (String field : ACCOUNT_FIELDS) {
            if (schema.getField(field) != null && payload.get(field) instanceof Number number) {
                return EntityReference.of(category, number.longValue());
            }
        }
        if (schema.getField("id") != null && payload.get("id") instanceof Number number) {
            return EntityReference.of(category, number.longValue());
        }
        return null;
    }

    private static String string(GenericRecord record, String field) {
        Object value = record.get(field);
        return value == null ? null : value.toString();
    }

    private static byte[] toByteArray(ByteBuffer buffer) {
        if (buffer == null) {
            return new byte[0];
        }
        ByteBuffer duplicate = buffer.duplicate();
        byte[] bytes = new byte[duplicate.remaining()];
        duplicate.get(bytes);
        return bytes;
    }

    /** Documented as ISO_LOCAL_DATE_TIME in UTC. */
    private static Instant parseCreatedAt(String value) {
        return LocalDateTime.parse(value).toInstant(ZoneOffset.UTC);
    }

    private static LocalDate parseBusinessDate(String value) {
        return value == null || value.isBlank() ? null : LocalDate.parse(value);
    }

    /** Exposed for diagnostics: the fingerprint we expect Fineract to send. */
    long envelopeFingerprint() {
        return envelopeFingerprint;
    }
}
