package com.moe.myfamilybudget.domain.bankconnection.core;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.moe.myfamilybudget.domain.bankconnection.model.BankConnectionCredentials;
import com.moe.myfamilybudget.domain.bankconnection.model.ConnectedAccount;
import com.moe.myfamilybudget.domain.bankconnection.model.LastAspspSelection;
import com.moe.myfamilybudget.domain.bankconnection.port.OnboardingStore;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Persiste localement sur disque les identifiants obtenus pendant l'onboarding
 * Enable Banking (jeton Control Panel, application créée, clé privée, comptes).
 */
public class FileOnboardingStore implements OnboardingStore {

    private final ObjectMapper objectMapper;
    private final Path baseDir;

    public FileOnboardingStore(Path baseDir) {
        this.baseDir = baseDir;
        this.objectMapper = new ObjectMapper();
    }

    private Path cpAuthFile() {
        return baseDir.resolve("cp-auth.json");
    }

    private Path applicationFile() {
        return baseDir.resolve("application.json");
    }

    private Path privateKeyFile() {
        return baseDir.resolve("application-key.pem");
    }

    private Path accountsFile() {
        return baseDir.resolve("accounts.json");
    }

    private Path lastAspspFile() {
        return baseDir.resolve("last-aspsp.json");
    }

    @Override
    public void saveCpAuth(Map<String, Object> authData) throws IOException {
        Files.createDirectories(baseDir);
        Files.writeString(
                cpAuthFile(),
                objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(authData),
                StandardCharsets.UTF_8);
    }

    @Override
    public Optional<Map<String, Object>> loadCpAuth() {
        return readJsonMap(cpAuthFile());
    }

    @Override
    public void savePrivateKeyPem(String pem) throws IOException {
        Files.createDirectories(baseDir);
        Files.writeString(privateKeyFile(), pem, StandardCharsets.UTF_8);
    }

    @Override
    public Optional<String> loadPrivateKeyPem() {
        try {
            if (!Files.exists(privateKeyFile())) {
                return Optional.empty();
            }
            return Optional.of(Files.readString(privateKeyFile(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    @Override
    public void saveApplication(String appId, String name, String environment, List<String> redirectUrls)
            throws IOException {
        Files.createDirectories(baseDir);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("appId", appId);
        data.put("name", name);
        data.put("environment", environment);
        data.put("redirectUrls", redirectUrls);
        Files.writeString(
                applicationFile(),
                objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(data),
                StandardCharsets.UTF_8);
    }

    @Override
    public boolean hasApplication() {
        return Files.exists(applicationFile()) && Files.exists(privateKeyFile());
    }

    @Override
    public Optional<Map<String, Object>> loadApplication() {
        return readJsonMap(applicationFile());
    }

    @Override
    public Optional<BankConnectionCredentials> loadApplicationCredentials() {
        if (!hasApplication()) {
            return Optional.empty();
        }
        return loadApplication()
                .map(data -> (String) data.get("appId"))
                .filter(appId -> appId != null && !appId.isBlank())
                .map(appId -> new BankConnectionCredentials(appId, privateKeyFile()));
    }

    @Override
    public void saveAccounts(List<ConnectedAccount> accounts) throws IOException {
        Files.createDirectories(baseDir);
        List<Map<String, String>> raw = accounts.stream()
                .map(a -> Map.of("label", a.label(), "uid", a.uid()))
                .toList();
        Files.writeString(
                accountsFile(),
                objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(raw),
                StandardCharsets.UTF_8);
    }

    @Override
    public List<ConnectedAccount> loadAccounts() {
        try {
            if (!Files.exists(accountsFile())) {
                return List.of();
            }
            List<Map<String, String>> raw = objectMapper.readValue(
                    Files.readString(accountsFile(), StandardCharsets.UTF_8),
                    new TypeReference<>() {
                    });
            return raw.stream()
                    .filter(m -> m.get("uid") != null && !m.get("uid").isBlank())
                    .map(m -> new ConnectedAccount(
                            m.getOrDefault("label", "Compte"),
                            m.get("uid")))
                    .toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    @Override
    public void saveLastAspsp(LastAspspSelection selection) throws IOException {
        Files.createDirectories(baseDir);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("aspspName", selection.aspspName());
        data.put("aspspCountry", selection.aspspCountry());
        Files.writeString(
                lastAspspFile(),
                objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(data),
                StandardCharsets.UTF_8);
    }

    @Override
    public Optional<LastAspspSelection> loadLastAspsp() {
        return readJsonMap(lastAspspFile()).map(data -> {
            Object name = data.get("aspspName");
            if (name == null || String.valueOf(name).isBlank()) {
                return null;
            }
            Object country = data.get("aspspCountry");
            String effectiveCountry = (country == null || String.valueOf(country).isBlank())
                    ? "FR"
                    : String.valueOf(country);
            return new LastAspspSelection(String.valueOf(name), effectiveCountry);
        });
    }

    public Path baseDir() {
        return baseDir;
    }

    @Override
    public void clear() throws IOException {
        Files.deleteIfExists(cpAuthFile());
        Files.deleteIfExists(applicationFile());
        Files.deleteIfExists(privateKeyFile());
        Files.deleteIfExists(accountsFile());
        Files.deleteIfExists(lastAspspFile());
    }

    private Optional<Map<String, Object>> readJsonMap(Path file) {
        try {
            if (!Files.exists(file)) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(
                    Files.readString(file, StandardCharsets.UTF_8),
                    new TypeReference<>() {
                    }));
        } catch (IOException e) {
            return Optional.empty();
        }
    }
}
