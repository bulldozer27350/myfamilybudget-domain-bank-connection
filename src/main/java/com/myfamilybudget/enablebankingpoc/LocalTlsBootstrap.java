package com.myfamilybudget.enablebankingpoc;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Genere, au premier demarrage, un certificat auto-signe pour "localhost"
 * (format PKCS12) via l'outil keytool fourni avec le JDK (aucune dependance
 * supplementaire a installer). Necessaire pour que redirect-url puisse
 * utiliser le schema https exige par Enable Banking a l'enregistrement de
 * l'application (voir application.yml) : ce certificat ne sert qu'au
 * navigateur de l'utilisateur sur sa propre machine, jamais a une adresse
 * publique.
 *
 * Etant auto-signe, le navigateur affichera un avertissement de securite a
 * la premiere visite ("Votre connexion n'est pas privee" ou equivalent) :
 * c'est attendu, voir le README pour l'explication a donner a l'utilisateur.
 *
 * Le mot de passe du keystore est volontairement fixe et non secret : il ne
 * protege qu'un certificat TLS ephemere et purement local, pas la cle privee
 * de l'application Enable Banking elle-meme (celle-ci reste generee et
 * conservee separement, voir KeyPairService/OnboardingStore).
 */
final class LocalTlsBootstrap {

    static final String KEYSTORE_PASSWORD = "localhost-poc";
    static final String KEY_ALIAS = "localhost";

    private LocalTlsBootstrap() {
    }

    static Path ensureKeystore() {
        Path homeDir = Path.of(System.getProperty("user.home"), ".enablebanking-poc");
        Path keystorePath = homeDir.resolve("localhost-https.p12");

        if (Files.exists(keystorePath)) {
            return keystorePath;
        }

        try {
            Files.createDirectories(homeDir);

            boolean isWindows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
            Path keytool = Path.of(System.getProperty("java.home"), "bin", isWindows ? "keytool.exe" : "keytool");

            ProcessBuilder processBuilder = new ProcessBuilder(
                    keytool.toString(),
                    "-genkeypair",
                    "-alias", KEY_ALIAS,
                    "-keyalg", "RSA",
                    "-keysize", "2048",
                    "-validity", "3650",
                    "-keystore", keystorePath.toString(),
                    "-storetype", "PKCS12",
                    "-storepass", KEYSTORE_PASSWORD,
                    "-dname", "CN=localhost",
                    "-ext", "SAN=dns:localhost,ip:127.0.0.1")
                    .redirectErrorStream(true);

            Process process = processBuilder.start();
            String output = new String(process.getInputStream().readAllBytes());
            int exitCode = process.waitFor();

            if (exitCode != 0) {
                throw new IllegalStateException(
                        "Echec de generation du certificat local (keytool, code " + exitCode + ") : " + output);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Impossible de generer le certificat HTTPS local : " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Generation du certificat HTTPS local interrompue", e);
        }

        return keystorePath;
    }
}
