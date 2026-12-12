package com.myfamilybudget.enablebankingpoc.onboarding;

import java.nio.file.Path;

/**
 * Identifiants applicatifs Enable Banking prets a l'emploi : identifiant
 * d'application (utilise comme "kid" du JWT) et chemin vers la cle privee
 * correspondante.
 */
public record Credentials(String applicationId, Path privateKeyPath) {
}
