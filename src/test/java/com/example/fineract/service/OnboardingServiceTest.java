package com.example.fineract.service;

import com.example.fineract.client.FineractApiException;
import com.example.fineract.dto.OnboardingResult;
import com.example.fineract.idempotency.CommandKey;
import com.example.fineract.idempotency.IdempotencyConflictException;
import com.example.fineract.idempotency.IdempotencyKey;
import com.example.fineract.idempotency.RequestInFlightException;
import com.example.fineract.idempotency.UnknownIdempotencyKeyException;
import com.example.fineract.idempotency.PayloadFingerprint;
import com.example.fineract.persistence.FineractEventStore;
import com.example.fineract.persistence.InMemoryOnboardingRequestStore;
import com.example.fineract.persistence.OnboardingRequestType;
import com.example.fineract.persistence.OnboardingStatus;
import com.example.fineract.persistence.OnboardingStep;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * The saga's behaviour: what runs, what is skipped on a retry, and what is
 * refused. Uses a real in-memory store so cursor progression is exercised rather
 * than stubbed.
 */
@ExtendWith(MockitoExtension.class)
class OnboardingServiceTest {

    private static final IdempotencyKey KEY = IdempotencyKey.of("run-0001");
    private static final String CALLER = "partner-a";
    private static final String OTHER_CALLER = "partner-b";

    private static final Long SAVINGS_PRODUCT = 11L;
    private static final Long LOAN_PRODUCT = 22L;
    private static final Long CLIENT = 33L;
    private static final Long SAVINGS_ACCOUNT = 44L;
    private static final Long LOAN = 55L;

    @Mock
    private FineractEventStore events;
    @Mock
    private ProvisioningService provisioning;
    @Mock
    private ClientService clients;
    @Mock
    private SavingsService savings;
    @Mock
    private LoanService loans;

    private InMemoryOnboardingRequestStore store;
    private OnboardingService service;

    @BeforeEach
    void setUp() {
        store = new InMemoryOnboardingRequestStore();
        service = new OnboardingService(store, events, provisioning, clients, savings, loans);
    }

    private void stubHappyPath() {
        given(provisioning.ensureSavingsProduct()).willReturn(SAVINGS_PRODUCT);
        given(provisioning.ensureLoanProduct()).willReturn(LOAN_PRODUCT);
        given(clients.createClient(eq("Ada"), eq("Lovelace"), any())).willReturn(CLIENT);
        given(savings.openAccount(eq(CLIENT), eq(SAVINGS_PRODUCT), any())).willReturn(SAVINGS_ACCOUNT);
        given(loans.apply(eq(CLIENT), eq(LOAN_PRODUCT), any())).willReturn(LOAN);
    }

    @Test
    void runsEveryStepInOrderOnAFreshRequest() {
        stubHappyPath();

        OnboardingResult result = service.run(KEY, CALLER, "Ada", "Lovelace");

        InOrder ordered = inOrder(provisioning, clients, savings, loans);
        ordered.verify(provisioning).ensureCurrency();
        ordered.verify(clients).createClient(eq("Ada"), eq("Lovelace"), any());
        ordered.verify(savings).openAccount(eq(CLIENT), eq(SAVINGS_PRODUCT), any());
        ordered.verify(savings).approve(eq(SAVINGS_ACCOUNT), any());
        ordered.verify(savings).activate(eq(SAVINGS_ACCOUNT), any());
        ordered.verify(savings).deposit(eq(SAVINGS_ACCOUNT), eq(OnboardingService.INITIAL_DEPOSIT), any());
        ordered.verify(loans).apply(eq(CLIENT), eq(LOAN_PRODUCT), any());
        ordered.verify(loans).approve(eq(LOAN), any());
        ordered.verify(loans).disburse(eq(LOAN), any());

        assertThat(result.status()).isEqualTo(OnboardingStatus.COMPLETED);
        assertThat(result.replayed()).isFalse();
        assertThat(result.attempts()).isEqualTo(1);
        assertThat(result.clientId()).isEqualTo(CLIENT);
        assertThat(result.savingsAccountId()).isEqualTo(SAVINGS_ACCOUNT);
        assertThat(result.loanId()).isEqualTo(LOAN);
        assertThat(result.depositAmount()).isEqualByComparingTo(OnboardingService.INITIAL_DEPOSIT);
    }

