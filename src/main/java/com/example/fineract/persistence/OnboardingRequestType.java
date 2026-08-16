package com.example.fineract.persistence;

/** Which flow the caller asked for; determines the steps the saga runs. */
public enum OnboardingRequestType {

    /** Products, client, funded savings account, disbursed loan. */
    FULL_ONBOARDING,

    /** Just the client record. */
    CLIENT_ONLY
}
