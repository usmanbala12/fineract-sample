package com.example.fineract.codes;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * {@code transactionProcessingStrategyCode} — the order a repayment is applied
 * across penalties, fees, interest and principal.
 *
 * <p>A string code since Fineract 1.9; older builds took an integer
 * {@code transactionProcessingStrategyId}. Only the strategies this service has
 * a use for are listed; the platform offers about ten.
 */
public enum TransactionProcessingStrategy {

    /** Penalties, fees, interest, principal — the platform default. */
    MIFOS_STANDARD("mifos-standard-strategy"),

    PRINCIPAL_INTEREST_PENALTIES_FEES("principal-interest-penalties-fees-order-strategy"),

    INTEREST_PRINCIPAL_PENALTIES_FEES("interest-principal-penalties-fees-order-strategy"),

    EARLY_REPAYMENT("early-repayment-strategy");

    private final String code;

    TransactionProcessingStrategy(String code) {
        this.code = code;
    }

    @JsonValue
    public String code() {
        return code;
    }
}
