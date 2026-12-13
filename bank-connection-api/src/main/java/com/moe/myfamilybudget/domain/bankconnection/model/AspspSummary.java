package com.moe.myfamilybudget.domain.bankconnection.model;

/**
 * Banque (ASPSP) disponible dans Enable Banking pour un pays donné.
 */
public record AspspSummary(String name, String country, String logoUrl) {
}
