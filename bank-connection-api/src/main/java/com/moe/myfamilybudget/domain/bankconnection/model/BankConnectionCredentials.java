package com.moe.myfamilybudget.domain.bankconnection.model;

import java.nio.file.Path;

/**
 * Identifiants applicatifs Enable Banking prêts à l'emploi : identifiant
 * d'application (utilisé comme {@code kid} du JWT) et chemin vers la clé privée
 * PKCS#8 correspondante.
 */
public record BankConnectionCredentials(String applicationId, Path privateKeyPath) {
}
