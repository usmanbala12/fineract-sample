/**
 * Fineract's enumerated request codes, as types.
 *
 * <p>Fineract's API takes these as bare integers: {@code "amortizationType": 1},
 * {@code "interestType": 0}. Passing them around as {@code Integer} makes every
 * call site a comment away from being wrong, and puts nothing between a typo and
 * a mis-booked loan.
 *
 * <p>Each constant's numeric id was read from the running platform's own
 * {@code /template} endpoints — {@code loanproducts/template},
 * {@code savingsproducts/template}, {@code clients/template} — which enumerate
 * the accepted options. {@code FineractCodesTest} pins them so a wrong value
 * fails a test rather than a disbursement.
 *
 * <p>Each enum serialises back to its raw id via {@code @JsonValue}, so the wire
 * format is unchanged; the typing exists only on this side of the boundary.
 */
package com.example.fineract.codes;
