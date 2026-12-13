package com.moe.myfamilybudget.domain.bankconnection.core;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class EnableBankingJwtSignerTest {

    @Test
    void shouldGenerateKeyPairAndSignJwt() {
        KeyPairService keyPairService = new KeyPairService();
        KeyPairService.GeneratedKeyPair keyPair = keyPairService.generate();

        assertThat(keyPair.privateKeyPem()).startsWith("-----BEGIN PRIVATE KEY-----");
        assertThat(keyPair.publicKeyPem()).startsWith("-----BEGIN PUBLIC KEY-----");

        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-13T08:00:00Z"), ZoneOffset.UTC);
        EnableBankingJwtSigner signer = new EnableBankingJwtSigner(keyPair.privateKeyPem(), "app-123", fixedClock);
        String jwt = signer.issueToken();

        String[] parts = jwt.split("\\.");
        assertThat(parts).hasSize(3);
        assertThat(parts[0]).isNotBlank();
        assertThat(parts[1]).isNotBlank();
        assertThat(parts[2]).isNotBlank();
    }
}
