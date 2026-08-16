package com.example.fineract.security;

/**
 * Roles this API recognises, carried in the JWT's {@code roles} claim.
 *
 * <p>Split by blast radius rather than by endpoint: reading what a request did
 * is a very different privilege from being able to disburse a loan.
 */
public final class Roles {

    /** May run onboarding — opens accounts and disburses loans. */
    public static final String ONBOARDING_WRITE = "ONBOARDING_WRITE";

    /** May look up the state of a request, but not start one. */
    public static final String ONBOARDING_READ = "ONBOARDING_READ";

    /** May scrape metrics. Not a business role — an infrastructure one. */
    public static final String MONITORING = "MONITORING";

    private Roles() {
    }
}
