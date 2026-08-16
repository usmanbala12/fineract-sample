package com.example.fineract.service;

import com.example.fineract.client.FineractApiClient;
import com.example.fineract.client.FineractDates;
import com.example.fineract.dto.CreateSavingsAccountRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Map;

@Service
public class SavingsService {

    private static final Logger log = LoggerFactory.getLogger(SavingsService.class);

    private final FineractApiClient api;

    public SavingsService(FineractApiClient api) {
        this.api = api;
    }

    /**
     * Full lifecycle: apply -> approve -> activate, so the account is usable.
     *
     * @return the savings account id
     */
    public Long openSavingsAccount(Long clientId, Long productId) {
        var request = new CreateSavingsAccountRequest(
                clientId,
                productId,
                FineractDates.today(),
                FineractDates.DATE_FORMAT,
                FineractDates.LOCALE
        );
        Long savingsId = api.post("/savingsaccounts", request).id();
        log.info("Created savings account id={} for client {}", savingsId, clientId);

        api.command("/savingsaccounts/" + savingsId, "approve",
                Map.of("approvedOnDate", FineractDates.today(),
                        "dateFormat", FineractDates.DATE_FORMAT,
                        "locale", FineractDates.LOCALE));

        api.command("/savingsaccounts/" + savingsId, "activate",
                Map.of("activatedOnDate", FineractDates.today(),
                        "dateFormat", FineractDates.DATE_FORMAT,
                        "locale", FineractDates.LOCALE));

        log.info("Approved and activated savings account id={}", savingsId);
        return savingsId;
    }

    /** Optional convenience: deposit into an active savings account. */
    public void deposit(Long savingsId, BigDecimal amount) {
        api.command("/savingsaccounts/" + savingsId + "/transactions", "deposit",
                Map.of("transactionDate", FineractDates.today(),
                        "transactionAmount", amount,
                        "dateFormat", FineractDates.DATE_FORMAT,
                        "locale", FineractDates.LOCALE));
        log.info("Deposited {} into savings account id={}", amount, savingsId);
    }
}
