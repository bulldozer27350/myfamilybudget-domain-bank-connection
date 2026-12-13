package com.moe.myfamilybudget.domain.bankconnection.model;

/**
 * État courant de l'onboarding Enable Banking.
 */
public record OnboardingStatus(
        boolean signedIn,
        boolean hasApplication,
        String email,
        String applicationId) {
}
