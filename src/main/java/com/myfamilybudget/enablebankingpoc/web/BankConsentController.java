package com.myfamilybudget.enablebankingpoc.web;

import com.myfamilybudget.enablebankingpoc.config.EnableBankingProperties;
import com.myfamilybudget.enablebankingpoc.onboarding.Credentials;
import com.myfamilybudget.enablebankingpoc.onboarding.MyFamilyBudgetEnvWriter;
import com.myfamilybudget.enablebankingpoc.onboarding.OnboardingStore;
import com.myfamilybudget.enablebankingpoc.service.EnableBankingApiException;
import com.myfamilybudget.enablebankingpoc.service.EnableBankingClient;
import com.myfamilybudget.enablebankingpoc.service.JwtService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Etape 2 du POC : flux de consentement bancaire complet, via redirection
 * en loopback (pas d'URL publique necessaire).
 *
 * Le callback (/callback) est expose directement par ce meme serveur
 * Spring/Tomcat (port 8080 par defaut) plutot que par un serveur HTTP
 * dedie : c'est l'option la plus simple puisque l'application tourne deja
 * en local sur ce port au moment ou l'utilisateur revient de sa banque.
 *
 * Important : l'URL de callback (enablebanking.redirect-url, par defaut
 * http://127.0.0.1:8080/callback) doit etre enregistree a l'identique
 * (port compris) dans la liste blanche du Control Panel Enable Banking
 * AVANT de demarrer un consentement.
 *
 * Limite assumee pour ce POC (usage local mono-utilisateur) : un seul
 * consentement "en cours" a la fois, l'etat (state) de la derniere
 * demande est garde en memoire le temps de l'aller-retour vers la banque.
 */
@RestController
public class BankConsentController {

    private final EnableBankingClient client;
    private final EnableBankingProperties properties;
    private final OnboardingStore onboardingStore;
    private final JwtService jwtService;
    private final MyFamilyBudgetEnvWriter envWriter;

    private volatile String pendingState;

    public BankConsentController(
            EnableBankingClient client, EnableBankingProperties properties, OnboardingStore onboardingStore,
            JwtService jwtService, MyFamilyBudgetEnvWriter envWriter) {
        this.client = client;
        this.properties = properties;
        this.onboardingStore = onboardingStore;
        this.jwtService = jwtService;
        this.envWriter = envWriter;
    }

    @GetMapping(value = "/api/enable-banking/banks", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> listBanks(@RequestParam(defaultValue = "FR") String country) {
        try {
            return ResponseEntity.ok(client.listAspsps(country));
        } catch (EnableBankingApiException e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(errorJson(e.getMessage()));
        }
    }

    @PostMapping(value = "/api/enable-banking/consent/start", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> startConsent(
            @RequestParam String aspspName,
            @RequestParam(defaultValue = "FR") String aspspCountry) {

        if (properties.getRedirectUrl() == null || properties.getRedirectUrl().isBlank()) {
            return ResponseEntity.status(HttpStatus.PRECONDITION_FAILED)
                    .body(errorJson("enablebanking.redirect-url (ou ENABLEBANKING_REDIRECT_URL) n'est pas renseigne"));
        }

        String state = UUID.randomUUID().toString();
        this.pendingState = state;

        try {
            String authorizationUrl = client.startAuthorization(
                    aspspName, aspspCountry, state, properties.getRedirectUrl());
            return ResponseEntity.ok("{\"url\": \"" + escapeJson(authorizationUrl) + "\"}");
        } catch (EnableBankingApiException e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(errorJson(e.getMessage()));
        }
    }

    /**
     * Contournement de diagnostic : recupere les transactions d'un compte
     * DEJA lie (par exemple via le bouton natif "Link accounts" du Control
     * Panel Enable Banking) sans repasser par /auth. Utile quand un compte
     * est deja actif cote Enable Banking mais que le flux /auth de ce POC
     * ne peut pas encore etre valide de bout en bout (ex. redirection cassee
     * cote ASPSP). L'UID se recupere dans le Control Panel, section comptes
     * de l'application ; il ne transite jamais par un tiers autre
     * qu'Enable Banking et ce serveur local.
     */
    @GetMapping(value = "/api/enable-banking/accounts/{uid}/transactions", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> transactionsByUid(@PathVariable String uid) {
        try {
            return ResponseEntity.ok(client.getTransactions(uid));
        } catch (EnableBankingApiException e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(errorJson(e.getMessage()));
        }
    }

    @GetMapping(value = "/callback", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> handleCallback(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String error,
            @RequestParam(required = false, name = "error_description") String errorDescription) {

        if (error != null) {
            return ResponseEntity.ok(renderPage("Consentement refuse ou annule",
                    "Erreur renvoyee par la banque : " + error
                            + (errorDescription != null ? " - " + errorDescription : "")));
        }

        if (code == null || code.isBlank()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(renderPage("Callback invalide", "Aucun parametre 'code' recu dans l'URL de retour."));
        }

        String expectedState = this.pendingState;
        if (expectedState == null || !expectedState.equals(state)) {
            // Securite minimale pour ce POC local : on avertit sans bloquer,
            // pour ne pas se retrouver bloque par un redemarrage de l'appli
            // entre le demarrage du consentement et le retour de la banque.
            return ResponseEntity.ok(renderPage("Avertissement : 'state' inattendu",
                    "Le parametre 'state' ne correspond pas a la derniere demande connue "
                            + "(redemarrage de l'appli entre-temps ?). Poursuite malgre tout avec le code recu."));
        }
        this.pendingState = null;

        try {
            String sessionJson = client.exchangeCodeForSession(code);
            List<EnableBankingClient.AccountSummary> accounts = client.extractAccountSummaries(sessionJson);

            if (accounts.isEmpty()) {
                return ResponseEntity.ok(renderPage("Session creee, mais aucun compte exploitable",
                        "Reponse de POST /sessions :\n" + sessionJson));
            }

            String firstAccountUid = accounts.get(0).uid();
            String transactionsJson = client.getTransactions(firstAccountUid);

            // Capture automatique, sans action manuelle de l'utilisateur : ce
            // depot n'a lui-meme plus besoin qu'on lui redonne ces comptes la
            // prochaine fois (utile pour le diagnostic, independamment de
            // MyFamilyBudget).
            String persistNote;
            try {
                onboardingStore.saveAccounts(accounts.stream()
                        .map(a -> Map.of("label", a.label(), "uid", a.uid()))
                        .toList());
                persistNote = "Comptes egalement enregistres localement (" + onboardingStore.homeDir() + ").";
            } catch (IOException e) {
                persistNote = "Attention : echec de l'enregistrement local des comptes (" + e.getMessage() + ").";
            }

            String mfbNote = writeOrDisplayForMyFamilyBudget(accounts);

            return ResponseEntity.ok(renderPage("Succes : transactions recuperees",
                    persistNote + "\n\n" + mfbNote
                            + "\n\n---\n\nReponse de POST /sessions :\n" + sessionJson
                            + "\n\nTransactions du compte " + firstAccountUid + " :\n" + transactionsJson));
        } catch (EnableBankingApiException e) {
            return ResponseEntity.ok(renderPage("Echec lors de l'echange ou de la recuperation", e.getMessage()));
        }
    }

    /**
     * Ecrit directement .env + secrets/enable-banking/private_key.pem dans
     * l'installation MyFamilyBudget si enablebanking.mfb-install-dir est
     * renseigne (voir MyFamilyBudgetEnvWriter) ; sinon, affiche l'ancien
     * bloc a copier-coller a la main, avec un rappel sur la variable a
     * renseigner pour automatiser cette etape.
     */
    private String writeOrDisplayForMyFamilyBudget(List<EnableBankingClient.AccountSummary> accounts) {
        Credentials credentials = jwtService.resolveCredentials();
        String applicationId = credentials.applicationId();

        if (!envWriter.isConfigured()) {
            String envAccounts = accounts.stream()
                    .map(EnableBankingClient.AccountSummary::asConfigEntry)
                    .collect(Collectors.joining(";"));
            String envBlock = "MYFAMILYBUDGET_ENABLE_BANKING_APPLICATION_ID=" + nullToEmpty(applicationId)
                    + "\nMYFAMILYBUDGET_ENABLE_BANKING_PRIVATE_KEY_PATH=" + credentials.privateKeyPath().toAbsolutePath()
                    + "\nMYFAMILYBUDGET_ENABLE_BANKING_ACCOUNTS=" + envAccounts;
            return "enablebanking.mfb-install-dir (ou ENABLEBANKING_MFB_INSTALL_DIR) n'est pas renseigne : "
                    + "voici le bloc a copier a la main dans le .env de MyFamilyBudget (ces valeurs sont liees "
                    + "a la session qui vient d'etre creee ; un compte lie lors d'une session precedente peut "
                    + "avoir un autre uid, perime depuis) :\n\n" + envBlock
                    + "\n\nRenseignez cette variable pour que cette etape s'automatise la prochaine fois.";
        }

        try {
            String privateKeyPem = Files.readString(credentials.privateKeyPath());
            MyFamilyBudgetEnvWriter.Result result = envWriter.writeOrUpdate(applicationId, privateKeyPem, accounts);
            return "Ecrit directement dans votre installation MyFamilyBudget :\n"
                    + "- " + result.envFile().toAbsolutePath() + "\n"
                    + "- " + result.privateKeyFile().toAbsolutePath()
                    + "\n\nRedemarrez MyFamilyBudget pour que la synchronisation bancaire automatique prenne "
                    + "en compte ce compte.";
        } catch (IOException e) {
            return "Echec de l'ecriture dans l'installation MyFamilyBudget (" + e.getMessage() + ") - "
                    + "verifiez enablebanking.mfb-install-dir et les droits d'ecriture sur ce repertoire.";
        }
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private String renderPage(String title, String body) {
        return "<!DOCTYPE html><html lang=\"fr\"><head><meta charset=\"UTF-8\">"
                + "<title>" + escapeHtml(title) + "</title>"
                + "<style>body{font-family:sans-serif;max-width:800px;margin:40px auto;padding:0 16px;}"
                + "pre{background:#f4f4f4;padding:12px;white-space:pre-wrap;word-break:break-word;border-radius:4px;}</style>"
                + "</head><body><h1>" + escapeHtml(title) + "</h1>"
                + "<pre>" + escapeHtml(body) + "</pre>"
                + "<p><a href=\"/\">Retour</a></p></body></html>";
    }

    private String errorJson(String message) {
        return "{\"error\": \"" + escapeJson(message) + "\"}";
    }

    private String escapeJson(String value) {
        return value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ");
    }

    private String escapeHtml(String value) {
        return value == null ? "" : value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }
}
