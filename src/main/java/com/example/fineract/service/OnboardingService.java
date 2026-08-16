package com.example.fineract.service;

import com.example.fineract.dto.OnboardingResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

/**
 * Orchestrates a complete onboarding against Fineract:
 * ensure products exist, create a client, open a savings account (with a
 * deposit), and take out a loan.
 */
@Service
public class OnboardingService {

    private static final Logger log = LoggerFactory.getLogger(OnboardingService.class);

    private final ProvisioningService provisioning;
    private final ClientService clients;
    private final SavingsService savings;
    private final LoanService loans;

    public OnboardingService(ProvisioningService provisioning,
                             ClientService clients,
                             SavingsService savings,
                             LoanService loans) {
        this.provisioning = provisioning;
        this.clients = clients;
        this.savings = savings;
        this.loans = loans;
    }

    public OnboardingResult run(String firstname, String lastname) {
        log.info("Starting onboarding for {} {}", firstname, lastname);

        provisioning.ensureCurrency();
        Long savingsProductId = provisioning.ensureSavingsProduct();
        Long loanProductId = provisioning.ensureLoanProduct();

        Long clientId = clients.createClient(firstname, lastname);

        Long savingsAccountId = savings.openSavingsAccount(clientId, savingsProductId);
        savings.deposit(savingsAccountId, new BigDecimal("500"));

        Long loanId = loans.createLoan(clientId, loanProductId);

        var result = new OnboardingResult(
                clientId, savingsProductId, savingsAccountId, loanProductId, loanId);
        log.info("Onboarding complete: {}", result);
        return result;
    }
}
