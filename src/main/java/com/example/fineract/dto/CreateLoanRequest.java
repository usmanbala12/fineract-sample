package com.example.fineract.dto;

import java.math.BigDecimal;

/**
 * Body for POST /loans (an individual loan application).
 * {@code loanType} = "individual". {@code loanTermFrequencyType} follows the
 * same enum as repaymentFrequencyType (2 = Months).
 */
public record CreateLoanRequest(
        Long clientId,
        Long productId,
        String loanType,
        BigDecimal principal,
        Integer loanTermFrequency,
        Integer loanTermFrequencyType,
        Integer numberOfRepayments,
        Integer repaymentEvery,
        Integer repaymentFrequencyType,
        BigDecimal interestRatePerPeriod,
        Integer amortizationType,
        Integer interestType,
        Integer interestCalculationPeriodType,
        String transactionProcessingStrategyCode,
        String expectedDisbursementDate,
        String submittedOnDate,
        String dateFormat,
        String locale
) {
}
