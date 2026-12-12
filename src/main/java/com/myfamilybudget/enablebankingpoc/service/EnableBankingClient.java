package com.myfamilybudget.enablebankingpoc.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Etape 1 du POC : un seul appel, en lecture seule, qui ne touche a aucune
 * donnee bancaire. Sert uniquement a valider que le JWT genere est accepte
 * par Enable Banking.
 *
 * Reference : GET https://api.enablebanking.com/application
 * (https://enablebanking.com/docs/api/)
 *
 * Etape 2 : flux de consentement bancaire complet (liste des banques,
 * demarrage de l'autorisation, echange du code recu sur le callback
 * loopback contre une session, recuperation des transactions).
 *
 * Attention : les noms exacts de champs attendus/renvoyes par l'API Enable
 * Banking (/auth, /sessions, /accounts/{uid}/transactions) sont repris de
 * la documentation officielle mais n'ont pas pu etre executes dans cet
 * environnement (pas d'acces reseau vers Enable Banking). A ajuster au
 * besoin d'apres les reponses reelles obtenues en local.
 */
@Service
public class EnableBankingClient {

    private static final String BASE_URL = "https://api.enablebanking.com";

    private final JwtService jwtService;
    private final RestClient restClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public EnableBankingClient(JwtService jwtService) {
        this.jwtService = jwtService;
        this.restClient = RestClient.create(BASE_URL);
    }

    public String getApplicationInfo() {
        try {
            return restClient.get()
                    .uri("/application")
                    .header("Authorization", "Bearer " + jwtService.generateApiJwt())
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException e) {
            throw apiException(e);
        }
    }

    /**
     * Liste les banques disponibles pour un pays donne (ex. "FR").
     * Reference : GET https://api.enablebanking.com/aspsps?country=FR
     */
    public String listAspsps(String country) {
        try {
            return restClient.get()
                    .uri(uriBuilder -> uriBuilder.path("/aspsps").queryParam("country", country).build())
                    .header("Authorization", "Bearer " + jwtService.generateApiJwt())
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException e) {
            throw apiException(e);
        }
    }

    /**
     * Demarre le flux de consentement bancaire et renvoie l'URL
     * d'autorisation vers laquelle rediriger le navigateur de l'utilisateur.
     * Reference : POST https://api.enablebanking.com/auth
     */
    public String startAuthorization(String aspspName, String aspspCountry, String state, String redirectUrl) {
        Map<String, Object> body = Map.of(
                "access", Map.of(
                        "valid_until", Instant.now().plus(90, ChronoUnit.DAYS).toString(),
                        "balances", true,
                        "transactions", true),
                "aspsp", Map.of("name", aspspName, "country", aspspCountry),
                "state", state,
                "redirect_url", redirectUrl,
                "psu_type", "personal");

        try {
            String response = restClient.post()
                    .uri("/auth")
                    .header("Authorization", "Bearer " + jwtService.generateApiJwt())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);

            JsonNode node = objectMapper.readTree(response);
            JsonNode urlNode = node.get("url");
            if (urlNode == null) {
                throw new EnableBankingApiException(
                        "Reponse /auth sans champ 'url' exploitable : " + response, null);
            }
            return urlNode.asText();
        } catch (RestClientResponseException e) {
            throw apiException(e);
        } catch (JsonProcessingException e) {
            throw new EnableBankingApiException("Reponse /auth illisible (JSON invalide) : " + e.getMessage(), e);
        }
    }

    /**
     * Echange le code recu sur le callback loopback contre une session
     * Enable Banking (qui porte la liste des comptes desormais autorises).
     * Reference : POST https://api.enablebanking.com/sessions
     */
    public String exchangeCodeForSession(String code) {
        try {
            return restClient.post()
                    .uri("/sessions")
                    .header("Authorization", "Bearer " + jwtService.generateApiJwt())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("code", code))
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException e) {
            throw apiException(e);
        }
    }

    /**
     * Extrait l'identifiant ("uid") du premier compte present dans la
     * reponse de POST /sessions, ou null si introuvable.
     */
    public String extractFirstAccountUid(String sessionJson) {
        try {
            JsonNode node = objectMapper.readTree(sessionJson);
            JsonNode accounts = node.get("accounts");
            if (accounts != null && accounts.isArray() && !accounts.isEmpty()) {
                JsonNode uid = accounts.get(0).get("uid");
                return uid != null ? uid.asText() : null;
            }
            return null;
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    /**
     * Compte expose par une session Enable Banking, au format attendu par
     * MyFamilyBudget pour MYFAMILYBUDGET_ENABLE_BANKING_ACCOUNTS (voir
     * bank-pointage-core, classe EnableBankingAccounts) :
     * "libelle|uid;libelle2|uid2;...". Le libelle est l'IBAN quand Enable
     * Banking le fournit (uniquement pour reference locale dans le .env,
     * jamais transmis a un tiers), sinon un nom generique.
     */
    public record AccountSummary(String label, String uid) {
        public String asConfigEntry() {
            return label + "|" + uid;
        }
    }

    /**
     * Extrait tous les comptes exploitables de la reponse de POST
     * /sessions, dans l'ordre renvoye par Enable Banking.
     */
    public List<AccountSummary> extractAccountSummaries(String sessionJson) {
        List<AccountSummary> summaries = new ArrayList<>();
        try {
            JsonNode node = objectMapper.readTree(sessionJson);
            JsonNode accounts = node.get("accounts");
            if (accounts == null || !accounts.isArray()) {
                return summaries;
            }
            int index = 1;
            for (JsonNode account : accounts) {
                JsonNode uidNode = account.get("uid");
                if (uidNode == null || uidNode.asText().isBlank()) {
                    continue;
                }
                summaries.add(new AccountSummary(labelFor(account, index), uidNode.asText()));
                index++;
            }
        } catch (JsonProcessingException e) {
            return summaries;
        }
        return summaries;
    }

    private String labelFor(JsonNode account, int index) {
        JsonNode accountId = account.get("account_id");
        if (accountId != null) {
            JsonNode iban = accountId.get("iban");
            // Attention : un champ JSON explicitement "iban": null est lu par
            // Jackson comme une instance de NullNode (non null cote Java) ;
            // iban.asText() renverrait alors litteralement la chaine "null".
            // Voir le bug constate : une entree affichee "null|<uid>" pour un
            // compte sans IBAN (ex. compte d'epargne).
            if (iban != null && !iban.isNull() && !iban.asText().isBlank()) {
                return iban.asText();
            }
        }
        return "Compte " + index;
    }

    /**
     * Recupere les transactions d'un compte autorise.
     * Reference : GET https://api.enablebanking.com/accounts/{uid}/transactions
     */
    public String getTransactions(String accountUid) {
        try {
            return restClient.get()
                    .uri("/accounts/{uid}/transactions", accountUid)
                    .header("Authorization", "Bearer " + jwtService.generateApiJwt())
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException e) {
            throw apiException(e);
        }
    }

    private EnableBankingApiException apiException(RestClientResponseException e) {
        return new EnableBankingApiException(
                "Enable Banking a repondu avec le statut " + e.getStatusCode().value()
                        + " : " + e.getResponseBodyAsString(),
                e);
    }
}
