package com.myfamilybudget.enablebankingpoc.onboarding;

import org.springframework.stereotype.Service;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

/**
 * Genere une paire de cles RSA pour une nouvelle application Enable
 * Banking, sans aucune dependance externe (ni OpenSSL, ni Bouncy Castle) :
 * - la cle privee est encodee au format PKCS8 (format directement compris
 *   par JwtService, pas de conversion PKCS1->PKCS8 necessaire) ;
 * - la cle publique est encodee au format X.509 (SubjectPublicKeyInfo).
 *
 * Le CLI officiel Enable Banking accepte explicitement "un certificat ou
 * une cle publique" pour declarer une application : on envoie donc la cle
 * publique brute, ce qui evite d'avoir a generer un certificat auto-signe.
 */
@Service
public class KeyPairService {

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

    private String toPem(String type, byte[] der) {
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
