package com.moe.myfamilybudget.domain.bankconnection.core;

import com.moe.myfamilybudget.domain.bankconnection.model.AspspSummary;
import com.moe.myfamilybudget.domain.bankconnection.model.BankConnectionCredentials;
import com.moe.myfamilybudget.domain.bankconnection.model.BankConnectionException;
import com.moe.myfamilybudget.domain.bankconnection.model.BankConsentResult;
import com.moe.myfamilybudget.domain.bankconnection.model.ConnectedAccount;
import com.moe.myfamilybudget.domain.bankconnection.model.LastAspspSelection;
import com.moe.myfamilybudget.domain.bankconnection.port.OnboardingStore;
import com.moe.myfamilybudget.domain.bankconnection.service.BankConsentService;
import com.moe.myfamilybudget.domain.bankconnection.service.BankOnboardingService;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Implémentation par défaut du flux de consentement bancaire Enable Banking.
 * Sans dépendance Spring.
 */
public class DefaultBankConsentService implements BankConsentService {

    private record PendingAuthorization(String state, String aspspName, String aspspCountry) {
    }

    private final EnableBankingApiClient apiClient;
    private final OnboardingStore onboardingStore;
    private final BankOnboardingService onboardingService;

    private volatile PendingAuthorization pendingAuthorization;

    public DefaultBankConsentService(
            EnableBankingApiClient apiClient,
            OnboardingStore onboardingStore,
            BankOnboardingService onboardingService) {
        this.apiClient = apiClient;
        this.onboardingStore = onboardingStore;
        this.onboardingService = onboardingService;
    }

    @Override
    public List<AspspSummary> listBanks(String country) {
        return apiClient.listAspsps(country);
    }

    @Override
    public String startAuthorization(String aspspName, String aspspCountry, String redirectUrl) {
        if (aspspName == null || aspspName.isBlank()) {
            throw new IllegalArgumentException("Le nom de la banque est obligatoire.");
        }
        if (redirectUrl == null || redirectUrl.isBlank()) {
            throw new IllegalStateException("L'URL de redirection du consentement bancaire n'est pas renseignée.");
        }
        String effectiveCountry = (aspspCountry == null || aspspCountry.isBlank()) ? "FR" : aspspCountry.trim();
        String state = UUID.randomUUID().toString();
        this.pendingAuthorization = new PendingAuthorization(state, aspspName.trim(), effectiveCountry);
        return apiClient.startAuthorization(aspspName.trim(), effectiveCountry, state, redirectUrl);
    }

    @Override
    public BankConsentResult completeAuthorization(String code, String state) {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("Le paramètre 'code' est obligatoire.");
        }
        PendingAuthorization pending = this.pendingAuthorization;
        if (pending == null || !pending.state().equals(state)) {
            throw new BankConnectionException(
                    "L'état ('state') du retour bancaire est invalide ou a expiré. Relancez la connexion.");
        }
        this.pendingAuthorization = null;

        List<ConnectedAccount> accounts = apiClient.exchangeCodeForSession(code);
        if (accounts.isEmpty()) {
            throw new BankConnectionException("La session Enable Banking n'a retourné aucun compte exploitable.");
        }

        try {
            onboardingStore.saveAccounts(accounts);
        } catch (IOException e) {
            throw new BankConnectionException(
                    "Comptes récupérés mais échec de l'enregistrement local : " + e.getMessage(), e);
        }

        // Best-effort : sert uniquement au renouvellement en un clic (getLastAspsp), jamais à la
        // validité du consentement lui-même. Un échec d'écriture ici ne doit jamais faire échouer un
        // consentement par ailleurs réussi ; au pire, l'utilisateur repassera par la sélection manuelle
        // de sa banque la prochaine fois.
        try {
            onboardingStore.saveLastAspsp(new LastAspspSelection(pending.aspspName(), pending.aspspCountry()));
        } catch (IOException ignored) {
            // Non bloquant : voir commentaire ci-dessus.
        }

        BankConnectionCredentials credentials = onboardingService.resolveCredentials();
        String privateKeyPem = loadPrivateKeyPem(credentials);

        return new BankConsentResult(
                pending.aspspName(),
                pending.aspspCountry(),
                accounts,
                credentials,
                privateKeyPem);
    }

    @Override
    public List<ConnectedAccount> getConnectedAccounts() {
        return onboardingStore.loadAccounts();
    }

    @Override
    public Optional<LastAspspSelection> getLastAspsp() {
        return onboardingStore.loadLastAspsp();
    }

    private String loadPrivateKeyPem(BankConnectionCredentials credentials) {
        return onboardingStore.loadPrivateKeyPem()
                .orElseGet(() -> {
                    try {
                        return Files.readString(credentials.privateKeyPath(), StandardCharsets.UTF_8);
                    } catch (IOException e) {
                        throw new BankConnectionException(
                                "Impossible de lire la clé privée (" + credentials.privateKeyPath() + ") : "
                                        + e.getMessage(),
                                e);
                    }
                });
    }
}
