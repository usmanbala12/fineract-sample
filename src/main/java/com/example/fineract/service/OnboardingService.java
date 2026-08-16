package com.example.fineract.service;

import com.example.fineract.dto.EventSummary;
import com.example.fineract.dto.OnboardingResult;
import com.example.fineract.idempotency.CommandKey;
import com.example.fineract.idempotency.IdempotencyKey;
import com.example.fineract.idempotency.PayloadFingerprint;
import com.example.fineract.idempotency.UnknownIdempotencyKeyException;
import com.example.fineract.persistence.FineractEventStore;
import com.example.fineract.persistence.OnboardingRequest;
import com.example.fineract.persistence.OnboardingRequestStore;
import com.example.fineract.persistence.OnboardingRequestType;
import com.example.fineract.persistence.OnboardingStep;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Runs onboarding against Fineract as a resumable, idempotent saga.
 *
 * <p>The flow is a sequence of Fineract commands that cannot share a transaction
 * with anything local, and two of them move money. So instead of executing
 * blindly, every run first claims the caller's idempotency key, and each
 * confirmed command advances a durable cursor. A retry with the same key
 * therefore does one of three things:
 *
 * <ul>
 *   <li><b>Completed already</b> — replay the stored result, call nothing.</li>
 *   <li><b>Failed part-way</b> — resume at the first step after the cursor.</li>
 *   <li><b>Still running</b> — refuse, rather than race a live disbursement.</li>
 * </ul>
 *
 * <p>Note what this class is <em>not</em>: transactional. A {@code @Transactional}
 * here would hold a database connection open across every remote call and would
 * roll back confirmed progress the moment a later step threw — the opposite of
 * what a saga needs.
 */
@Service
public class OnboardingService {

    private static final Logger log = LoggerFactory.getLogger(OnboardingService.class);

    static final BigDecimal INITIAL_DEPOSIT = new BigDecimal("500");

    private final OnboardingRequestStore store;
    private final FineractEventStore events;
    private final ProvisioningService provisioning;
    private final ClientService clients;
    private final SavingsService savings;
    private final LoanService loans;

    public OnboardingService(OnboardingRequestStore store,
                             FineractEventStore events,
                             ProvisioningService provisioning,
                             ClientService clients,
                             SavingsService savings,
                             LoanService loans) {
        this.store = store;
        this.events = events;
        this.provisioning = provisioning;
        this.clients = clients;
        this.savings = savings;
        this.loans = loans;
    }

    /** Products, client, funded savings account, disbursed loan. */
    public OnboardingResult run(IdempotencyKey key, String requestedBy,
                                String firstname, String lastname) {
        OnboardingRequest request = store.claim(
                key,
                requestedBy,
                fingerprint(OnboardingRequestType.FULL_ONBOARDING, firstname, lastname),
                OnboardingRequestType.FULL_ONBOARDING,
                firstname,
                lastname);

        if (request.isCompleted()) {
            return OnboardingResult.of(request, true);
        }

        long id = request.getId();
        OnboardingStep attempting = null;
        try {
            if (request.needs(OnboardingStep.PRODUCTS_READY)) {
                attempting = OnboardingStep.PRODUCTS_READY;
                // Provisioning looks products up by name before creating them, so
                // re-running this step after a partial failure is harmless.
                provisioning.ensureCurrency();
                request = store.recordProducts(id,
                        provisioning.ensureSavingsProduct(),
                        provisioning.ensureLoanProduct());
            }
            if (request.needs(OnboardingStep.CLIENT_CREATED)) {
                attempting = OnboardingStep.CLIENT_CREATED;
                request = store.recordClient(id, clients.createClient(
                        request.getFirstname(), request.getLastname(),
                        commandKey(key, requestedBy, OnboardingStep.CLIENT_CREATED)));
            }
            if (request.needs(OnboardingStep.SAVINGS_OPENED)) {
                attempting = OnboardingStep.SAVINGS_OPENED;
                request = store.recordSavingsAccount(id, savings.openAccount(
                        request.getClientId(), request.getSavingsProductId(),
                        commandKey(key, requestedBy, OnboardingStep.SAVINGS_OPENED)));
            }
            if (request.needs(OnboardingStep.SAVINGS_APPROVED)) {
                attempting = OnboardingStep.SAVINGS_APPROVED;
                savings.approve(request.getSavingsAccountId(),
                        commandKey(key, requestedBy, OnboardingStep.SAVINGS_APPROVED));
                request = store.advance(id, OnboardingStep.SAVINGS_APPROVED);
            }
            if (request.needs(OnboardingStep.SAVINGS_ACTIVATED)) {
                attempting = OnboardingStep.SAVINGS_ACTIVATED;
                savings.activate(request.getSavingsAccountId(),
                        commandKey(key, requestedBy, OnboardingStep.SAVINGS_ACTIVATED));
                request = store.advance(id, OnboardingStep.SAVINGS_ACTIVATED);
            }
            if (request.needs(OnboardingStep.SAVINGS_FUNDED)) {
                attempting = OnboardingStep.SAVINGS_FUNDED;
                savings.deposit(request.getSavingsAccountId(), INITIAL_DEPOSIT,
                        commandKey(key, requestedBy, OnboardingStep.SAVINGS_FUNDED));
                request = store.recordDeposit(id, INITIAL_DEPOSIT);
            }
            if (request.needs(OnboardingStep.LOAN_APPLIED)) {
                attempting = OnboardingStep.LOAN_APPLIED;
                request = store.recordLoan(id, loans.apply(
                        request.getClientId(), request.getLoanProductId(),
                        commandKey(key, requestedBy, OnboardingStep.LOAN_APPLIED)));
            }
            if (request.needs(OnboardingStep.LOAN_APPROVED)) {
                attempting = OnboardingStep.LOAN_APPROVED;
                loans.approve(request.getLoanId(),
                        commandKey(key, requestedBy, OnboardingStep.LOAN_APPROVED));
                request = store.advance(id, OnboardingStep.LOAN_APPROVED);
            }
            if (request.needs(OnboardingStep.LOAN_DISBURSED)) {
                attempting = OnboardingStep.LOAN_DISBURSED;
                loans.disburse(request.getLoanId(),
                        commandKey(key, requestedBy, OnboardingStep.LOAN_DISBURSED));
                request = store.advance(id, OnboardingStep.LOAN_DISBURSED);
            }

            request = store.complete(id);
            log.info("Onboarding complete for key '{}': client={} savings={} loan={}",
                    key, request.getClientId(), request.getSavingsAccountId(), request.getLoanId());
            return OnboardingResult.of(request, false);

        } catch (RuntimeException e) {
            store.fail(id, attempting, e.getMessage());
            throw e;
        }
    }

