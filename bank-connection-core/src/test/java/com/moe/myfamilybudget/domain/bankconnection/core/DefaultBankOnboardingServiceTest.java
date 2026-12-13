package com.moe.myfamilybudget.domain.bankconnection.core;

import com.moe.myfamilybudget.domain.bankconnection.model.ApplicationRegistrationRequest;
import com.moe.myfamilybudget.domain.bankconnection.model.BankConnectionException;
import com.moe.myfamilybudget.domain.bankconnection.model.OnboardingStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DefaultBankOnboardingServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void shouldCompleteOnboardingAndRefreshExpiredToken() {
        ControlPanelClient cpClient = mock(ControlPanelClient.class);
        FileOnboardingStore store = new FileOnboardingStore(tempDir);
        DefaultBankOnboardingService service = new DefaultBankOnboardingService(cpClient, store, new KeyPairService());

        service.startEmailSignIn("user@example.com", "http://localhost:8080/api/bank-connection/cp-callback");
        verify(cpClient).startEmailSignIn("user@example.com", "http://localhost:8080/api/bank-connection/cp-callback");

        when(cpClient.completeEmailSignIn("user@example.com", "oob-123"))
                .thenReturn(Map.of("email", "user@example.com", "idToken", "expired", "refreshToken", "ref-1"));
        service.completeEmailSignIn("oob-123");

        when(cpClient.registerApplication(eq("expired"), any()))
                .thenThrow(new BankConnectionException("expired", null, 401));
        when(cpClient.refreshToken("ref-1"))
                .thenReturn(Map.of("id_token", "fresh-token", "refresh_token", "ref-2"));
        when(cpClient.registerApplication(eq("fresh-token"), any()))
                .thenReturn("app-uuid-1");

        String appId = service.registerApplication(new ApplicationRegistrationRequest(
                "MyFamilyBudget",
                List.of("https://localhost:8080/api/bank-connection/callback"),
                "Personal app",
                "user@example.com",
                "https://localhost:8080/legal/privacy",
                "https://localhost:8080/legal/terms"));

        assertThat(appId).isEqualTo("app-uuid-1");
        OnboardingStatus status = service.getStatus();
        assertThat(status.signedIn()).isTrue();
        assertThat(status.hasApplication()).isTrue();
        assertThat(status.email()).isEqualTo("user@example.com");
        assertThat(status.applicationId()).isEqualTo("app-uuid-1");
        assertThat(service.resolveCredentials().applicationId()).isEqualTo("app-uuid-1");
    }
}
