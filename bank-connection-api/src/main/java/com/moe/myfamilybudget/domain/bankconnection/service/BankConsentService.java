package com.moe.myfamilybudget.domain.bankconnection.service;

import com.moe.myfamilybudget.domain.bankconnection.model.AspspSummary;
import com.moe.myfamilybudget.domain.bankconnection.model.BankConsentResult;
import com.moe.myfamilybudget.domain.bankconnection.model.ConnectedAccount;
import com.moe.myfamilybudget.domain.bankconnection.model.LastAspspSelection;

import java.util.List;
import java.util.Optional;

/**
 * Service gérant le flux de consentement bancaire Enable Banking (liste des
 * banques par pays, démarrage de l'autorisation OAuth/DSP2, échange du code
 * de retour contre une session et extraction des comptes).
 */
public interface BankConsentService {

    List<AspspSummary> listBanks(String country);

    String startAuthorization(String aspspName, String aspspCountry, String redirectUrl);

    BankConsentResult completeAuthorization(String code, String state);

    List<ConnectedAccount> getConnectedAccounts();

    /**
     * Dernière banque avec laquelle un consentement a été mené à bien, si disponible, pour permettre
     * un renouvellement en un clic sans repasser par la sélection du pays puis de la banque (voir
     * {@link #startAuthorization}).
     */
    Optional<LastAspspSelection> getLastAspsp();
}
