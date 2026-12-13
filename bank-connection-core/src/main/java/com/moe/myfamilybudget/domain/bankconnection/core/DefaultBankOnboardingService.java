package com.moe.myfamilybudget.domain.bankconnection.core;

import com.moe.myfamilybudget.domain.bankconnection.model.ApplicationRegistrationRequest;
import com.moe.myfamilybudget.domain.bankconnection.model.BankConnectionCredentials;
import com.moe.myfamilybudget.domain.bankconnection.model.BankConnectionException;
import com.moe.myfamilybudget.domain.bankconnection.model.OnboardingStatus;
import com.moe.myfamilybudget.domain.bankconnection.port.OnboardingStore;
import com.moe.myfamilybudget.domain.bankconnection.service.BankOnboardingService;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Implémentation par défaut de l'onboarding Enable Banking (connexion par lien
 * email au Control Panel et création d'application). Sans dépendance Spring.
 */
public class DefaultBankOnboardingService implements BankOnboardingService {

    private final ControlPanelClient controlPanelClient;
    private final OnboardingStore onboardingStore;
    private final KeyPairService keyPairService;
    private final Supplier<Optional<BankConnectionCredentials>> externalCredentialsSupplier;

    private volatile String pendingEmail;

    public DefaultBankOnboardingService(
            ControlPanelClient controlPanelClient,
            OnboardingStore onboardingStore,
            KeyPairService keyPairService) {
        this(controlPanelClient, onboardingStore, keyPairService, Optional::empty);
    }

    public DefaultBankOnboardingService(
            ControlPanelClient controlPanelClient,
            OnboardingStore onboardingStore,
            KeyPairService keyPairService,
            Supplier<Optional<BankConnectionCredentials>> externalCredentialsSupplier) {
        this.controlPanelClient = controlPanelClient;
        this.onboardingStore = onboardingStore;
        this.keyPairService = keyPairService;
        this.externalCredentialsSupplier = externalCredentialsSupplier;
    }

    @Override
    public OnboardingStatus getStatus() {
        boolean signedIn = onboardingStore.loadCpAuth().isPresent();
        Optional<BankConnectionCredentials> external = externalCredentialsSupplier.get();
        boolean hasApplication = external.isPresent() || onboardingStore.hasApplication();
        String email = onboardingStore.loadCpAuth()
                .map(data -> (String) data.get("email"))
                .orElse(null);
        String applicationId = external
                .map(BankConnectionCredentials::applicationId)
                .orElseGet(() -> onboardingStore.loadApplication()
                        .map(data -> (String) data.get("appId"))
                        .orElse(null));
        return new OnboardingStatus(signedIn, hasApplication, email, applicationId);
    }

