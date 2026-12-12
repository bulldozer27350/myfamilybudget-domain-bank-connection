package com.myfamilybudget.enablebankingpoc.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Identifiants de l'application Enable Banking de l'utilisateur.
 * Renseignes via les proprietes "enablebanking.application-id" /
 * "enablebanking.private-key-path" (ou les variables d'environnement
 * ENABLEBANKING_APPLICATION_ID / ENABLEBANKING_PRIVATE_KEY_PATH).
 */
@ConfigurationProperties(prefix = "enablebanking")
public class EnableBankingProperties {

    /**
     * Identifiant de l'application, tel qu'affiche dans le Control Panel
     * Enable Banking (champ "kid" du JWT).
     */
    private String applicationId;

    /**
     * Chemin absolu vers le fichier .pem de la cle privee associee a
     * l'application (celle generee/telechargee lors de l'enregistrement
     * de l'application).
     */
    private String privateKeyPath;

    /**
     * URL de redirection en loopback declaree dans le Control Panel Enable
     * Banking (liste blanche), utilisee pour le flux de consentement
     * bancaire. Doit correspondre EXACTEMENT a celle enregistree cote
     * Enable Banking, port compris.
     *
     * POST /api/applications rejette le schema "http" tel quel ("unsupported
     * scheme"), quel que soit l'hote (127.0.0.1 comme localhost) : le schema
     * doit donc etre "https", y compris pour une adresse purement locale.
     * Voir application.yml pour le detail de cette contrainte, constatee en
     * conditions reelles.
     */
    private String redirectUrl;

    /**
     * URL de redirection en loopback utilisee uniquement pour le lien de
     * connexion ("magic link") envoye par email lors de la connexion au
     * Control Panel Enable Banking (onboarding). Distincte de redirectUrl,
     * qui sert au consentement bancaire : celle-ci n'a pas besoin d'etre
     * enregistree dans une liste blanche, elle est libre.
     */
    private String controlPanelCallbackUrl;

    /**
     * Repertoire d'installation de MyFamilyBudget (celui qui contient
     * MyFamilyBudget.jar/.bat, ou le repertoire monte comme racine du
     * conteneur Docker) : c'est la que ce POC ecrit directement le .env et
     * secrets/enable-banking/private_key.pem a l'issue d'un consentement
     * reussi, plutot que d'afficher un bloc a copier-coller a la main.
     * Laisser vide pour conserver l'ancien comportement (bloc affiche).
     */
    private String mfbInstallDir;

    public String getApplicationId() {
        return applicationId;
    }

    public void setApplicationId(String applicationId) {
        this.applicationId = applicationId;
    }

    public String getPrivateKeyPath() {
        return privateKeyPath;
    }

    public void setPrivateKeyPath(String privateKeyPath) {
        this.privateKeyPath = privateKeyPath;
    }

    public String getRedirectUrl() {
        return redirectUrl;
    }

    public void setRedirectUrl(String redirectUrl) {
        this.redirectUrl = redirectUrl;
    }

    public String getControlPanelCallbackUrl() {
        return controlPanelCallbackUrl;
    }

    public void setControlPanelCallbackUrl(String controlPanelCallbackUrl) {
        this.controlPanelCallbackUrl = controlPanelCallbackUrl;
    }

    public String getMfbInstallDir() {
        return mfbInstallDir;
    }

    public void setMfbInstallDir(String mfbInstallDir) {
        this.mfbInstallDir = mfbInstallDir;
    }
}
