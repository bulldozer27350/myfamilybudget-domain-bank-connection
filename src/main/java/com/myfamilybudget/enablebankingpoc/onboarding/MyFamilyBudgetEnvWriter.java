package com.myfamilybudget.enablebankingpoc.onboarding;

import com.myfamilybudget.enablebankingpoc.config.EnableBankingProperties;
import com.myfamilybudget.enablebankingpoc.service.EnableBankingClient.AccountSummary;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Ecrit DIRECTEMENT les trois valeurs necessaires a la recuperation des
 * transactions dans l'installation MyFamilyBudget de l'utilisateur, plutot
 * que de les afficher a copier-coller a la main (risque d'erreur de
 * manipulation sur un fichier de configuration par quelqu'un de non
 * technique).
 *
 * <p>Deux fichiers sont touches, dans le repertoire d'installation de
 * MyFamilyBudget ({@code enablebanking.mfb-install-dir}) :</p>
 * <ul>
 *   <li>{@code secrets/enable-banking/private_key.pem} -- la cle privee de
 *       l'application (meme emplacement que celui documente pour Docker,
 *       voir {@code secrets/enable-banking/README.md} cote MyFamilyBudget) ;</li>
 *   <li>{@code .env} -- les trois variables MYFAMILYBUDGET_ENABLE_BANKING_*,
 *       inserees/mises a jour SANS toucher au reste du fichier (autres
 *       variables, commentaires). Lu par MyFamilyBudget au demarrage via
 *       DotEnvLoader, pour les installations hors Docker.</li>
 * </ul>
 *
 * <p>Ce fichier {@code .env} est celui de l'installation MyFamilyBudget,
 * PAS celui de ce POC : ce dernier n'a pas de .env propre, il persiste ses
 * propres identifiants via {@link OnboardingStore}.</p>
 */
@Service
public class MyFamilyBudgetEnvWriter {

    private static final String KEY_APPLICATION_ID = "MYFAMILYBUDGET_ENABLE_BANKING_APPLICATION_ID";
    private static final String KEY_PRIVATE_KEY_PATH = "MYFAMILYBUDGET_ENABLE_BANKING_PRIVATE_KEY_PATH";
    private static final String KEY_ACCOUNTS = "MYFAMILYBUDGET_ENABLE_BANKING_ACCOUNTS";

    private final EnableBankingProperties properties;

    public MyFamilyBudgetEnvWriter(EnableBankingProperties properties) {
        this.properties = properties;
    }

    /** Resultat de l'ecriture, pour affichage/confirmation dans l'IHM. */
    public record Result(Path envFile, Path privateKeyFile) {
    }

    public boolean isConfigured() {
        String installDir = properties.getMfbInstallDir();
        return installDir != null && !installDir.isBlank();
    }

    /**
     * Copie la cle privee dans {@code secrets/enable-banking/private_key.pem}
     * puis met a jour (ou cree) le {@code .env} de l'installation
     * MyFamilyBudget avec l'application_id, le chemin de cette copie, et la
     * liste des comptes. Les lignes autres que les trois variables Enable
     * Banking sont preservees telles quelles.
     */
    public Result writeOrUpdate(String applicationId, String privateKeyPem, List<AccountSummary> accounts)
            throws IOException {
        Path installDir = Path.of(properties.getMfbInstallDir());

        Path secretsDir = installDir.resolve("secrets").resolve("enable-banking");
        Files.createDirectories(secretsDir);
        Path privateKeyFile = secretsDir.resolve("private_key.pem");
        Files.writeString(privateKeyFile, privateKeyPem, StandardCharsets.UTF_8);

        String accountsValue = accounts.stream()
                .map(AccountSummary::asConfigEntry)
                .collect(Collectors.joining(";"));

        Path envFile = installDir.resolve(".env");
        updateEnvFile(envFile, Map.of(
                KEY_APPLICATION_ID, applicationId,
                KEY_PRIVATE_KEY_PATH, privateKeyFile.toAbsolutePath().toString(),
                KEY_ACCOUNTS, accountsValue));

        return new Result(envFile, privateKeyFile);
    }

    /**
     * Met a jour les cles fournies dans le fichier .env indique, en
     * conservant toutes les autres lignes (variables non concernees,
     * commentaires, lignes vides) et leur position. Les cles absentes du
     * fichier sont ajoutees a la fin. Le fichier est cree s'il n'existe pas
     * encore. Les fins de ligne utilisees sont celles du systeme
     * d'exploitation courant (CRLF sous Windows).
     */
    private void updateEnvFile(Path envFile, Map<String, String> values) throws IOException {
        List<String> existingLines = Files.isReadable(envFile)
                ? Files.readAllLines(envFile, StandardCharsets.UTF_8)
                : List.of();

        Map<String, String> remaining = new LinkedHashMap<>(values);
        List<String> result = new ArrayList<>();

        for (String line : existingLines) {
            String key = keyOf(line);
            if (key != null && remaining.containsKey(key)) {
                result.add(key + "=" + remaining.remove(key));
            } else {
                result.add(line);
            }
        }

        // Variables absentes du fichier existant : ajoutees a la fin.
        for (Map.Entry<String, String> entry : remaining.entrySet()) {
            result.add(entry.getKey() + "=" + entry.getValue());
        }

        String lineSeparator = System.lineSeparator();
        String content = String.join(lineSeparator, result) + lineSeparator;
        Files.writeString(envFile, content, StandardCharsets.UTF_8);
    }

    /** Nom de la variable sur une ligne {@code CLE=VALEUR}, ou null si la ligne n'en est pas une. */
    private String keyOf(String line) {
        String trimmed = line.strip();
        if (trimmed.isEmpty() || trimmed.startsWith("#")) {
            return null;
        }
        int separator = trimmed.indexOf('=');
        return separator > 0 ? trimmed.substring(0, separator).strip() : null;
    }
}