    @Override
    public void startEmailSignIn(String email, String callbackUrl) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("L'adresse email est obligatoire.");
        }
        if (callbackUrl == null || callbackUrl.isBlank()) {
            throw new IllegalStateException("L'URL de callback du Control Panel n'est pas renseignée.");
        }
        this.pendingEmail = email.trim();
        controlPanelClient.startEmailSignIn(this.pendingEmail, callbackUrl);
    }

    @Override
    public void completeEmailSignIn(String oobCode) {
        String email = this.pendingEmail;
        if (email == null || email.isBlank()) {
            throw new IllegalStateException(
                    "Aucune demande de connexion en cours. Recommencez en saisissant votre adresse email.");
        }
        if (oobCode == null || oobCode.isBlank()) {
            throw new IllegalArgumentException("Le paramètre 'oobCode' est obligatoire.");
        }

        Map<String, Object> authData = controlPanelClient.completeEmailSignIn(email, oobCode);
        try {
            onboardingStore.saveCpAuth(authData);
        } catch (IOException e) {
            throw new BankConnectionException(
                    "Connexion réussie mais impossible d'enregistrer les identifiants localement : " + e.getMessage(),
                    e);
        }
        this.pendingEmail = null;
    }

    @Override
    public synchronized String registerApplication(ApplicationRegistrationRequest request) {
        if (onboardingStore.hasApplication()) {
            return onboardingStore.loadApplication()
                    .map(data -> (String) data.get("appId"))
                    .orElse(null);
        }
        Map<String, Object> authData = onboardingStore.loadCpAuth()
                .orElseThrow(() -> new IllegalStateException(
                        "Connectez-vous d'abord au Control Panel Enable Banking (lien reçu par email)."));

        KeyPairService.GeneratedKeyPair keyPair = keyPairService.generate();

        Map<String, Object> appData = new LinkedHashMap<>();
        appData.put("name", request.name());
        appData.put("certificate", keyPair.publicKeyPem());
        appData.put("environment", "PRODUCTION");
        appData.put("redirect_urls", request.redirectUrls());
        appData.put("description", request.description());
        appData.put("gdpr_email", request.gdprEmail());
        appData.put("privacy_url", request.privacyUrl());
        appData.put("terms_url", request.termsUrl());

        String appId = registerWithTokenRefresh(authData, appData);

        try {
            onboardingStore.savePrivateKeyPem(keyPair.privateKeyPem());
            onboardingStore.saveApplication(appId, request.name(), "PRODUCTION", request.redirectUrls());
        } catch (IOException e) {
            throw new BankConnectionException(
                    "Application créée (identifiant " + appId + ") mais identifiants non enregistrés localement : "
                            + e.getMessage(),
                    e);
        }

        return appId;
    }

    @Override
    public BankConnectionCredentials resolveCredentials() {
        return externalCredentialsSupplier.get()
                .or(() -> onboardingStore.loadApplicationCredentials())
                .orElseThrow(() -> new IllegalStateException(
                        "Aucune application Enable Banking n'est configurée."));
    }

    @Override
    public void reset() {
        this.pendingEmail = null;
        try {
            onboardingStore.clear();
        } catch (IOException e) {
            throw new BankConnectionException(
                    "Impossible de réinitialiser les identifiants locaux : " + e.getMessage(), e);
        }
    }

    private String registerWithTokenRefresh(Map<String, Object> authData, Map<String, Object> appData) {
        String idToken = (String) authData.get("idToken");
        try {
            return controlPanelClient.registerApplication(idToken, appData);
        } catch (BankConnectionException e) {
            if (e.getStatusCode() == null || e.getStatusCode() != 401) {
                throw e;
            }

            String refreshToken = (String) authData.get("refreshToken");
            if (refreshToken == null || refreshToken.isBlank()) {
                throw e;
            }

            Map<String, Object> refreshed = controlPanelClient.refreshToken(refreshToken);
            String newIdToken = (String) refreshed.getOrDefault("id_token", refreshed.get("idToken"));
            String newRefreshToken = (String) refreshed.getOrDefault("refresh_token", refreshed.get("refreshToken"));

            Map<String, Object> updatedAuth = new LinkedHashMap<>(authData);
            if (newIdToken != null) {
                updatedAuth.put("idToken", newIdToken);
            }
            if (newRefreshToken != null) {
                updatedAuth.put("refreshToken", newRefreshToken);
            }
            try {
                onboardingStore.saveCpAuth(updatedAuth);
            } catch (IOException ignored) {
                // Non bloquant : on poursuit avec le jeton rafraîchi en mémoire.
            }

            return controlPanelClient.registerApplication(newIdToken, appData);
        }
    }

    public static Optional<BankConnectionCredentials> fromExternalConfig(String applicationId, String privateKeyPath) {
        if (applicationId != null && !applicationId.isBlank()
                && privateKeyPath != null && !privateKeyPath.isBlank()) {
            return Optional.of(new BankConnectionCredentials(applicationId.trim(), Path.of(privateKeyPath.trim())));
        }
        return Optional.empty();
    }
}
