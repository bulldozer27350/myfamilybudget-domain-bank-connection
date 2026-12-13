package com.moe.myfamilybudget.domain.bankconnection.core;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.moe.myfamilybudget.domain.bankconnection.model.AspspSummary;
import com.moe.myfamilybudget.domain.bankconnection.model.BankConnectionCredentials;
import com.moe.myfamilybudget.domain.bankconnection.model.BankConnectionException;
import com.moe.myfamilybudget.domain.bankconnection.model.ConnectedAccount;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Client HTTP de l'API bancaire Enable Banking (liste des banques, démarrage
 * d'autorisation, échange de code contre session). Sans dépendance Spring.
 */
public class EnableBankingApiClient {

    private static final String DEFAULT_BASE_URL = "https://api.enablebanking.com";
    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(15);

    private final String baseUrl;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final Supplier<BankConnectionCredentials> credentialsSupplier;
    private final Clock clock;

    public EnableBankingApiClient(Supplier<BankConnectionCredentials> credentialsSupplier) {
        this(
                DEFAULT_BASE_URL,
                HttpClient.newBuilder().connectTimeout(DEFAULT_TIMEOUT).build(),
                credentialsSupplier,
                Clock.systemUTC());
    }

    public EnableBankingApiClient(
            String baseUrl,
            HttpClient httpClient,
            Supplier<BankConnectionCredentials> credentialsSupplier,
            Clock clock) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.httpClient = httpClient;
        this.objectMapper = new ObjectMapper();
        this.credentialsSupplier = credentialsSupplier;
        this.clock = clock;
    }

    public List<AspspSummary> listAspsps(String country) {
        String effectiveCountry = (country == null || country.isBlank()) ? "FR" : country.trim().toUpperCase();
        String url = baseUrl + "/aspsps?country=" + URLEncoder.encode(effectiveCountry, StandardCharsets.UTF_8);
        String response = get(url);
        return parseAspsps(response, effectiveCountry);
    }

    public String startAuthorization(String aspspName, String aspspCountry, String state, String redirectUrl) {
        Map<String, Object> body = Map.of(
                "access", Map.of(
                        "valid_until", clock.instant().plus(90, ChronoUnit.DAYS).toString(),
                        "balances", true,
                        "transactions", true),
                "aspsp", Map.of("name", aspspName, "country", aspspCountry),
                "state", state,
                "redirect_url", redirectUrl,
                "psu_type", "personal");

        String response = postJson(baseUrl + "/auth", body);
        try {
            JsonNode node = objectMapper.readTree(response);
            JsonNode urlNode = node.get("url");
            if (urlNode == null || urlNode.isNull() || urlNode.asText().isBlank()) {
                throw new BankConnectionException("Réponse /auth sans champ 'url' exploitable : " + response);
            }
            return urlNode.asText();
        } catch (JsonProcessingException e) {
            throw new BankConnectionException("Réponse /auth illisible (JSON invalide) : " + e.getMessage(), e);
        }
    }

    public List<ConnectedAccount> exchangeCodeForSession(String code) {
        String response = postJson(baseUrl + "/sessions", Map.of("code", code));
        return extractAccountSummaries(response);
    }

    List<AspspSummary> parseAspsps(String json, String defaultCountry) {
        try {
            JsonNode root = objectMapper.readTree(json);
            JsonNode array = null;
            if (root.isArray()) {
                array = root;
            } else if (root.has("aspsps") && root.get("aspsps").isArray()) {
                array = root.get("aspsps");
            } else if (root.has("data") && root.get("data").isArray()) {
                array = root.get("data");
            }

            List<AspspSummary> result = new ArrayList<>();
            if (array == null) {
                return result;
            }
            for (JsonNode item : array) {
                String name = textOrNull(item, "name");
                if (name == null) {
                    name = textOrNull(item, "id");
                }
                if (name == null || name.isBlank()) {
                    continue;
                }
                String country = textOrNull(item, "country");
                String logo = textOrNull(item, "logo");
                if (logo == null) {
                    logo = textOrNull(item, "logo_url");
                }
                result.add(new AspspSummary(name, country != null ? country : defaultCountry, logo));
            }
            return result;
        } catch (JsonProcessingException e) {
            throw new BankConnectionException("Réponse /aspsps illisible (JSON invalide) : " + e.getMessage(), e);
        }
    }

    List<ConnectedAccount> extractAccountSummaries(String sessionJson) {
        List<ConnectedAccount> summaries = new ArrayList<>();
        try {
            JsonNode node = objectMapper.readTree(sessionJson);
            JsonNode accounts = node.get("accounts");
            if (accounts == null || !accounts.isArray()) {
                return summaries;
            }
            int index = 1;
            for (JsonNode account : accounts) {
                JsonNode uidNode = account.get("uid");
                if (uidNode == null || uidNode.isNull() || uidNode.asText().isBlank()) {
                    continue;
                }
                summaries.add(new ConnectedAccount(labelFor(account, index), uidNode.asText()));
                index++;
            }
            return summaries;
        } catch (JsonProcessingException e) {
            throw new BankConnectionException("Réponse /sessions illisible (JSON invalide) : " + e.getMessage(), e);
        }
    }

    private static String labelFor(JsonNode account, int index) {
        JsonNode accountId = account.get("account_id");
        if (accountId != null) {
            JsonNode iban = accountId.get("iban");
            if (iban != null && !iban.isNull() && !iban.asText().isBlank()) {
                return iban.asText();
            }
        }
        return "Compte " + index;
    }

    private static String textOrNull(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        String text = value.asText();
        return text.isBlank() ? null : text;
    }

    private String get(String url) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(DEFAULT_TIMEOUT)
                .header("Authorization", "Bearer " + issueJwt())
                .GET()
                .build();
        return send(request);
    }

    private String postJson(String url, Object body) {
        String jsonBody;
        try {
            jsonBody = objectMapper.writeValueAsString(body);
        } catch (JsonProcessingException e) {
            throw new BankConnectionException("Sérialisation JSON impossible : " + e.getMessage(), e);
        }

        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(DEFAULT_TIMEOUT)
                .header("Authorization", "Bearer " + issueJwt())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8))
                .build();
        return send(request);
    }

    private String send(HttpRequest request) {
        HttpResponse<String> response;
        try {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new BankConnectionException("Appel à Enable Banking impossible : " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BankConnectionException("Appel à Enable Banking interrompu", e);
        }

        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new BankConnectionException(
                    "Enable Banking a répondu avec le statut " + response.statusCode() + " : " + response.body(),
                    null,
                    response.statusCode());
        }
        return response.body();
    }

    private String issueJwt() {
        BankConnectionCredentials credentials = credentialsSupplier.get();
        try {
            String pem = Files.readString(credentials.privateKeyPath(), StandardCharsets.UTF_8);
            return new EnableBankingJwtSigner(pem, credentials.applicationId(), clock).issueToken();
        } catch (IOException e) {
            throw new BankConnectionException(
                    "Impossible de lire la clé privée (" + credentials.privateKeyPath() + ") : " + e.getMessage(), e);
        }
    }
}
