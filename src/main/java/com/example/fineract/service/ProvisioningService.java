package com.example.fineract.service;

import com.example.fineract.client.FineractApiClient;
import com.example.fineract.client.FineractDates;
import com.example.fineract.dto.CreateLoanProductRequest;
import com.example.fineract.dto.CreateSavingsProductRequest;
import com.example.fineract.codes.AccountingRule;
import com.example.fineract.codes.AmortizationType;
import com.example.fineract.codes.DaysInMonth;
import com.example.fineract.codes.DaysInYear;
import com.example.fineract.codes.InterestCalculationPeriodType;
import com.example.fineract.codes.InterestRateFrequency;
import com.example.fineract.codes.InterestType;
import com.example.fineract.codes.PeriodFrequency;
import com.example.fineract.codes.SavingsCompoundingPeriod;
import com.example.fineract.codes.SavingsDaysInYear;
import com.example.fineract.codes.SavingsInterestCalculationType;
import com.example.fineract.codes.SavingsPostingPeriod;
import com.example.fineract.codes.TransactionProcessingStrategy;
import com.example.fineract.dto.CurrenciesResponse;
import com.example.fineract.idempotency.CommandKey;
import com.example.fineract.dto.ProductSummary;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A fresh Fineract tenant has no products (and may not have your currency
 * enabled). This service makes the demo self-sufficient by creating a savings
 * product and a loan product if they don't already exist — safe to run repeatedly.
 */
@Service
public class ProvisioningService {

    private static final Logger log = LoggerFactory.getLogger(ProvisioningService.class);

    private static final String CURRENCY = "USD";
    private static final String SAVINGS_PRODUCT_NAME = "Basic Savings";
    private static final String LOAN_PRODUCT_NAME = "Basic Loan";

    private static final int CURRENCY_DECIMAL_PLACES = 2;
    private static final int NO_ROUNDING = 0;

    private static final BigDecimal SAVINGS_ANNUAL_RATE = new BigDecimal("5.0");

    private static final BigDecimal LOAN_DEFAULT_PRINCIPAL = new BigDecimal("10000");
    private static final BigDecimal LOAN_MIN_PRINCIPAL = new BigDecimal("1000");
    private static final BigDecimal LOAN_MAX_PRINCIPAL = new BigDecimal("50000");
    private static final BigDecimal LOAN_INTEREST_RATE_PER_MONTH = new BigDecimal("2.0");
    private static final int LOAN_DEFAULT_REPAYMENTS = 12;
    private static final int LOAN_MIN_REPAYMENTS = 1;
    private static final int LOAN_MAX_REPAYMENTS = 24;
    private static final int LOAN_REPAY_EVERY = 1;

    private final FineractApiClient api;

    public ProvisioningService(FineractApiClient api) {
        this.api = api;
    }

    /** Ensure {@code USD} is in the tenant's list of enabled currencies. */
    public void ensureCurrency() {
        CurrenciesResponse current = api.get("/currencies", CurrenciesResponse.class);
        List<String> codes = new ArrayList<>();
        if (current.selectedCurrencyOptions() != null) {
            current.selectedCurrencyOptions().forEach(c -> codes.add(c.code()));
        }
        if (codes.contains(CURRENCY)) {
            log.info("Currency {} already enabled", CURRENCY);
            return;
        }
        codes.add(CURRENCY);
        api.put("/currencies", Map.of("currencies", codes),
                CommandKey.forResource("currency", CURRENCY));
        log.info("Enabled currency {}", CURRENCY);
    }

    /** @return id of the savings product (reused if it already exists). */
    public Long ensureSavingsProduct() {
        return findProductByName("/savingsproducts", SAVINGS_PRODUCT_NAME)
                .orElseGet(this::createSavingsProduct);
    }

    /** @return id of the loan product (reused if it already exists). */
    public Long ensureLoanProduct() {
        return findProductByName("/loanproducts", LOAN_PRODUCT_NAME)
                .orElseGet(this::createLoanProduct);
    }

    private Long createSavingsProduct() {
        var request = new CreateSavingsProductRequest(
                SAVINGS_PRODUCT_NAME,
                "SAV",
                "Basic savings product created by the integration demo",
                CURRENCY,
                CURRENCY_DECIMAL_PLACES,
                NO_ROUNDING,
                SAVINGS_ANNUAL_RATE,
                SavingsCompoundingPeriod.DAILY,
                SavingsPostingPeriod.MONTHLY,
                SavingsInterestCalculationType.DAILY_BALANCE,
                SavingsDaysInYear.DAYS_365,
                AccountingRule.NONE,
                FineractDates.LOCALE
        );
        Long id = api.post("/savingsproducts", request,
                CommandKey.forResource("savings-product", SAVINGS_PRODUCT_NAME)).id();
        log.info("Created savings product id={}", id);
        return id;
    }

    private Long createLoanProduct() {
        var request = new CreateLoanProductRequest(
                LOAN_PRODUCT_NAME,
                "LN",
                "Basic loan product created by the integration demo",
                CURRENCY,
                CURRENCY_DECIMAL_PLACES,
                NO_ROUNDING,
                LOAN_DEFAULT_PRINCIPAL,
                LOAN_MIN_PRINCIPAL,
                LOAN_MAX_PRINCIPAL,
                LOAN_DEFAULT_REPAYMENTS,
                LOAN_MIN_REPAYMENTS,
                LOAN_MAX_REPAYMENTS,
                LOAN_REPAY_EVERY,
                PeriodFrequency.MONTHS,
                LOAN_INTEREST_RATE_PER_MONTH,
                InterestRateFrequency.MONTHS,
                AmortizationType.EQUAL_INSTALLMENTS,
                InterestType.DECLINING_BALANCE,
                InterestCalculationPeriodType.SAME_AS_REPAYMENT_PERIOD,
                TransactionProcessingStrategy.MIFOS_STANDARD,
                DaysInYear.ACTUAL,
                DaysInMonth.ACTUAL,
                false,
                AccountingRule.NONE,
                FineractDates.DATE_FORMAT,
                FineractDates.LOCALE
        );
        Long id = api.post("/loanproducts", request,
                CommandKey.forResource("loan-product", LOAN_PRODUCT_NAME)).id();
        log.info("Created loan product id={}", id);
        return id;
    }

    private java.util.Optional<Long> findProductByName(String path, String name) {
        List<ProductSummary> products =
                api.getList(path, new ParameterizedTypeReference<List<ProductSummary>>() {
                });
        if (products == null) {
            return java.util.Optional.empty();
        }
        return products.stream()
                .filter(p -> name.equals(p.name()))
                .map(ProductSummary::id)
                .findFirst();
    }
}
