package com.myfamilybudget.enablebankingpoc.service;

import com.myfamilybudget.enablebankingpoc.config.EnableBankingProperties;
import com.myfamilybudget.enablebankingpoc.onboarding.Credentials;
import com.myfamilybudget.enablebankingpoc.onboarding.OnboardingStore;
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
 *
 * Les identifiants (application_id + cle privee) sont resolus a chaque
 * appel plutot qu'au demarrage, pour deux raisons : (1) un utilisateur sans
 * aucune configuration prealable doit pouvoir demarrer l'application puis
 * completer l'onboarding depuis l'IHM, sans redemarrage ; (2) une fois
 * l'onboarding termine, les identifiants generes doivent etre pris en
 * compte immediatement. Les variables d'environnement
 * ENABLEBANKING_APPLICATION_ID/ENABLEBANKING_PRIVATE_KEY_PATH restent
 * prioritaires quand elles sont renseignees (usage avance/technique,
 * retrocompatible avec les etapes precedentes de ce POC) ; a defaut, on
 * retombe sur l'application creee localement par l'onboarding.
 */
@Service
public class JwtService {

    private static final String ISSUER = "enablebanking.com";
    private static final String AUDIENCE = "api.enablebanking.com";
    private static final long VALIDITY_SECONDS = 3600;

    private final EnableBankingProperties properties;
    private final OnboardingStore onboardingStore;

    public JwtService(EnableBankingProperties properties, OnboardingStore onboardingStore) {
        this.properties = properties;
        this.onboardingStore = onboardingStore;
    }

    /**
     * Identifiants effectivement utilises pour signer les appels a Enable
     * Banking (meme resolution que generateApiJwt : variables
     * d'environnement en priorite, sinon application creee par
     * l'onboarding). Public pour que d'autres composants affichant ou
     * exportant l'application_id (ex. BankConsentController) utilisent la
     * MEME resolution, plutot que de relire EnableBankingProperties
     * directement et risquer d'obtenir une valeur vide quand seul
     * l'onboarding automatique a ete utilise.
     */
    public Credentials resolveCredentials() {
        String envApplicationId = properties.getApplicationId();
        String envPrivateKeyPath = properties.getPrivateKeyPath();

        if (envApplicationId != null && !envApplicationId.isBlank()
                && envPrivateKeyPath != null && !envPrivateKeyPath.isBlank()) {
            return new Credentials(envApplicationId, Path.of(envPrivateKeyPath));
        }

        return onboardingStore.loadApplicationCredentials()
                .orElseThrow(() -> new IllegalStateException(
                        "Aucune application Enable Banking n'est configuree : renseignez "
                                + "ENABLEBANKING_APPLICATION_ID/ENABLEBANKING_PRIVATE_KEY_PATH, "
                                + "ou terminez l'onboarding automatique depuis la page d'accueil."));
    }

    private PrivateKey loadPrivateKey(Path path) {
        try {
            String pem = Files.readString(path);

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
        } catch (IOException e) {
            throw new IllegalStateException("Impossible de lire la cle privee (" + path + ") : " + e.getMessage(), e);
        } catch (NoSuchAlgorithmException | InvalidKeySpecException e) {
            throw new IllegalStateException("Cle privee illisible (" + path + ") : " + e.getMessage(), e);
        }
    }

    public String generateApiJwt() {
        Credentials credentials = resolveCredentials();
        PrivateKey privateKey = loadPrivateKey(credentials.privateKeyPath());

        Instant now = Instant.now();

        return Jwts.builder()
                .header().add("kid", credentials.applicationId()).and()
                .claim("iss", ISSUER)
                .claim("aud", AUDIENCE)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(VALIDITY_SECONDS)))
                .signWith(privateKey, Jwts.SIG.RS256)
                .compact();
    }
}
