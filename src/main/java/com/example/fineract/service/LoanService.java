package com.example.fineract.service;

import com.example.fineract.client.FineractApiClient;
import com.example.fineract.client.FineractDates;
import com.example.fineract.codes.AmortizationType;
import com.example.fineract.codes.InterestCalculationPeriodType;
import com.example.fineract.codes.InterestType;
import com.example.fineract.codes.PeriodFrequency;
import com.example.fineract.codes.TransactionProcessingStrategy;
import com.example.fineract.dto.CreateLoanRequest;
import com.example.fineract.idempotency.CommandKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Loan commands.
 *
 * <p>Split one-command-per-method for the same reason as {@link SavingsService}:
 * disbursement moves money, so the orchestrator must be able to record that the
 * application and the approval already happened before it attempts one.
 */
@Service
public class LoanService {

    private static final Logger log = LoggerFactory.getLogger(LoanService.class);

    static final BigDecimal PRINCIPAL = new BigDecimal("10000");

    private static final int TERM_MONTHS = 12;
    private static final int NUMBER_OF_REPAYMENTS = 12;
    private static final int REPAY_EVERY = 1;
    private static final BigDecimal INTEREST_RATE_PER_MONTH = new BigDecimal("2.0");

    private final FineractApiClient api;

    public LoanService(FineractApiClient api) {
        this.api = api;
    }

    /** Submit the loan application. Nothing is owed and nothing has moved yet. */
    public Long apply(Long clientId, Long productId, CommandKey key) {
        var request = new CreateLoanRequest(
                clientId,
                productId,
                "individual",
                PRINCIPAL,
                TERM_MONTHS,
                PeriodFrequency.MONTHS,
                NUMBER_OF_REPAYMENTS,
                REPAY_EVERY,
                PeriodFrequency.MONTHS,
                INTEREST_RATE_PER_MONTH,
                AmortizationType.EQUAL_INSTALLMENTS,
                InterestType.DECLINING_BALANCE,
                InterestCalculationPeriodType.SAME_AS_REPAYMENT_PERIOD,
                TransactionProcessingStrategy.MIFOS_STANDARD,
                FineractDates.today(),
                FineractDates.today(),
                FineractDates.DATE_FORMAT,
                FineractDates.LOCALE
        );
        Long loanId = api.post("/loans", request, key).id();
        log.info("Created loan application id={} for client {}", loanId, clientId);
        return loanId;
    }

    public void approve(Long loanId, CommandKey key) {
        api.command("/loans/" + loanId, "approve",
                Map.of("approvedOnDate", FineractDates.today(),
                        "dateFormat", FineractDates.DATE_FORMAT,
                        "locale", FineractDates.LOCALE), key);
        log.info("Approved loan id={}", loanId);
    }

    /** Moves money. The orchestrator must have recorded {@code LOAN_APPROVED} first. */
    public void disburse(Long loanId, CommandKey key) {
        api.command("/loans/" + loanId, "disburse",
                Map.of("actualDisbursementDate", FineractDates.today(),
                        "transactionAmount", PRINCIPAL,
                        "dateFormat", FineractDates.DATE_FORMAT,
                        "locale", FineractDates.LOCALE), key);
        log.info("Disbursed loan id={} principal={}", loanId, PRINCIPAL);
    }
}
