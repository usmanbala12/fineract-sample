package com.example.fineract.dto;

import com.example.fineract.codes.AccountingRule;
import com.example.fineract.codes.SavingsCompoundingPeriod;
import com.example.fineract.codes.SavingsDaysInYear;
import com.example.fineract.codes.SavingsInterestCalculationType;
import com.example.fineract.codes.SavingsPostingPeriod;

import java.math.BigDecimal;

/** Body for POST /savingsproducts. */
public record CreateSavingsProductRequest(
        String name,
        String shortName,
        String description,
        String currencyCode,
        Integer digitsAfterDecimal,
        Integer inMultiplesOf,
        BigDecimal nominalAnnualInterestRate,
        SavingsCompoundingPeriod interestCompoundingPeriodType,
        SavingsPostingPeriod interestPostingPeriodType,
        SavingsInterestCalculationType interestCalculationType,
        SavingsDaysInYear interestCalculationDaysInYearType,
        AccountingRule accountingRule,
        String locale
) {
}