    @Test
    void replaysACompletedRequestWithoutCallingFineractAgain() {
        stubHappyPath();
        service.run(KEY, CALLER, "Ada", "Lovelace");
        reset(provisioning, clients, savings, loans);

        OnboardingResult replay = service.run(KEY, CALLER, "Ada", "Lovelace");

        assertThat(replay.replayed()).isTrue();
        assertThat(replay.clientId()).isEqualTo(CLIENT);
        assertThat(replay.loanId()).isEqualTo(LOAN);
        verifyNoInteractions(provisioning, clients, savings, loans);
    }

    /**
     * The point of the whole design: a retry after a mid-flight failure must not
     * create a second client, a second funded account, or a second disbursement.
     */
    @Test
    void resumesAtTheFailedStepWithoutRepeatingCompletedWork() {
        stubHappyPath();
        willThrow(new FineractApiException(HttpStatus.BAD_GATEWAY, "upstream exploded"))
                .given(loans).approve(eq(LOAN), any());

        assertThatThrownBy(() -> service.run(KEY, CALLER, "Ada", "Lovelace"))
                .isInstanceOf(FineractApiException.class);

        assertThat(store.findByKey(KEY, CALLER)).hasValueSatisfying(request -> {
            assertThat(request.getStatus()).isEqualTo(OnboardingStatus.FAILED);
            assertThat(request.getFailedStep()).isEqualTo(OnboardingStep.LOAN_APPROVED);
            assertThat(request.getLastCompletedStep()).isEqualTo(OnboardingStep.LOAN_APPLIED);
        });

        reset(provisioning, clients, savings, loans);

        OnboardingResult resumed = service.run(KEY, CALLER, "Ada", "Lovelace");

        assertThat(resumed.status()).isEqualTo(OnboardingStatus.COMPLETED);
        assertThat(resumed.attempts()).isEqualTo(2);
        assertThat(resumed.clientId()).isEqualTo(CLIENT);

        // Everything before the failure is skipped...
        verify(clients, never()).createClient(any(), any(), any());
        verify(savings, never()).openAccount(any(), any(), any());
        verify(savings, never()).deposit(any(), any(), any());
        verify(loans, never()).apply(any(), any(), any());
        // ...and only the remaining steps run.
        verify(loans).approve(eq(LOAN), any());
        verify(loans).disburse(eq(LOAN), any());
    }

    /**
     * A request that claimed the key and has not reached a terminal state — it
     * may still be mid-command against Fineract. Racing it could disburse twice,
     * so the second caller is refused rather than resumed.
     */
    @Test
    void refusesASecondRunWhileTheFirstIsStillInFlight() {
        store.claim(KEY, CALLER, fingerprintOf("Ada", "Lovelace"),
                OnboardingRequestType.FULL_ONBOARDING, "Ada", "Lovelace");

        assertThatThrownBy(() -> service.run(KEY, CALLER, "Ada", "Lovelace"))
                .isInstanceOf(RequestInFlightException.class);

        verifyNoInteractions(provisioning, clients, savings, loans);
    }

    @Test
    void refusesAKeyReplayedWithADifferentPayload() {
        stubHappyPath();
        service.run(KEY, CALLER, "Ada", "Lovelace");

        assertThatThrownBy(() -> service.run(KEY, CALLER, "Grace", "Hopper"))
                .isInstanceOf(IdempotencyConflictException.class);
    }

    @Test
    void refusesTheSameKeyAcrossDifferentFlows() {
        given(clients.createClient(eq("Ada"), eq("Lovelace"), any())).willReturn(CLIENT);
        service.createClient(KEY, CALLER, "Ada", "Lovelace");

        assertThatThrownBy(() -> service.run(KEY, CALLER, "Ada", "Lovelace"))
                .isInstanceOf(IdempotencyConflictException.class);
    }

    @Test
    void createsAClientWithoutTouchingProductsSavingsOrLoans() {
        given(clients.createClient(eq("Ada"), eq("Lovelace"), any())).willReturn(CLIENT);

        OnboardingResult result = service.createClient(KEY, CALLER, "Ada", "Lovelace");

        assertThat(result.clientId()).isEqualTo(CLIENT);
        assertThat(result.status()).isEqualTo(OnboardingStatus.COMPLETED);
        assertThat(result.loanId()).isNull();
        assertThat(result.savingsAccountId()).isNull();
        verifyNoInteractions(provisioning, savings, loans);
    }

