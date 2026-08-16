package com.example.fineract.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * The local record of one onboarding attempt — see {@code V1__create_onboarding_request.sql}.
 *
 * <p>Fineract owns customers, balances and loans. This row owns the answer to
 * "did we already run this request, and how far did it get?", which is what
 * makes the flow safe to retry.
 *
 * <p>State changes go through the intention-revealing methods below rather than
 * bare setters, so the saga cursor can never advance without the corresponding
 * identifier being recorded in the same transaction.
 */
@Entity
@Table(name = "onboarding_request")
public class OnboardingRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "idempotency_key", nullable = false, updatable = false, length = 128)
    private String idempotencyKey;

    @Column(name = "payload_fingerprint", nullable = false, updatable = false, length = 64)
    private String payloadFingerprint;

    /** JWT subject of the caller. Idempotency keys are unique per caller, not globally. */
    @Column(name = "requested_by", nullable = false, updatable = false, length = 128)
    private String requestedBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "request_type", nullable = false, updatable = false, length = 32)
    private OnboardingRequestType requestType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private OnboardingStatus status;

    @Column(name = "firstname", nullable = false, length = 100)
    private String firstname;

    @Column(name = "lastname", nullable = false, length = 100)
    private String lastname;

    @Enumerated(EnumType.STRING)
    @Column(name = "last_completed_step", length = 32)
    private OnboardingStep lastCompletedStep;

    @Enumerated(EnumType.STRING)
    @Column(name = "failed_step", length = 32)
    private OnboardingStep failedStep;

    @Column(name = "failure_detail")
    private String failureDetail;

    @Column(name = "client_id")
    private Long clientId;

    @Column(name = "savings_product_id")
    private Long savingsProductId;

    @Column(name = "savings_account_id")
    private Long savingsAccountId;

    @Column(name = "deposit_amount", precision = 19, scale = 6)
    private BigDecimal depositAmount;

    @Column(name = "loan_product_id")
    private Long loanProductId;

    @Column(name = "loan_id")
    private Long loanId;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    /**
     * Guards the step updates. Claiming takes a row lock, but this also catches
     * anything that reaches an in-flight row by another path.
     */
    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected OnboardingRequest() {
        // for JPA
    }

    /** A freshly claimed request, with nothing executed yet. */
    public static OnboardingRequest claim(String idempotencyKey,
                                          String requestedBy,
                                          String payloadFingerprint,
                                          OnboardingRequestType requestType,
                                          String firstname,
                                          String lastname) {
        OnboardingRequest request = new OnboardingRequest();
        request.idempotencyKey = idempotencyKey;
        request.requestedBy = requestedBy;
        request.payloadFingerprint = payloadFingerprint;
        request.requestType = requestType;
        request.firstname = firstname;
        request.lastname = lastname;
        request.status = OnboardingStatus.IN_PROGRESS;
        request.attempts = 1;
        return request;
    }

    /**
     * Reopen a failed request for another attempt. The cursor and the recorded
     * identifiers are deliberately preserved — that is what the retry resumes from.
     */
    void reopen() {
        this.status = OnboardingStatus.IN_PROGRESS;
        this.failedStep = null;
        this.failureDetail = null;
        this.attempts++;
    }

    void recordProducts(Long savingsProductId, Long loanProductId) {
        this.savingsProductId = savingsProductId;
        this.loanProductId = loanProductId;
        this.lastCompletedStep = OnboardingStep.PRODUCTS_READY;
    }

    void recordClient(Long clientId) {
        this.clientId = clientId;
        this.lastCompletedStep = OnboardingStep.CLIENT_CREATED;
    }

    void recordSavingsAccount(Long savingsAccountId) {
        this.savingsAccountId = savingsAccountId;
        this.lastCompletedStep = OnboardingStep.SAVINGS_OPENED;
    }

    void recordDeposit(BigDecimal amount) {
        this.depositAmount = amount;
        this.lastCompletedStep = OnboardingStep.SAVINGS_FUNDED;
    }

    void recordLoan(Long loanId) {
        this.loanId = loanId;
        this.lastCompletedStep = OnboardingStep.LOAN_APPLIED;
    }

    /** Advance the cursor for a step that produces no new identifier. */
    void advanceTo(OnboardingStep step) {
        this.lastCompletedStep = step;
    }

    void complete() {
        this.status = OnboardingStatus.COMPLETED;
        this.completedAt = Instant.now();
    }

    void fail(OnboardingStep step, String detail) {
        this.status = OnboardingStatus.FAILED;
        this.failedStep = step;
        this.failureDetail = detail;
    }

    public boolean isCompleted() {
        return status == OnboardingStatus.COMPLETED;
    }

    public boolean isInProgress() {
        return status == OnboardingStatus.IN_PROGRESS;
    }

    public boolean matchesPayload(String fingerprint) {
        return payloadFingerprint.equals(fingerprint);
    }

    /** Whether {@code step} still needs to run on this request. */
    public boolean needs(OnboardingStep step) {
        return step.isPendingAfter(lastCompletedStep);
    }

    @PrePersist
    void onInsert() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getRequestedBy() {
        return requestedBy;
    }

    public OnboardingRequestType getRequestType() {
        return requestType;
    }

    public OnboardingStatus getStatus() {
        return status;
    }

    public String getFirstname() {
        return firstname;
    }

    public String getLastname() {
        return lastname;
    }

    public OnboardingStep getLastCompletedStep() {
        return lastCompletedStep;
    }

    public OnboardingStep getFailedStep() {
        return failedStep;
    }

    public String getFailureDetail() {
        return failureDetail;
    }

    public Long getClientId() {
        return clientId;
    }

    public Long getSavingsProductId() {
        return savingsProductId;
    }

    public Long getSavingsAccountId() {
        return savingsAccountId;
    }

    public BigDecimal getDepositAmount() {
        return depositAmount;
    }

    public Long getLoanProductId() {
        return loanProductId;
    }

    public Long getLoanId() {
        return loanId;
    }

    public int getAttempts() {
        return attempts;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }
}
