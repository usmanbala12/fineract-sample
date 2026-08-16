package com.example.fineract.service;

import com.example.fineract.client.FineractApiClient;
import com.example.fineract.client.FineractDates;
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
                12,   // loan term ...
                2,    // ... in months
                12,   // number of repayments
                1,    // repay every 1 ...
                2,    // ... month
                new BigDecimal("2.0"),
                1,    // amortization: equal installments
                0,    // interest: declining balance
                1,    // interest calc period: same as repayment
                "mifos-standard-strategy",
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
