package com.example.fineract.codes;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * {@code accountingRule} on a product — how postings reach the general ledger.
 *
 * <p>{@link #NONE} means the product moves balances without producing journal
 * entries. Fine for a demo, wrong for anything that has to reconcile.
 */
public enum AccountingRule {

    NONE(1),
    CASH(2),
    ACCRUAL_PERIODIC(3),
    ACCRUAL_UPFRONT(4);

    private final int id;

    AccountingRule(int id) {
        this.id = id;
    }

    @JsonValue
    public int id() {
        return id;
    }
}
