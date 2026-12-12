package com.myfamilybudget.enablebankingpoc;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

import java.nio.file.Path;

@SpringBootApplication
@ConfigurationPropertiesScan
public class EnableBankingPocApplication {

    public static void main(String[] args) {
        // Doit s'executer avant SpringApplication.run : le connecteur HTTPS
        // de Tomcat est configure au demarrage du contexte, a partir de ces
        // proprietes. Voir LocalTlsBootstrap pour le detail et le README
        // pour l'avertissement de securite attendu dans le navigateur.
        Path keystorePath = LocalTlsBootstrap.ensureKeystore();
        System.setProperty("server.ssl.enabled", "true");
        System.setProperty("server.ssl.key-store", "file:" + keystorePath);
        System.setProperty("server.ssl.key-store-password", LocalTlsBootstrap.KEYSTORE_PASSWORD);
        System.setProperty("server.ssl.key-store-type", "PKCS12");
        System.setProperty("server.ssl.key-alias", LocalTlsBootstrap.KEY_ALIAS);

        SpringApplication.run(EnableBankingPocApplication.class, args);
    }
}
