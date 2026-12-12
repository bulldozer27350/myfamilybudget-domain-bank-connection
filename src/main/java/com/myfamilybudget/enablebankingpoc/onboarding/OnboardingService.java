package com.myfamilybudget.enablebankingpoc.onboarding;

import com.myfamilybudget.enablebankingpoc.config.EnableBankingProperties;
import com.myfamilybudget.enablebankingpoc.onboarding.KeyPairService.GeneratedKeyPair;
import com.myfamilybudget.enablebankingpoc.service.EnableBankingApiException;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Orchestration de bout en bout de l'onboarding "zero connaissance
 * technique" : l'utilisateur ne quitte jamais notre IHM, a l'exception du
 * clic sur le lien recu par email (incontournable pour prouver qu'il en
 * est bien le proprietaire).
 */
@Service
public class OnboardingService {

    private final ControlPanelClient controlPanelClient;
    private final OnboardingStore onboardingStore;
    private final KeyPairService keyPairService;
    private final EnableBankingProperties properties;

    private volatile String pendingEmail;

    public OnboardingService(
            ControlPanelClient controlPanelClient,
            OnboardingStore onboardingStore,
            KeyPairService keyPairService,
            EnableBankingProperties properties) {
        this.controlPanelClient = controlPanelClient;
        this.onboardingStore = onboardingStore;
        this.keyPairService = keyPairService;
        this.properties = properties;
    }

    public void startEmailSignIn(String email) {
        String callbackUrl = properties.getControlPanelCallbackUrl();
        if (callbackUrl == null || callbackUrl.isBlank()) {
            throw new IllegalStateException(
                    "enablebanking.control-panel-callback-url (ou ENABLEBANKING_CP_CALLBACK_URL) n'est pas renseigne");
        }
        this.pendingEmail = email;
        controlPanelClient.startEmailSignIn(email, callbackUrl);
    }

    public Map<String, Object> completeEmailSignIn(String oobCode) {
        String email = this.pendingEmail;
        if (email == null || email.isBlank()) {
            throw new IllegalStateException(
                    "Aucune demande de connexion en cours. Recommencez depuis la page d'accueil (saisie de l'email).");
        }

        Map<String, Object> authData = controlPanelClient.completeEmailSignIn(email, oobCode);
        try {
            onboardingStore.saveCpAuth(authData);
        } catch (IOException e) {
            throw new EnableBankingApiException(
                    "Connexion reussie mais impossible d'enregistrer les identifiants localement : " + e.getMessage(), e);
        }
        this.pendingEmail = null;
        return authData;
    }

    public boolean isSignedIn() {
        return onboardingStore.loadCpAuth().isPresent();
    }

    public boolean hasApplication() {
        return onboardingStore.hasApplication();
    }

    public String signedInEmail() {
        return onboardingStore.loadCpAuth().map(data -> (String) data.get("email")).orElse(null);
    }

    public String applicationId() {
        return onboardingStore.loadApplication().map(data -> (String) data.get("appId")).orElse(null);
    }

    public String registerApplication(
            String name,
            List<String> redirectUrls,
            String description,
            String gdprEmail,
            String privacyUrl,
            String termsUrl) {

        Map<String, Object> authData = onboardingStore.loadCpAuth()
                .orElseThrow(() -> new IllegalStateException(
                        "Connectez-vous d'abord (etape 1 de l'onboarding : lien recu par email)."));

        GeneratedKeyPair keyPair = keyPairService.generate();

        Map<String, Object> appData = new LinkedHashMap<>();
        appData.put("name", name);
        appData.put("certificate", keyPair.publicKeyPem());
        appData.put("environment", "PRODUCTION");
        appData.put("redirect_urls", redirectUrls);
        appData.put("description", description);
        appData.put("gdpr_email", gdprEmail);
        appData.put("privacy_url", privacyUrl);
        appData.put("terms_url", termsUrl);

        String appId = registerWithTokenRefresh(authData, appData);

        try {
            onboardingStore.savePrivateKeyPem(keyPair.privateKeyPem());
            onboardingStore.saveApplication(appId, name, "PRODUCTION", redirectUrls);
        } catch (IOException e) {
            throw new EnableBankingApiException(
                    "Application creee (identifiant " + appId + ") mais identifiants non enregistres localement : "
                            + e.getMessage(),
                    e);
        }

        return appId;
    }

    /**
     * Appelle la creation d'application avec le jeton courant ; si Enable
     * Banking repond 401 (jeton expire), rafraichit le jeton puis reessaie
     * une seule fois.
     */
    @SuppressWarnings("unchecked")
    private String registerWithTokenRefresh(Map<String, Object> authData, Map<String, Object> appData) {
        String idToken = (String) authData.get("idToken");
        try {
            return controlPanelClient.registerApplication(idToken, appData);
        } catch (EnableBankingApiException e) {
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
                // Non bloquant : on poursuit avec le jeton rafraichi en memoire.
            }

            return controlPanelClient.registerApplication(newIdToken, appData);
        }
    }
}
