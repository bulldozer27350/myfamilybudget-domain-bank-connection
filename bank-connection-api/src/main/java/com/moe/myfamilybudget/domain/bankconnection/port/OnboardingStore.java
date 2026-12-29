package com.moe.myfamilybudget.domain.bankconnection.port;

import com.moe.myfamilybudget.domain.bankconnection.model.BankConnectionCredentials;
import com.moe.myfamilybudget.domain.bankconnection.model.ConnectedAccount;
import com.moe.myfamilybudget.domain.bankconnection.model.LastAspspSelection;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Port de persistance locale des identifiants Enable Banking obtenus pendant
 * l'onboarding (jeton Control Panel, application créée, clé privée, comptes
 * connectés).
 */
public interface OnboardingStore {

    void saveCpAuth(Map<String, Object> authData) throws IOException;

    Optional<Map<String, Object>> loadCpAuth();

    void savePrivateKeyPem(String pem) throws IOException;

    Optional<String> loadPrivateKeyPem();

    void saveApplication(String appId, String name, String environment, List<String> redirectUrls) throws IOException;

    boolean hasApplication();

    Optional<Map<String, Object>> loadApplication();

    Optional<BankConnectionCredentials> loadApplicationCredentials();

    void saveAccounts(List<ConnectedAccount> accounts) throws IOException;

    List<ConnectedAccount> loadAccounts();

    /**
     * Mémorise la banque d'un consentement réussi, pour permettre un renouvellement en un clic
     * (voir {@link LastAspspSelection}).
     */
    void saveLastAspsp(LastAspspSelection selection) throws IOException;

    Optional<LastAspspSelection> loadLastAspsp();

    void clear() throws IOException;
}
