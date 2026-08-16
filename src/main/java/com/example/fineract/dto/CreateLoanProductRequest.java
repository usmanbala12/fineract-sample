package com.example.fineract.dto;

import java.math.BigDecimal;

/**
 * Body for POST /loanproducts. Key enum codes:
 *  - repaymentFrequencyType     2 = Months
 *  - interestRateFrequencyType  2 = Per month, 3 = Per year
 *  - amortizationType           1 = Equal installments, 0 = Equal principal
 *  - interestType               0 = Declining balance, 1 = Flat
 *  - interestCalculationPeriodType 1 = Same as repayment period
 *  - daysInYearType             1 = Actual
 *  - daysInMonthType            1 = Actual (must be one of [1, 30])
 *  - isInterestRecalculationEnabled  required from Fineract 1.9 onwards
 *  - accountingRule             1 = None
 *  - transactionProcessingStrategyCode: "mifos-standard-strategy" on Fineract 1.9+
 *    (older builds use the integer field transactionProcessingStrategyId=1).
 */
public record CreateLoanProductRequest(
        String name,
        String shortName,
        String description,
        String currencyCode,
        Integer digitsAfterDecimal,
        Integer inMultiplesOf,
        BigDecimal principal,
        BigDecimal minPrincipal,
        BigDecimal maxPrincipal,
        Integer numberOfRepayments,
        Integer minNumberOfRepayments,
        Integer maxNumberOfRepayments,
        Integer repaymentEvery,
        Integer repaymentFrequencyType,
        BigDecimal interestRatePerPeriod,
        Integer interestRateFrequencyType,
        Integer amortizationType,
        Integer interestType,
        Integer interestCalculationPeriodType,
        String transactionProcessingStrategyCode,
        Integer daysInYearType,
        Integer daysInMonthType,
        Boolean isInterestRecalculationEnabled,
        Integer accountingRule,
        String dateFormat,
        String locale
) {
}
