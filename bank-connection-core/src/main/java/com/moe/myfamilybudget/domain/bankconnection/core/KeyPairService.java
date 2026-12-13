package com.moe.myfamilybudget.domain.bankconnection.core;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

/**
 * Génère une paire de clés RSA 2048 bits pour une nouvelle application Enable
 * Banking, sans dépendance externe : clé privée PKCS#8 et clé publique X.509.
 */
public final class KeyPairService {

    public record GeneratedKeyPair(String privateKeyPem, String publicKeyPem) {
    }

    public GeneratedKeyPair generate() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair keyPair = generator.generateKeyPair();
            return new GeneratedKeyPair(
                    toPem("PRIVATE KEY", keyPair.getPrivate().getEncoded()),
                    toPem("PUBLIC KEY", keyPair.getPublic().getEncoded()));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Algorithme RSA indisponible dans cette JVM", e);
        }
    }

    private static String toPem(String type, byte[] der) {
        String base64 = Base64.getEncoder().encodeToString(der);
        StringBuilder sb = new StringBuilder();
        sb.append("-----BEGIN ").append(type).append("-----\n");
        for (int i = 0; i < base64.length(); i += 64) {
            sb.append(base64, i, Math.min(i + 64, base64.length())).append('\n');
        }
        sb.append("-----END ").append(type).append("-----\n");
        return sb.toString();
    }
}
