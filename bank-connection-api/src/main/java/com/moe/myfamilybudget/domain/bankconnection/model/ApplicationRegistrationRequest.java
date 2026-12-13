package com.moe.myfamilybudget.domain.bankconnection.model;

import java.util.List;

/**
 * Paramètres de création d'une application Enable Banking dans le Control Panel.
 */
public record ApplicationRegistrationRequest(
        String name,
        List<String> redirectUrls,
        String description,
        String gdprEmail,
        String privacyUrl,
        String termsUrl) {
}
