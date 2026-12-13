package com.moe.myfamilybudget.domain.bankconnection.model;

/**
 * Compte bancaire exposé par une session Enable Banking, au format attendu par
 * {@code MYFAMILYBUDGET_ENABLE_BANKING_ACCOUNTS} ({@code libelle|uid}).
 */
public record ConnectedAccount(String label, String uid) {

    public String asConfigEntry() {
        return label + "|" + uid;
    }
}
