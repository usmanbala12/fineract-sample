package com.example.fineract.dto;

import com.example.fineract.codes.AccountingRule;
import com.example.fineract.codes.AmortizationType;
import com.example.fineract.codes.DaysInMonth;
import com.example.fineract.codes.DaysInYear;
import com.example.fineract.codes.InterestCalculationPeriodType;
import com.example.fineract.codes.InterestRateFrequency;
import com.example.fineract.codes.InterestType;
import com.example.fineract.codes.LegalForm;
import com.example.fineract.codes.PeriodFrequency;
import com.example.fineract.codes.TransactionProcessingStrategy;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The request bodies still go over the wire as Fineract expects them.
 *
 * <p>Typing the code fields is only worth doing if it changes nothing outside
 * this codebase. These assertions are the guarantee: bare integers and a bare
 * string, exactly as before.
 */
class RequestSerializationTest {

    private final ObjectMapper mapper = JsonMapper.builder().build();

    private JsonNode serialize(Object request) {
        return mapper.readTree(mapper.writeValueAsString(request));
    }

    @Test
    void clientLegalFormIsAnInteger() {
        JsonNode json = serialize(new CreateClientRequest(
                1L, "Ada", "Lovelace", LegalForm.PERSON, true,
                "01 January 2026", "dd MMMM yyyy", "en"));

        assertThat(json.get("legalFormId").isInt()).isTrue();
        assertThat(json.get("legalFormId").asInt()).isEqualTo(1);
    }

    @Test
    void loanProductCodesAreBareScalars() {
        JsonNode json = serialize(new CreateLoanProductRequest(
                "Basic Loan", "LN", "desc", "USD", 2, 0,
                new BigDecimal("10000"), new BigDecimal("1000"), new BigDecimal("50000"),
                12, 1, 24, 1,
                PeriodFrequency.MONTHS,
                new BigDecimal("2.0"),
                InterestRateFrequency.MONTHS,
                AmortizationType.EQUAL_INSTALLMENTS,
                InterestType.DECLINING_BALANCE,
                InterestCalculationPeriodType.SAME_AS_REPAYMENT_PERIOD,
                TransactionProcessingStrategy.MIFOS_STANDARD,
                DaysInYear.ACTUAL,
                DaysInMonth.ACTUAL,
                false,
                AccountingRule.NONE,
                "dd MMMM yyyy", "en"));

        assertThat(json.get("repaymentFrequencyType").asInt()).isEqualTo(2);
        assertThat(json.get("interestRateFrequencyType").asInt()).isEqualTo(2);
        assertThat(json.get("amortizationType").asInt()).isEqualTo(1);
        assertThat(json.get("interestType").asInt()).isEqualTo(0);
        assertThat(json.get("interestCalculationPeriodType").asInt()).isEqualTo(1);
        assertThat(json.get("daysInYearType").asInt()).isEqualTo(1);
        assertThat(json.get("daysInMonthType").asInt()).isEqualTo(1);
        assertThat(json.get("accountingRule").asInt()).isEqualTo(1);

        // A string code, not an integer — the one exception.
        assertThat(json.get("transactionProcessingStrategyCode").isString()).isTrue();
        assertThat(json.get("transactionProcessingStrategyCode").asString())
                .isEqualTo("mifos-standard-strategy");

        // Mandatory since Fineract 1.9; omitting either fails product creation.
        assertThat(json.has("daysInMonthType")).isTrue();
        assertThat(json.get("isInterestRecalculationEnabled").asBoolean()).isFalse();
    }

    @Test
    void loanApplicationCodesAreBareIntegers() {
        JsonNode json = serialize(new CreateLoanRequest(
                1L, 1L, "individual", new BigDecimal("10000"),
                12, PeriodFrequency.MONTHS, 12, 1, PeriodFrequency.MONTHS,
                new BigDecimal("2.0"),
                AmortizationType.EQUAL_INSTALLMENTS,
                InterestType.DECLINING_BALANCE,
                InterestCalculationPeriodType.SAME_AS_REPAYMENT_PERIOD,
                TransactionProcessingStrategy.MIFOS_STANDARD,
                "01 January 2026", "01 January 2026", "dd MMMM yyyy", "en"));

        assertThat(json.get("loanTermFrequencyType").asInt()).isEqualTo(2);
        assertThat(json.get("repaymentFrequencyType").asInt()).isEqualTo(2);
        assertThat(json.get("amortizationType").asInt()).isEqualTo(1);
        assertThat(json.get("interestType").asInt()).isEqualTo(0);
        assertThat(json.get("interestCalculationPeriodType").asInt()).isEqualTo(1);
    }
}
