package com.myfamilybudget.enablebankingpoc.service;

import com.myfamilybudget.enablebankingpoc.config.EnableBankingProperties;
import io.jsonwebtoken.Jwts;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;

/**
 * Construit le JWT applicatif attendu par l'API Enable Banking :
 * header {alg: RS256, kid: <application_id>}, payload {iss, aud, iat, exp},
 * signe avec la cle privee associee a l'application.
 *
 * Reference : https://enablebanking.com/docs/api/quick-start/
 */
@Service
public class JwtService {

    private static final String ISSUER = "enablebanking.com";
    private static final String AUDIENCE = "api.enablebanking.com";
    private static final long VALIDITY_SECONDS = 3600;

    private final EnableBankingProperties properties;
    private final PrivateKey privateKey;

    public JwtService(EnableBankingProperties properties) throws IOException, NoSuchAlgorithmException, InvalidKeySpecException {
        this.properties = properties;
        this.privateKey = loadPrivateKey(properties.getPrivateKeyPath());
    }

    private PrivateKey loadPrivateKey(String path) throws IOException, NoSuchAlgorithmException, InvalidKeySpecException {
        if (path == null || path.isBlank()) {
            throw new IllegalStateException(
                    "enablebanking.private-key-path (ou ENABLEBANKING_PRIVATE_KEY_PATH) n'est pas renseigne");
        }

        String pem = Files.readString(Path.of(path));

        if (pem.contains("BEGIN RSA PRIVATE KEY")) {
            throw new IllegalStateException(
                    "La cle fournie est au format PKCS#1 (-----BEGIN RSA PRIVATE KEY-----). "
                            + "Convertissez-la d'abord en PKCS#8 : "
                            + "openssl pkcs8 -topk8 -nocrypt -in " + path + " -out " + path + ".pkcs8.pem");
        }

        String base64 = pem
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replaceAll("\\s", "");

        byte[] der = Base64.getDecoder().decode(base64);
        PKCS8EncodedKeySpec keySpec = new PKCS8EncodedKeySpec(der);
        KeyFactory keyFactory = KeyFactory.getInstance("RSA");
        return keyFactory.generatePrivate(keySpec);
    }

    public String generateApiJwt() {
        if (properties.getApplicationId() == null || properties.getApplicationId().isBlank()) {
            throw new IllegalStateException(
                    "enablebanking.application-id (ou ENABLEBANKING_APPLICATION_ID) n'est pas renseigne");
        }

        Instant now = Instant.now();

        return Jwts.builder()
                .header().add("kid", properties.getApplicationId()).and()
                .claim("iss", ISSUER)
                .claim("aud", AUDIENCE)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(VALIDITY_SECONDS)))
                .signWith(privateKey, Jwts.SIG.RS256)
                .compact();
    }
}
