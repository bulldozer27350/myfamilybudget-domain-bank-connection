package com.moe.myfamilybudget.domain.bankconnection.service;

import com.moe.myfamilybudget.domain.bankconnection.model.AspspSummary;
import com.moe.myfamilybudget.domain.bankconnection.model.BankConsentResult;
import com.moe.myfamilybudget.domain.bankconnection.model.ConnectedAccount;

import java.util.List;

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
}
