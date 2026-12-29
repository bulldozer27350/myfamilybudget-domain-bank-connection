package com.moe.myfamilybudget.domain.bankconnection.core;

import com.moe.myfamilybudget.domain.bankconnection.model.AspspSummary;
import com.moe.myfamilybudget.domain.bankconnection.model.BankConnectionCredentials;
import com.moe.myfamilybudget.domain.bankconnection.model.BankConnectionException;
import com.moe.myfamilybudget.domain.bankconnection.model.BankConsentResult;
import com.moe.myfamilybudget.domain.bankconnection.model.ConnectedAccount;
import com.moe.myfamilybudget.domain.bankconnection.model.LastAspspSelection;
import com.moe.myfamilybudget.domain.bankconnection.service.BankOnboardingService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Clock;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DefaultBankConsentServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void shouldStartAndCompleteAuthorization() throws Exception {
        EnableBankingApiClient apiClient = mock(EnableBankingApiClient.class);
        FileOnboardingStore store = new FileOnboardingStore(tempDir);
        store.savePrivateKeyPem("-----BEGIN PRIVATE KEY-----\nTEST\n-----END PRIVATE KEY-----\n");
        store.saveApplication("app-1", "MFB", "PRODUCTION", List.of("https://localhost:8080/callback"));

        BankOnboardingService onboardingService = mock(BankOnboardingService.class);
        when(onboardingService.resolveCredentials())
                .thenReturn(new BankConnectionCredentials("app-1", tempDir.resolve("application-key.pem")));

        DefaultBankConsentService service = new DefaultBankConsentService(apiClient, store, onboardingService);

        when(apiClient.startAuthorization(eq("Boursorama"), eq("FR"), anyString(), eq("https://localhost:8080/callback")))
                .thenAnswer(inv -> "https://bank.example/auth?state=" + inv.getArgument(2));

        String authUrl = service.startAuthorization("Boursorama", "FR", "https://localhost:8080/callback");
        String state = authUrl.substring(authUrl.indexOf("state=") + 6);

        when(apiClient.exchangeCodeForSession("auth-code"))
                .thenReturn(List.of(new ConnectedAccount("FR761234", "uid-1")));

        BankConsentResult result = service.completeAuthorization("auth-code", state);

        assertThat(result.bankName()).isEqualTo("Boursorama");
        assertThat(result.bankCountry()).isEqualTo("FR");
        assertThat(result.accounts()).containsExactly(new ConnectedAccount("FR761234", "uid-1"));
        assertThat(service.getConnectedAccounts()).containsExactly(new ConnectedAccount("FR761234", "uid-1"));
        assertThat(service.getLastAspsp()).contains(new LastAspspSelection("Boursorama", "FR"));
    }

    @Test
    void shouldHaveNoLastAspspBeforeAnyConsent() {
        EnableBankingApiClient apiClient = mock(EnableBankingApiClient.class);
        FileOnboardingStore store = new FileOnboardingStore(tempDir);
        BankOnboardingService onboardingService = mock(BankOnboardingService.class);
        DefaultBankConsentService service = new DefaultBankConsentService(apiClient, store, onboardingService);

        assertThat(service.getLastAspsp()).isEmpty();
    }

    @Test
    void shouldPersistLastAspspAcrossRestarts() throws Exception {
        EnableBankingApiClient apiClient = mock(EnableBankingApiClient.class);
        FileOnboardingStore store = new FileOnboardingStore(tempDir);
        store.savePrivateKeyPem("-----BEGIN PRIVATE KEY-----\nTEST\n-----END PRIVATE KEY-----\n");
        store.saveApplication("app-1", "MFB", "PRODUCTION", List.of("https://localhost:8080/callback"));

        BankOnboardingService onboardingService = mock(BankOnboardingService.class);
        when(onboardingService.resolveCredentials())
                .thenReturn(new BankConnectionCredentials("app-1", tempDir.resolve("application-key.pem")));

        DefaultBankConsentService service = new DefaultBankConsentService(apiClient, store, onboardingService);
        when(apiClient.startAuthorization(eq("Boursorama"), eq("FR"), anyString(), eq("https://localhost:8080/callback")))
                .thenAnswer(inv -> "https://bank.example/auth?state=" + inv.getArgument(2));
        String authUrl = service.startAuthorization("Boursorama", "FR", "https://localhost:8080/callback");
        String state = authUrl.substring(authUrl.indexOf("state=") + 6);
        when(apiClient.exchangeCodeForSession("auth-code"))
                .thenReturn(List.of(new ConnectedAccount("FR761234", "uid-1")));
        service.completeAuthorization("auth-code", state);

        // Nouvelle instance de service sur le même répertoire de stockage : simule un redémarrage de
        // MyFamilyBudget. Le renouvellement en un clic doit retrouver la dernière banque sans elle.
        DefaultBankConsentService restarted =
                new DefaultBankConsentService(apiClient, new FileOnboardingStore(tempDir), onboardingService);
        assertThat(restarted.getLastAspsp()).contains(new LastAspspSelection("Boursorama", "FR"));
    }

    @Test
    void shouldRejectInvalidState() {
        EnableBankingApiClient apiClient = mock(EnableBankingApiClient.class);
        FileOnboardingStore store = new FileOnboardingStore(tempDir);
        BankOnboardingService onboardingService = mock(BankOnboardingService.class);
        DefaultBankConsentService service = new DefaultBankConsentService(apiClient, store, onboardingService);

        when(apiClient.startAuthorization(anyString(), anyString(), anyString(), anyString()))
                .thenReturn("https://bank.example/auth");
        service.startAuthorization("Boursorama", "FR", "https://localhost:8080/callback");

        assertThatThrownBy(() -> service.completeAuthorization("code", "wrong-state"))
                .isInstanceOf(BankConnectionException.class);
    }

    @Test
    void shouldParseAspspsAndAccountsWithNullIban() {
        EnableBankingApiClient client = new EnableBankingApiClient(
                "https://api.enablebanking.com",
                java.net.http.HttpClient.newHttpClient(),
                () -> null,
                Clock.systemUTC());

        List<AspspSummary> banks = client.parseAspsps(
                "{\"aspsps\":[{\"name\":\"BoursoBank\",\"country\":\"FR\",\"logo\":\"https://logo\"}]}",
                "FR");
        assertThat(banks).containsExactly(new AspspSummary("BoursoBank", "FR", "https://logo"));

        List<ConnectedAccount> accounts = client.extractAccountSummaries(
                "{\"accounts\":[{\"uid\":\"u1\",\"account_id\":{\"iban\":\"FR760001\"}},{\"uid\":\"u2\",\"account_id\":{\"iban\":null}}]}");
        assertThat(accounts).containsExactly(
                new ConnectedAccount("FR760001", "u1"),
                new ConnectedAccount("Compte 2", "u2"));
    }
}
