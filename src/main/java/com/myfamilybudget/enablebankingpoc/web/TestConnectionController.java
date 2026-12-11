package com.myfamilybudget.enablebankingpoc.web;

import com.myfamilybudget.enablebankingpoc.service.EnableBankingApiException;
import com.myfamilybudget.enablebankingpoc.service.EnableBankingClient;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TestConnectionController {

    private final EnableBankingClient client;

    public TestConnectionController(EnableBankingClient client) {
        this.client = client;
    }

    @GetMapping(value = "/api/enable-banking/test-connection", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> testConnection() {
        try {
            String body = client.getApplicationInfo();
            return ResponseEntity.ok(body);
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.PRECONDITION_FAILED)
                    .body("{\"error\": \"" + escape(e.getMessage()) + "\"}");
        } catch (EnableBankingApiException e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body("{\"error\": \"" + escape(e.getMessage()) + "\"}");
        }
    }

    private String escape(String value) {
        return value == null ? "" : value.replace("\"", "'").replace("\n", " ");
    }
}
