package com.example.fineract.dto;

import java.math.BigDecimal;

/**
 * Body for POST /savingsproducts. The *Type fields are Fineract enum codes:
 *  - interestCompoundingPeriodType 1 = Daily
 *  - interestPostingPeriodType     4 = Monthly
 *  - interestCalculationType       1 = Daily balance
 *  - interestCalculationDaysInYearType 365
 *  - accountingRule                1 = None (no GL wiring needed)
 */
public record CreateSavingsProductRequest(
        String name,
        String shortName,
        String description,
        String currencyCode,
        Integer digitsAfterDecimal,
        Integer inMultiplesOf,
        BigDecimal nominalAnnualInterestRate,
        Integer interestCompoundingPeriodType,
        Integer interestPostingPeriodType,
        Integer interestCalculationType,
        Integer interestCalculationDaysInYearType,
        Integer accountingRule,
        String locale
) {
}
