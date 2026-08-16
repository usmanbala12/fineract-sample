package com.example.fineract.persistence;

/** Lifecycle of a single onboarding attempt. */
public enum OnboardingStatus {

    /** Claimed by a caller and currently executing, or abandoned mid-flight. */
    IN_PROGRESS,

    /** Every step confirmed by Fineract. Replays return the stored result. */
    COMPLETED,

    /** A step threw. A retry with the same idempotency key resumes from the cursor. */
    FAILED
}
