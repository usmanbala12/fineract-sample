package com.example.fineract.events;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The vendored schemas parse, including their cross-file references.
 *
 * <p>This is the test that fails if someone re-vendors from a newer Fineract
 * without re-resolving the {@code bigdecimal} template, or drops a file that
 * another one names.
 */
class FineractSchemasTest {

    private final FineractSchemas schemas = new FineractSchemas();

    @Test
    void resolvesEveryVendoredSchema() {
        // 95 files, and the loader refuses to finish while any remain unparsed.
        assertThat(schemas.size()).isGreaterThanOrEqualTo(95);
    }

    @Test
    void exposesTheMessageEnvelope() {
        var envelope = schemas.envelope();

        assertThat(envelope.getFullName()).isEqualTo(FineractSchemas.ENVELOPE);
        assertThat(envelope.getFields().stream().map(f -> f.name()))
                .contains("id", "type", "category", "createdAt", "businessDate",
                        "tenantId", "idempotencyKey", "dataschema", "data");
    }

    @Test
    void exposesThePayloadSchemasOurEventsUse() {
        assertThat(schemas.find("org.apache.fineract.avro.client.v1.ClientDataV1")).isPresent();
        assertThat(schemas.find("org.apache.fineract.avro.loan.v1.LoanAccountDataV1")).isPresent();
        assertThat(schemas.find("org.apache.fineract.avro.savings.v1.SavingsAccountDataV1")).isPresent();
    }

    @Test
    void reportsAnUnknownSchemaAsAbsentRatherThanThrowing() {
        assertThat(schemas.find("org.apache.fineract.avro.nope.v1.NotAThingV1")).isEmpty();
    }

    /** Every payload we identify entities from leads with an id field. */
    @Test
    void payloadSchemasLeadWithAnId() {
        for (String name : new String[]{
                "org.apache.fineract.avro.client.v1.ClientDataV1",
                "org.apache.fineract.avro.loan.v1.LoanAccountDataV1",
                "org.apache.fineract.avro.savings.v1.SavingsAccountDataV1"}) {
            assertThat(schemas.find(name).orElseThrow().getField("id"))
                    .as("%s has an id field", name)
                    .isNotNull();
        }
    }
}
