package com.example.fineract.codes;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pins each code to the numeric id Fineract actually accepts.
 *
 * <p>The values were read from the running platform's own template endpoints —
 * {@code loanproducts/template}, {@code savingsproducts/template},
 * {@code clients/template} — which enumerate the accepted options. Restating
 * them here turns a wrong constant into a failing test instead of a mis-booked
 * loan, and serialising through Jackson covers the {@code @JsonValue} wiring
 * that keeps the wire format bare integers.
 */
class FineractCodesTest {

    private final ObjectMapper mapper = JsonMapper.builder().build();

    private String json(Object value) {
        return mapper.writeValueAsString(value);
    }

    @Test
    void legalForm() {
        assertThat(json(LegalForm.PERSON)).isEqualTo("1");
        assertThat(json(LegalForm.ENTITY)).isEqualTo("2");
    }

    @Test
    void accountingRule() {
        assertThat(json(AccountingRule.NONE)).isEqualTo("1");
        assertThat(json(AccountingRule.CASH)).isEqualTo("2");
        assertThat(json(AccountingRule.ACCRUAL_PERIODIC)).isEqualTo("3");
        assertThat(json(AccountingRule.ACCRUAL_UPFRONT)).isEqualTo("4");
    }

    @Test
    void amortizationType() {
        assertThat(json(AmortizationType.EQUAL_PRINCIPAL)).isEqualTo("0");
        assertThat(json(AmortizationType.EQUAL_INSTALLMENTS)).isEqualTo("1");
    }

    /** Declining balance is 0 and flat is 1 — the opposite of the common guess. */
    @Test
    void interestType() {
        assertThat(json(InterestType.DECLINING_BALANCE)).isEqualTo("0");
        assertThat(json(InterestType.FLAT)).isEqualTo("1");
    }

    @Test
    void interestCalculationPeriodType() {
        assertThat(json(InterestCalculationPeriodType.DAILY)).isEqualTo("0");
        assertThat(json(InterestCalculationPeriodType.SAME_AS_REPAYMENT_PERIOD)).isEqualTo("1");
    }

    @Test
    void periodFrequency() {
        assertThat(json(PeriodFrequency.DAYS)).isEqualTo("0");
        assertThat(json(PeriodFrequency.WEEKS)).isEqualTo("1");
        assertThat(json(PeriodFrequency.MONTHS)).isEqualTo("2");
        assertThat(json(PeriodFrequency.YEARS)).isEqualTo("3");
    }

    /** Interest rates start at months: there is no per-day rate, hence the separate type. */
    @Test
    void interestRateFrequency() {
        assertThat(json(InterestRateFrequency.MONTHS)).isEqualTo("2");
        assertThat(json(InterestRateFrequency.YEARS)).isEqualTo("3");
        assertThat(json(InterestRateFrequency.WHOLE_TERM)).isEqualTo("4");
    }

    @Test
    void daysInYear() {
        assertThat(json(DaysInYear.ACTUAL)).isEqualTo("1");
        assertThat(json(DaysInYear.DAYS_360)).isEqualTo("360");
        assertThat(json(DaysInYear.DAYS_364)).isEqualTo("364");
        assertThat(json(DaysInYear.DAYS_365)).isEqualTo("365");
    }

    /** 30 is Fineract's "days360" option, not a thirty-day count. */
    @Test
    void daysInMonth() {
        assertThat(json(DaysInMonth.ACTUAL)).isEqualTo("1");
        assertThat(json(DaysInMonth.DAYS_360)).isEqualTo("30");
    }

    @Test
    void savingsPeriods() {
        assertThat(json(SavingsCompoundingPeriod.DAILY)).isEqualTo("1");
        assertThat(json(SavingsCompoundingPeriod.MONTHLY)).isEqualTo("4");
        assertThat(json(SavingsCompoundingPeriod.ANNUAL)).isEqualTo("7");

        assertThat(json(SavingsPostingPeriod.MONTHLY)).isEqualTo("4");
        assertThat(json(SavingsPostingPeriod.ANNIVERSARY_MONTHLY)).isEqualTo("8");
        assertThat(json(SavingsPostingPeriod.ANNIVERSARY_ANNUAL)).isEqualTo("11");
    }

    @Test
    void savingsInterestCalculation() {
        assertThat(json(SavingsInterestCalculationType.DAILY_BALANCE)).isEqualTo("1");
        assertThat(json(SavingsInterestCalculationType.AVERAGE_DAILY_BALANCE)).isEqualTo("2");

        // Savings accepts only the 360/365 conventions — no "actual", unlike loans.
        assertThat(json(SavingsDaysInYear.DAYS_360)).isEqualTo("360");
        assertThat(json(SavingsDaysInYear.DAYS_365)).isEqualTo("365");
    }

    @Test
    void transactionProcessingStrategyIsAStringCode() {
        assertThat(json(TransactionProcessingStrategy.MIFOS_STANDARD))
                .isEqualTo("\"mifos-standard-strategy\"");
        assertThat(json(TransactionProcessingStrategy.EARLY_REPAYMENT))
                .isEqualTo("\"early-repayment-strategy\"");
    }

    @Test
    void tenantDataReferencesAreNotEnums() {
        // Offices and payment types are rows an administrator can add to, not a
        // fixed enumeration — so they are named constants, not enum constants.
        assertThat(OfficeId.HEAD_OFFICE).isEqualTo(1L);
        assertThat(PaymentTypeId.MONEY_TRANSFER).isEqualTo(1L);
    }
}
