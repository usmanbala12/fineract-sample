package com.example.fineract.service;

import com.example.fineract.client.FineractApiException;
import com.example.fineract.dto.OnboardingResult;
import com.example.fineract.idempotency.IdempotencyConflictException;
import com.example.fineract.idempotency.IdempotencyKey;
import com.example.fineract.idempotency.RequestInFlightException;
import com.example.fineract.idempotency.UnknownIdempotencyKeyException;
import com.example.fineract.idempotency.PayloadFingerprint;
import com.example.fineract.persistence.InMemoryOnboardingRequestStore;
import com.example.fineract.persistence.OnboardingRequestType;
import com.example.fineract.persistence.OnboardingStatus;
import com.example.fineract.persistence.OnboardingStep;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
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

    private static final Long SAVINGS_PRODUCT = 11L;
    private static final Long LOAN_PRODUCT = 22L;
    private static final Long CLIENT = 33L;
    private static final Long SAVINGS_ACCOUNT = 44L;
    private static final Long LOAN = 55L;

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
        service = new OnboardingService(store, provisioning, clients, savings, loans);
    }

    private void stubHappyPath() {
        given(provisioning.ensureSavingsProduct()).willReturn(SAVINGS_PRODUCT);
        given(provisioning.ensureLoanProduct()).willReturn(LOAN_PRODUCT);
        given(clients.createClient("Ada", "Lovelace")).willReturn(CLIENT);
        given(savings.openAccount(CLIENT, SAVINGS_PRODUCT)).willReturn(SAVINGS_ACCOUNT);
        given(loans.apply(CLIENT, LOAN_PRODUCT)).willReturn(LOAN);
    }

    @Test
    void runsEveryStepInOrderOnAFreshRequest() {
        stubHappyPath();

        OnboardingResult result = service.run(KEY, "Ada", "Lovelace");

        InOrder ordered = inOrder(provisioning, clients, savings, loans);
        ordered.verify(provisioning).ensureCurrency();
        ordered.verify(clients).createClient("Ada", "Lovelace");
        ordered.verify(savings).openAccount(CLIENT, SAVINGS_PRODUCT);
        ordered.verify(savings).approve(SAVINGS_ACCOUNT);
        ordered.verify(savings).activate(SAVINGS_ACCOUNT);
        ordered.verify(savings).deposit(SAVINGS_ACCOUNT, OnboardingService.INITIAL_DEPOSIT);
        ordered.verify(loans).apply(CLIENT, LOAN_PRODUCT);
        ordered.verify(loans).approve(LOAN);
        ordered.verify(loans).disburse(LOAN);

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
        service.run(KEY, "Ada", "Lovelace");
        reset(provisioning, clients, savings, loans);

        OnboardingResult replay = service.run(KEY, "Ada", "Lovelace");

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
                .given(loans).approve(LOAN);

        assertThatThrownBy(() -> service.run(KEY, "Ada", "Lovelace"))
                .isInstanceOf(FineractApiException.class);

        assertThat(store.findByKey(KEY)).hasValueSatisfying(request -> {
            assertThat(request.getStatus()).isEqualTo(OnboardingStatus.FAILED);
            assertThat(request.getFailedStep()).isEqualTo(OnboardingStep.LOAN_APPROVED);
            assertThat(request.getLastCompletedStep()).isEqualTo(OnboardingStep.LOAN_APPLIED);
        });

        reset(provisioning, clients, savings, loans);

        OnboardingResult resumed = service.run(KEY, "Ada", "Lovelace");

        assertThat(resumed.status()).isEqualTo(OnboardingStatus.COMPLETED);
        assertThat(resumed.attempts()).isEqualTo(2);
        assertThat(resumed.clientId()).isEqualTo(CLIENT);

        // Everything before the failure is skipped...
        verify(clients, never()).createClient(any(), any());
        verify(savings, never()).openAccount(any(), any());
        verify(savings, never()).deposit(any(), any());
        verify(loans, never()).apply(any(), any());
        // ...and only the remaining steps run.
        verify(loans).approve(LOAN);
        verify(loans).disburse(LOAN);
    }

    /**
     * A request that claimed the key and has not reached a terminal state — it
     * may still be mid-command against Fineract. Racing it could disburse twice,
     * so the second caller is refused rather than resumed.
     */
    @Test
    void refusesASecondRunWhileTheFirstIsStillInFlight() {
        store.claim(KEY, fingerprintOf("Ada", "Lovelace"),
                OnboardingRequestType.FULL_ONBOARDING, "Ada", "Lovelace");

        assertThatThrownBy(() -> service.run(KEY, "Ada", "Lovelace"))
                .isInstanceOf(RequestInFlightException.class);

        verifyNoInteractions(provisioning, clients, savings, loans);
    }

    @Test
    void refusesAKeyReplayedWithADifferentPayload() {
        stubHappyPath();
        service.run(KEY, "Ada", "Lovelace");

        assertThatThrownBy(() -> service.run(KEY, "Grace", "Hopper"))
                .isInstanceOf(IdempotencyConflictException.class);
    }

    @Test
    void refusesTheSameKeyAcrossDifferentFlows() {
        given(clients.createClient("Ada", "Lovelace")).willReturn(CLIENT);
        service.createClient(KEY, "Ada", "Lovelace");

        assertThatThrownBy(() -> service.run(KEY, "Ada", "Lovelace"))
                .isInstanceOf(IdempotencyConflictException.class);
    }

    @Test
    void createsAClientWithoutTouchingProductsSavingsOrLoans() {
        given(clients.createClient("Ada", "Lovelace")).willReturn(CLIENT);

        OnboardingResult result = service.createClient(KEY, "Ada", "Lovelace");

        assertThat(result.clientId()).isEqualTo(CLIENT);
        assertThat(result.status()).isEqualTo(OnboardingStatus.COMPLETED);
        assertThat(result.loanId()).isNull();
        assertThat(result.savingsAccountId()).isNull();
        verifyNoInteractions(provisioning, savings, loans);
    }

    @Test
    void looksUpAPreviouslyRecordedRequest() {
        given(clients.createClient("Ada", "Lovelace")).willReturn(CLIENT);
        service.createClient(KEY, "Ada", "Lovelace");

        assertThat(service.lookup(KEY).clientId()).isEqualTo(CLIENT);
        assertThatThrownBy(() -> service.lookup(IdempotencyKey.of("never-used")))
                .isInstanceOf(UnknownIdempotencyKeyException.class);
    }

    private static PayloadFingerprint fingerprintOf(String firstname, String lastname) {
        return PayloadFingerprint.of(
                OnboardingRequestType.FULL_ONBOARDING.name(), firstname, lastname);
    }
}
