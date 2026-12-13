package com.moe.myfamilybudget.domain.bankconnection.service;

import com.moe.myfamilybudget.domain.bankconnection.model.ApplicationRegistrationRequest;
import com.moe.myfamilybudget.domain.bankconnection.model.BankConnectionCredentials;
import com.moe.myfamilybudget.domain.bankconnection.model.OnboardingStatus;

/**
 * Service d'onboarding Enable Banking (connexion par lien email au Control Panel
 * et création automatique d'une application).
 */
public interface BankOnboardingService {

    OnboardingStatus getStatus();

    void startEmailSignIn(String email, String callbackUrl);

    void completeEmailSignIn(String oobCode);

    String registerApplication(ApplicationRegistrationRequest request);

    BankConnectionCredentials resolveCredentials();

    void reset();
}
