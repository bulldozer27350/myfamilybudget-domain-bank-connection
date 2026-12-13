package com.moe.myfamilybudget.domain.bankconnection.core;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.moe.myfamilybudget.domain.bankconnection.model.BankConnectionException;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Client HTTP du Control Panel Enable Banking (Firebase Auth + enregistrement d'application).
 * Sans dépendance Spring : utilise {@link HttpClient} du JDK.
 */
public class ControlPanelClient {

    private static final String DEFAULT_BASE_URL = "https://enablebanking.com";
    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(15);

    private final String baseUrl;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;

    public ControlPanelClient() {
        this(DEFAULT_BASE_URL, HttpClient.newBuilder().connectTimeout(DEFAULT_TIMEOUT).build());
    }

    public ControlPanelClient(String baseUrl, HttpClient httpClient) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.httpClient = httpClient;
        this.objectMapper = new ObjectMapper();
    }

    public void startEmailSignIn(String email, String continueUrl) {
        postJson(
                baseUrl + "/api/relyingparty/getOobConfirmationCode",
                null,
                Map.of(
                        "requestType", "EMAIL_SIGNIN",
                        "email", email,
                        "continueUrl", continueUrl,
                        "canHandleCodeInApp", true));
    }

    public Map<String, Object> completeEmailSignIn(String email, String oobCode) {
        String response = postJson(
                baseUrl + "/api/relyingparty/emailLinkSignin",
                null,
                Map.of("oobCode", oobCode, "email", email));
        return parseJsonMap(response);
    }

    public Map<String, Object> refreshToken(String refreshToken) {
        String formBody = "grant_type=refresh_token&refresh_token="
                + URLEncoder.encode(refreshToken, StandardCharsets.UTF_8);

        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/api/token"))
                .timeout(DEFAULT_TIMEOUT)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(formBody, StandardCharsets.UTF_8))
                .build();

        String response = send(request);
        return parseJsonMap(response);
    }

    public String registerApplication(String idToken, Map<String, Object> appData) {
        Map<String, Object> filtered = new LinkedHashMap<>();
        appData.forEach((key, value) -> {
            if (value != null) {
                filtered.put(key, value);
            }
        });

        String response = postJson(baseUrl + "/api/applications", idToken, filtered);
        try {
            JsonNode node = objectMapper.readTree(response);
            JsonNode appIdNode = node.get("app_id");
            if (appIdNode == null || appIdNode.isNull() || appIdNode.asText().isBlank()) {
                throw new BankConnectionException(
                        "Réponse de POST /api/applications sans champ 'app_id' exploitable : " + response);
            }
            return appIdNode.asText();
        } catch (JsonProcessingException e) {
            throw new BankConnectionException(
                    "Réponse de POST /api/applications illisible (JSON invalide) : " + e.getMessage(), e);
        }
    }

    private String postJson(String url, String bearerToken, Object body) {
        String jsonBody;
        try {
            jsonBody = objectMapper.writeValueAsString(body);
        } catch (JsonProcessingException e) {
            throw new BankConnectionException("Sérialisation JSON impossible : " + e.getMessage(), e);
        }

        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                .timeout(DEFAULT_TIMEOUT)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8));
        if (bearerToken != null && !bearerToken.isBlank()) {
            builder.header("Authorization", "Bearer " + bearerToken);
        }
        return send(builder.build());
    }

    private String send(HttpRequest request) {
        HttpResponse<String> response;
        try {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new BankConnectionException(
                    "Appel au Control Panel Enable Banking impossible : " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BankConnectionException("Appel au Control Panel Enable Banking interrompu", e);
        }

        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new BankConnectionException(
                    "Le Control Panel Enable Banking a répondu avec le statut " + response.statusCode()
                            + " : " + response.body(),
                    null,
                    response.statusCode());
        }
        return response.body();
    }

    private Map<String, Object> parseJsonMap(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {
            });
        } catch (JsonProcessingException e) {
            throw new BankConnectionException(
                    "Réponse du Control Panel Enable Banking illisible (JSON invalide) : " + e.getMessage(), e);
        }
    }
}
