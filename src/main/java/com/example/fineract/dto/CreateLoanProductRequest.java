package com.example.fineract.dto;

import com.example.fineract.codes.AccountingRule;
import com.example.fineract.codes.AmortizationType;
import com.example.fineract.codes.DaysInMonth;
import com.example.fineract.codes.DaysInYear;
import com.example.fineract.codes.InterestCalculationPeriodType;
import com.example.fineract.codes.InterestRateFrequency;
import com.example.fineract.codes.InterestType;
import com.example.fineract.codes.PeriodFrequency;
import com.example.fineract.codes.TransactionProcessingStrategy;

import java.math.BigDecimal;

/**
 * Body for POST /loanproducts.
 *
 * <p>The code fields are typed; each serialises back to the bare integer or
 * string Fineract expects. {@code isInterestRecalculationEnabled} and
 * {@code daysInMonthType} became mandatory in Fineract 1.9.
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
        PeriodFrequency repaymentFrequencyType,
        BigDecimal interestRatePerPeriod,
        InterestRateFrequency interestRateFrequencyType,
        AmortizationType amortizationType,
        InterestType interestType,
        InterestCalculationPeriodType interestCalculationPeriodType,
        TransactionProcessingStrategy transactionProcessingStrategyCode,
        DaysInYear daysInYearType,
        DaysInMonth daysInMonthType,
        Boolean isInterestRecalculationEnabled,
        AccountingRule accountingRule,
        String dateFormat,
        String locale
) {
}
