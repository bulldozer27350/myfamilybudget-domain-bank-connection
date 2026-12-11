package com.myfamilybudget.enablebankingpoc.service;

import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Etape 1 du POC : un seul appel, en lecture seule, qui ne touche a aucune
 * donnee bancaire. Sert uniquement a valider que le JWT genere est accepte
 * par Enable Banking.
 *
 * Reference : GET https://api.enablebanking.com/application
 * (https://enablebanking.com/docs/api/)
 */
@Service
public class EnableBankingClient {

    private static final String BASE_URL = "https://api.enablebanking.com";

    private final JwtService jwtService;
    private final RestClient restClient;

    public EnableBankingClient(JwtService jwtService) {
        this.jwtService = jwtService;
        this.restClient = RestClient.create(BASE_URL);
    }

    public String getApplicationInfo() {
        String jwt = jwtService.generateApiJwt();
        try {
            return restClient.get()
                    .uri("/application")
                    .header("Authorization", "Bearer " + jwt)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException e) {
            throw new EnableBankingApiException(
                    "Enable Banking a repondu avec le statut " + e.getStatusCode().value()
                            + " : " + e.getResponseBodyAsString(),
                    e);
        }
    }
}
