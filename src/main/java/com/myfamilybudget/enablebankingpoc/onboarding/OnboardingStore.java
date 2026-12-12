package com.myfamilybudget.enablebankingpoc.onboarding;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Persiste localement, hors du depot (dans le profil de l'utilisateur), les
 * identifiants obtenus pendant l'onboarding automatique : jeton de
 * connexion au Control Panel, puis application creee (identifiant + cle
 * privee generee). Rien de tout cela ne transite jamais par Git.
 */
@Service
public class OnboardingStore {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Path homeDir = Path.of(System.getProperty("user.home"), ".enablebanking-poc");

    private Path cpAuthFile() {
        return homeDir.resolve("cp-auth.json");
    }

    private Path applicationFile() {
        return homeDir.resolve("application.json");
    }

    private Path privateKeyFile() {
        return homeDir.resolve("application-key.pem");
    }

    private Path accountsFile() {
        return homeDir.resolve("accounts.json");
    }

    public void saveCpAuth(Map<String, Object> authData) throws IOException {
        Files.createDirectories(homeDir);
        Files.writeString(cpAuthFile(), objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(authData));
    }

    public Optional<Map<String, Object>> loadCpAuth() {
        return readJsonMap(cpAuthFile());
    }

    public void savePrivateKeyPem(String pem) throws IOException {
        Files.createDirectories(homeDir);
        Files.writeString(privateKeyFile(), pem);
    }

    public void saveApplication(String appId, String name, String environment, List<String> redirectUrls)
            throws IOException {
        Files.createDirectories(homeDir);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("appId", appId);
        data.put("name", name);
        data.put("environment", environment);
        data.put("redirectUrls", redirectUrls);
        Files.writeString(applicationFile(), objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(data));
    }

    public boolean hasApplication() {
        return Files.exists(applicationFile()) && Files.exists(privateKeyFile());
    }

    public Optional<Map<String, Object>> loadApplication() {
        return readJsonMap(applicationFile());
    }

    /**
     * Identifiants prets a l'emploi pour JwtService, si une application a
     * ete creee par l'onboarding (sinon vide : JwtService retombe alors sur
     * les variables d'environnement classiques).
     */
    public Optional<Credentials> loadApplicationCredentials() {
        if (!hasApplication()) {
            return Optional.empty();
        }
        return loadApplication()
                .map(data -> (String) data.get("appId"))
                .filter(appId -> appId != null && !appId.isBlank())
                .map(appId -> new Credentials(appId, privateKeyFile()));
    }

    /**
     * Enregistre les comptes exposes par la derniere session reussie
     * (libelle + uid), pour que l'application_id, la cle privee ET les
     * comptes soient tous captures automatiquement pendant la connexion -
     * sans aucune saisie manuelle de la part de l'utilisateur, y compris
     * pour un usage ulterieur de ce depot lui-meme (pas seulement pour le
     * bloc .env affiche a copier vers MyFamilyBudget).
     */
    public void saveAccounts(List<Map<String, String>> accounts) throws IOException {
        Files.createDirectories(homeDir);
        Files.writeString(accountsFile(), objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(accounts));
    }

    public List<Map<String, String>> loadAccounts() {
        try {
            if (!Files.exists(accountsFile())) {
                return List.of();
            }
            return objectMapper.readValue(Files.readString(accountsFile()),
                    new TypeReference<List<Map<String, String>>>() {
                    });
        } catch (IOException e) {
            return List.of();
        }
    }

    public Path homeDir() {
        return homeDir;
    }

    private Optional<Map<String, Object>> readJsonMap(Path file) {
        try {
            if (!Files.exists(file)) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(Files.readString(file), new TypeReference<Map<String, Object>>() {
            }));
        } catch (IOException e) {
            return Optional.empty();
        }
    }
}