    /** Just the client record — the same idempotency guarantee, a one-step saga. */
    public OnboardingResult createClient(IdempotencyKey key, String requestedBy,
                                         String firstname, String lastname) {
        OnboardingRequest request = store.claim(
                key,
                requestedBy,
                fingerprint(OnboardingRequestType.CLIENT_ONLY, firstname, lastname),
                OnboardingRequestType.CLIENT_ONLY,
                firstname,
                lastname);

        if (request.isCompleted()) {
            return OnboardingResult.of(request, true);
        }

        long id = request.getId();
        try {
            if (request.needs(OnboardingStep.CLIENT_CREATED)) {
                request = store.recordClient(id, clients.createClient(
                        request.getFirstname(), request.getLastname(),
                        commandKey(key, requestedBy, OnboardingStep.CLIENT_CREATED)));
            }
            return OnboardingResult.of(store.complete(id), false);
        } catch (RuntimeException e) {
            store.fail(id, OnboardingStep.CLIENT_CREATED, e.getMessage());
            throw e;
        }
    }

    /**
     * The recorded state of an earlier request, whatever stage it reached.
     *
     * <p>Scoped to the caller: another caller's key is indistinguishable from one
     * that was never used.
     */
    public OnboardingResult lookup(IdempotencyKey key, String requestedBy) {
        return store.findByKey(key, requestedBy)
                .map(request -> OnboardingResult.of(request, true))
                .orElseThrow(() -> new UnknownIdempotencyKeyException(key));
    }

    /**
     * What Fineract reports having done to everything this request created.
     *
     * <p>The other endpoints answer from our own records — what we asked for and
     * how far we got. This one answers from Fineract's, which is the only place
     * a change we did not initiate shows up.
     */
    public List<EventSummary> eventsFor(IdempotencyKey key, String requestedBy) {
        OnboardingRequest request = store.findByKey(key, requestedBy)
                .orElseThrow(() -> new UnknownIdempotencyKeyException(key));

        List<Long> entityIds = new ArrayList<>();
        addIfPresent(entityIds, request.getClientId());
        addIfPresent(entityIds, request.getSavingsAccountId());
        addIfPresent(entityIds, request.getLoanId());

        return events.findForEntities(entityIds).stream().map(EventSummary::of).toList();
    }

    private static void addIfPresent(List<Long> ids, Long id) {
        if (id != null) {
            ids.add(id);
        }
    }

    /**
     * The key we present to Fineract for one step.
     *
     * <p>Derived from the caller, their key and the step, so every attempt at the
     * same step produces the same value — which is what lets Fineract collapse a
     * retried disbursement into the original one.
     */
    private static CommandKey commandKey(IdempotencyKey key, String requestedBy, OnboardingStep step) {
        return CommandKey.forStep(requestedBy, key, step.name());
    }

    /**
     * The payload identity behind the key. Includes the request type so the same
     * key cannot mean "create a client" on one call and "onboard fully" on the next.
     */
    private static PayloadFingerprint fingerprint(OnboardingRequestType type,
                                                  String firstname,
                                                  String lastname) {
        return PayloadFingerprint.of(type.name(), firstname, lastname);
    }
}