    @Test
    void looksUpAPreviouslyRecordedRequest() {
        given(clients.createClient(eq("Ada"), eq("Lovelace"), any())).willReturn(CLIENT);
        service.createClient(KEY, CALLER, "Ada", "Lovelace");

        assertThat(service.lookup(KEY, CALLER).clientId()).isEqualTo(CLIENT);
        assertThatThrownBy(() -> service.lookup(IdempotencyKey.of("never-used"), CALLER))
                .isInstanceOf(UnknownIdempotencyKeyException.class);
    }

    /**
     * Keys belong to the caller that used them. Without this, one client
     * presenting another's key would be handed back their client and loan ids.
     */
    @Test
    void doesNotLetOneCallerReplayAnothersKey() {
        stubHappyPath();
        OnboardingResult first = service.run(KEY, CALLER, "Ada", "Lovelace");

        given(clients.createClient(eq("Ada"), eq("Lovelace"), any())).willReturn(99L);
        given(savings.openAccount(eq(99L), eq(SAVINGS_PRODUCT), any())).willReturn(98L);
        given(loans.apply(eq(99L), eq(LOAN_PRODUCT), any())).willReturn(97L);

        OnboardingResult second = service.run(KEY, OTHER_CALLER, "Ada", "Lovelace");

        assertThat(second.replayed()).isFalse();
        assertThat(second.clientId()).isNotEqualTo(first.clientId());
        assertThat(second.requestedBy()).isEqualTo(OTHER_CALLER);
    }

    @Test
    void doesNotLetOneCallerLookUpAnothersRequest() {
        given(clients.createClient(eq("Ada"), eq("Lovelace"), any())).willReturn(CLIENT);
        service.createClient(KEY, CALLER, "Ada", "Lovelace");

        assertThatThrownBy(() -> service.lookup(KEY, OTHER_CALLER))
                .isInstanceOf(UnknownIdempotencyKeyException.class);
    }

    /**
     * The key handed to Fineract must be identical on a resumed attempt —
     * that is the whole basis for retrying a disbursement safely.
     */
    @Test
    void presentsTheSameUpstreamCommandKeyOnEveryAttempt() {
        stubHappyPath();
        willThrow(new FineractApiException(HttpStatus.BAD_GATEWAY, "boom"))
                .given(loans).disburse(eq(LOAN), any());

        assertThatThrownBy(() -> service.run(KEY, CALLER, "Ada", "Lovelace"))
                .isInstanceOf(FineractApiException.class);

        ArgumentCaptor<CommandKey> firstAttempt = ArgumentCaptor.forClass(CommandKey.class);
        verify(loans).disburse(eq(LOAN), firstAttempt.capture());

        reset(loans);
        service.run(KEY, CALLER, "Ada", "Lovelace");

        ArgumentCaptor<CommandKey> secondAttempt = ArgumentCaptor.forClass(CommandKey.class);
        verify(loans).disburse(eq(LOAN), secondAttempt.capture());

        assertThat(secondAttempt.getValue()).isEqualTo(firstAttempt.getValue());
    }

    /** Different steps must not share a key, or Fineract would collapse them into one. */
    @Test
    void usesADistinctUpstreamKeyPerStep() {
        stubHappyPath();
        service.run(KEY, CALLER, "Ada", "Lovelace");

        ArgumentCaptor<CommandKey> approve = ArgumentCaptor.forClass(CommandKey.class);
        ArgumentCaptor<CommandKey> disburse = ArgumentCaptor.forClass(CommandKey.class);
        verify(loans).approve(eq(LOAN), approve.capture());
        verify(loans).disburse(eq(LOAN), disburse.capture());

        assertThat(approve.getValue()).isNotEqualTo(disburse.getValue());
    }

    private static PayloadFingerprint fingerprintOf(String firstname, String lastname) {
        return PayloadFingerprint.of(
                OnboardingRequestType.FULL_ONBOARDING.name(), firstname, lastname);
    }
}
