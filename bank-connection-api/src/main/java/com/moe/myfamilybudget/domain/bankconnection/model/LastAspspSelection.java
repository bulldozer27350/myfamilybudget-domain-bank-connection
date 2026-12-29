package com.moe.myfamilybudget.domain.bankconnection.model;

/**
 * Dernière banque (ASPSP) avec laquelle un consentement bancaire a été mené à bien, conservée pour
 * permettre un renouvellement en un clic : repartir directement en consentement DSP2 sans faire
 * reparcourir à l'utilisateur la sélection du pays puis de la banque dans la liste Enable Banking.
 */
public record LastAspspSelection(String aspspName, String aspspCountry) {
}
