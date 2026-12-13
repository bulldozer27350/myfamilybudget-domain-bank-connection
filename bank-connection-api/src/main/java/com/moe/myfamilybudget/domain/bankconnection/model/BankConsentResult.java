package com.moe.myfamilybudget.domain.bankconnection.model;

import java.util.List;

/**
 * Résultat d'un consentement bancaire réussi, contenant les informations
 * nécessaires à la confirmation utilisateur et à la reconfiguration immédiate
 * de MyFamilyBudget.
 */
public record BankConsentResult(
        String bankName,
        String bankCountry,
        List<ConnectedAccount> accounts,
        BankConnectionCredentials credentials,
        String privateKeyPem) {
}
