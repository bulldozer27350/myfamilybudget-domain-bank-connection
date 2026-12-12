package com.myfamilybudget.enablebankingpoc.onboarding;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.myfamilybudget.enablebankingpoc.service.EnableBankingApiException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Client du Control Panel Enable Banking (distinct de l'API bancaire
 * AISP/PISP), reconstruit d'apres le code source du CLI officiel Apache-2.0
 * enablebanking/enablebanking-cli (modules auth.py et cp_client.py) :
 *
 * - La connexion se fait par lien de connexion envoye par email
 *   ("magic link", mecanisme Firebase Auth "email link sign-in"), jamais
 *   par mot de passe : getOobConfirmationCode() declenche l'envoi de
 *   l'email, emailLinkSignin() echange le code recu (sur le callback
 *   loopback) contre un jeton de session.
 * - La creation d'application se fait par un simple appel authentifie par
 *   ce jeton, avec la cle publique de l'application (pas besoin d'un
 *   certificat eIDAS pour un usage personnel/restreint) et les URLs de
 *   redirection a autoriser des la creation.
 *
 * Attention : ce protocole n'a pas pu etre execute reellement avant
 * livraison (pas d'acces reseau vers Enable Banking dans l'environnement
 * de preparation de ce patch) ; il reprend fidelement le comportement du
 * CLI officiel, a confirmer en conditions reelles.
 */
@Service
public class ControlPanelClient {

    private static final String BASE_URL = "https://enablebanking.com";

    private final RestClient restClient = RestClient.create(BASE_URL);
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * Declenche l'envoi par Enable Banking d'un email contenant un lien de
     * connexion. Ce lien, une fois clique, redirige le navigateur vers
     * continueUrl avec un parametre "oobCode" dans la query string.
     */
    public void startEmailSignIn(String email, String continueUrl) {
        try {
            restClient.post()
                    .uri("/api/relyingparty/getOobConfirmationCode")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of(
                            "requestType", "EMAIL_SIGNIN",
                            "email", email,
                            "continueUrl", continueUrl,
                            "canHandleCodeInApp", true))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException e) {
            throw apiException(e);
        }
    }

    /**
     * Echange le "oobCode" recu sur le callback loopback contre un jeton de
     * session (idToken/refreshToken) permettant d'appeler le reste de
     * l'API du Control Panel.
     */
    public Map<String, Object> completeEmailSignIn(String email, String oobCode) {
        try {
            String response = restClient.post()
                    .uri("/api/relyingparty/emailLinkSignin")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("oobCode", oobCode, "email", email))
                    .retrieve()
                    .body(String.class);
            return parseJsonMap(response);
        } catch (RestClientResponseException e) {
            throw apiException(e);
        }
    }

    /**
     * Rafraichit un idToken expire a partir du refreshToken correspondant.
     */
    public Map<String, Object> refreshToken(String refreshToken) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "refresh_token");
        form.add("refresh_token", refreshToken);

        try {
            String response = restClient.post()
                    .uri("/api/token")
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(String.class);
            return parseJsonMap(response);
        } catch (RestClientResponseException e) {
            throw apiException(e);
        }
    }

    /**
     * Cree une application Enable Banking et renvoie son identifiant
     * ("app_id"). appData ne doit contenir que des entrees non nulles.
     */
    public String registerApplication(String idToken, Map<String, Object> appData) {
        Map<String, Object> filtered = new LinkedHashMap<>();
        appData.forEach((key, value) -> {
            if (value != null) {
                filtered.put(key, value);
            }
        });

        try {
            String response = restClient.post()
                    .uri("/api/applications")
                    .header("Authorization", "Bearer " + idToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(filtered)
                    .retrieve()
                    .body(String.class);

            JsonNode node = objectMapper.readTree(response);
            JsonNode appIdNode = node.get("app_id");
            if (appIdNode == null) {
                throw new EnableBankingApiException(
                        "Reponse de POST /api/applications sans champ 'app_id' exploitable : " + response, null);
            }
            return appIdNode.asText();
        } catch (RestClientResponseException e) {
            throw apiException(e);
        } catch (JsonProcessingException e) {
            throw new EnableBankingApiException(
                    "Reponse de POST /api/applications illisible (JSON invalide) : " + e.getMessage(), e);
        }
    }

    private Map<String, Object> parseJsonMap(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {
            });
        } catch (JsonProcessingException e) {
            throw new EnableBankingApiException(
                    "Reponse du Control Panel Enable Banking illisible (JSON invalide) : " + e.getMessage(), e);
        }
    }

    private EnableBankingApiException apiException(RestClientResponseException e) {
        int status = e.getStatusCode().value();
        return new EnableBankingApiException(
                "Le Control Panel Enable Banking a repondu avec le statut " + status
                        + " : " + e.getResponseBodyAsString(),
                e,
                status);
    }
}
