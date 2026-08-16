package com.example.fineract.dto;

import com.example.fineract.codes.AmortizationType;
import com.example.fineract.codes.InterestCalculationPeriodType;
import com.example.fineract.codes.InterestType;
import com.example.fineract.codes.PeriodFrequency;
import com.example.fineract.codes.TransactionProcessingStrategy;

import java.math.BigDecimal;

/** Body for POST /loans — an individual loan application. */
public record CreateLoanRequest(
        Long clientId,
        Long productId,
        String loanType,
        BigDecimal principal,
        Integer loanTermFrequency,
        PeriodFrequency loanTermFrequencyType,
        Integer numberOfRepayments,
        Integer repaymentEvery,
        PeriodFrequency repaymentFrequencyType,
        BigDecimal interestRatePerPeriod,
        AmortizationType amortizationType,
        InterestType interestType,
        InterestCalculationPeriodType interestCalculationPeriodType,
        TransactionProcessingStrategy transactionProcessingStrategyCode,
        String expectedDisbursementDate,
        String submittedOnDate,
        String dateFormat,
        String locale
) {
}
