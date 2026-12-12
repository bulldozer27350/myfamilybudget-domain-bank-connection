package com.myfamilybudget.enablebankingpoc.web;

import com.myfamilybudget.enablebankingpoc.config.EnableBankingProperties;
import com.myfamilybudget.enablebankingpoc.onboarding.OnboardingService;
import com.myfamilybudget.enablebankingpoc.service.EnableBankingApiException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;

/**
 * Etape 0 du POC : onboarding automatique, sans que l'utilisateur n'ait
 * jamais a naviguer lui-meme dans le Control Panel Enable Banking. Seule
 * interaction incontournable : cliquer le lien recu par email.
 */
@RestController
public class OnboardingController {

    private final OnboardingService onboardingService;
    private final EnableBankingProperties properties;

    public OnboardingController(OnboardingService onboardingService, EnableBankingProperties properties) {
        this.onboardingService = onboardingService;
        this.properties = properties;
    }

    @GetMapping(value = "/api/onboarding/status", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> status() {
        boolean signedIn = onboardingService.isSignedIn();
        boolean hasApplication = onboardingService.hasApplication();
        String email = onboardingService.signedInEmail();
        String applicationId = onboardingService.applicationId();

        String json = "{"
                + "\"signedIn\": " + signedIn + ", "
                + "\"hasApplication\": " + hasApplication + ", "
                + "\"email\": " + jsonStringOrNull(email) + ", "
                + "\"applicationId\": " + jsonStringOrNull(applicationId)
                + "}";
        return ResponseEntity.ok(json);
    }

    @PostMapping(value = "/api/onboarding/start-signin", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> startSignIn(@RequestParam String email) {
        try {
            onboardingService.startEmailSignIn(email);
            return ResponseEntity.ok("{\"status\": \"email_sent\"}");
        } catch (RuntimeException e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(errorJson(e.getMessage()));
        }
    }

    @GetMapping(value = "/onboarding/cp-callback", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> cpCallback(@RequestParam(required = false) String oobCode) {
        if (oobCode == null || oobCode.isBlank()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(renderPage("Lien invalide", "Aucun parametre 'oobCode' recu dans l'URL de retour."));
        }

        try {
            onboardingService.completeEmailSignIn(oobCode);
            return ResponseEntity.ok(renderPage("Connexion reussie",
                    "Vous etes connecte au Control Panel Enable Banking. "
                            + "Retournez sur l'onglet ou se trouve l'application de test : "
                            + "elle detecte automatiquement la connexion et propose l'etape suivante "
                            + "(creation de votre application)."));
        } catch (RuntimeException e) {
            return ResponseEntity.ok(renderPage("Echec de la connexion", String.valueOf(e.getMessage())));
        }
    }

    @PostMapping(value = "/api/onboarding/register-application", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> registerApplication(
            @RequestParam(defaultValue = "MyFamilyBudget - usage personnel") String name,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) String gdprEmail,
            @RequestParam(required = false) String privacyUrl,
            @RequestParam(required = false) String termsUrl) {

        if (properties.getRedirectUrl() == null || properties.getRedirectUrl().isBlank()) {
            return ResponseEntity.status(HttpStatus.PRECONDITION_FAILED)
                    .body(errorJson("enablebanking.redirect-url (ou ENABLEBANKING_REDIRECT_URL) n'est pas renseigne"));
        }

        String effectiveDescription = (description == null || description.isBlank())
                ? "Application personnelle generee automatiquement par le POC MyFamilyBudget" : description;
        String effectiveGdprEmail = (gdprEmail == null || gdprEmail.isBlank())
                ? onboardingService.signedInEmail() : gdprEmail;
        // Enable Banking exige privacy_url/terms_url pour une application de
        // production (champs affiches a l'utilisateur pendant le
        // consentement bancaire) ; on sert nous-memes ces deux pages, sur la
        // meme origine que redirect-url, pour ne rien demander a l'utilisateur.
        String effectivePrivacyUrl = (privacyUrl == null || privacyUrl.isBlank())
                ? legalUrl("/legal/privacy") : privacyUrl;
        String effectiveTermsUrl = (termsUrl == null || termsUrl.isBlank())
                ? legalUrl("/legal/terms") : termsUrl;

        try {
            String appId = onboardingService.registerApplication(
                    name,
                    List.of(properties.getRedirectUrl()),
                    effectiveDescription,
                    effectiveGdprEmail,
                    effectivePrivacyUrl,
                    effectiveTermsUrl);
            return ResponseEntity.ok("{\"applicationId\": " + jsonStringOrNull(appId) + "}");
        } catch (EnableBankingApiException e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(errorJson(e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.PRECONDITION_FAILED).body(errorJson(e.getMessage()));
        }
    }

    @GetMapping(value = "/legal/privacy", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> privacyPolicy() {
        return ResponseEntity.ok(renderPage("Politique de confidentialite",
                "Application personnelle et non commerciale, utilisee uniquement par son proprietaire "
                        + "pour connecter son propre compte bancaire via Enable Banking depuis MyFamilyBudget. "
                        + "Aucune donnee n'est transmise a un tiers autre qu'Enable Banking lui-meme, qui sert "
                        + "d'intermediaire technique agree avec la banque concernee."));
    }

    @GetMapping(value = "/legal/terms", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> termsOfService() {
        return ResponseEntity.ok(renderPage("Conditions d'utilisation",
                "Application personnelle et non commerciale. Son utilisation se limite a la connexion, "
                        + "par son proprietaire, de son propre compte bancaire via Enable Banking."));
    }

    /**
     * Construit une URL sur la meme origine (schema/hote/port) que
     * enablebanking.redirect-url, pour que privacy_url/terms_url restent
     * coherentes avec elle sans configuration separee.
     */
    private String legalUrl(String path) {
        try {
            URI redirectUri = new URI(properties.getRedirectUrl());
            return new URI(redirectUri.getScheme(), null, redirectUri.getHost(), redirectUri.getPort(), path, null, null)
                    .toString();
        } catch (URISyntaxException e) {
            throw new IllegalStateException(
                    "enablebanking.redirect-url n'est pas une URL valide : " + properties.getRedirectUrl(), e);
        }
    }

    private String renderPage(String title, String body) {
        return "<!DOCTYPE html><html lang=\"fr\"><head><meta charset=\"UTF-8\">"
                + "<title>" + escapeHtml(title) + "</title>"
                + "<style>body{font-family:sans-serif;max-width:700px;margin:60px auto;padding:0 16px;}</style>"
                + "</head><body><h1>" + escapeHtml(title) + "</h1>"
                + "<p>" + escapeHtml(body) + "</p></body></html>";
    }

    private String jsonStringOrNull(String value) {
        return value == null ? "null" : "\"" + escapeJson(value) + "\"";
    }

    private String errorJson(String message) {
        return "{\"error\": " + jsonStringOrNull(message) + "}";
    }

    private String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ");
    }

    private String escapeHtml(String value) {
        return value == null ? "" : value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }
}
