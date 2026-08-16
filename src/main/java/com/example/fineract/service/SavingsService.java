package com.example.fineract.service;

import com.example.fineract.client.FineractApiClient;
import com.example.fineract.client.FineractDates;
import com.example.fineract.dto.CreateSavingsAccountRequest;
import com.example.fineract.idempotency.CommandKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Savings account commands.
 *
 * <p>Each method issues exactly one Fineract command. They are deliberately not
 * bundled into a single "open and activate" call: the orchestrator records
 * progress between them, and a step it cannot observe is a step it cannot resume.
 */
@Service
public class SavingsService {

    private static final Logger log = LoggerFactory.getLogger(SavingsService.class);

    /**
     * "Money Transfer", the non-system payment type every tenant is seeded with.
     * Fineract requires a payment type on savings transactions.
     */
    private static final long MONEY_TRANSFER_PAYMENT_TYPE_ID = 1L;

    private final FineractApiClient api;

    public SavingsService(FineractApiClient api) {
        this.api = api;
    }

    /** Submit the application. The account exists but is not yet usable. */
    public Long openAccount(Long clientId, Long productId, CommandKey key) {
        var request = new CreateSavingsAccountRequest(
                clientId,
                productId,
                FineractDates.today(),
                FineractDates.DATE_FORMAT,
                FineractDates.LOCALE
        );
        Long savingsId = api.post("/savingsaccounts", request, key).id();
        log.info("Opened savings account id={} for client {}", savingsId, clientId);
        return savingsId;
    }

    public void approve(Long savingsId, CommandKey key) {
        api.command("/savingsaccounts/" + savingsId, "approve",
                Map.of("approvedOnDate", FineractDates.today(),
                        "dateFormat", FineractDates.DATE_FORMAT,
                        "locale", FineractDates.LOCALE), key);
        log.info("Approved savings account id={}", savingsId);
    }

    public void activate(Long savingsId, CommandKey key) {
        api.command("/savingsaccounts/" + savingsId, "activate",
                Map.of("activatedOnDate", FineractDates.today(),
                        "dateFormat", FineractDates.DATE_FORMAT,
                        "locale", FineractDates.LOCALE), key);
        log.info("Activated savings account id={}", savingsId);
    }

    public void deposit(Long savingsId, BigDecimal amount, CommandKey key) {
        api.command("/savingsaccounts/" + savingsId + "/transactions", "deposit",
                Map.of("transactionDate", FineractDates.today(),
                        "transactionAmount", amount,
                        "paymentTypeId", MONEY_TRANSFER_PAYMENT_TYPE_ID,
                        "dateFormat", FineractDates.DATE_FORMAT,
                        "locale", FineractDates.LOCALE), key);
        log.info("Deposited {} into savings account id={}", amount, savingsId);
    }
}
