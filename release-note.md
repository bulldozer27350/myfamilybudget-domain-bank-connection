# Release Notes — Silo Connexion bancaire (domain-bank-connection)

Toutes les versions publiées de ce dépôt respectent la spécification [SemVer 2.0.0](https://semver.org/lang/fr/).

---

## [0.1.0-SNAPSHOT] - En cours

### Type de release
Version initiale

### Résumé
Extraction du POC Enable Banking en silo Maven autonome (`bank-connection-api` et `bank-connection-core`), sans dépendance Spring ni IHM de test : onboarding par lien email (Control Panel Enable Banking), génération locale de paire de clés RSA, liste des banques (ASPSP) et flux de consentement DSP2.

### Changements par composant
- **`bank-connection-api`** : contrats `BankOnboardingService`, `BankConsentService`, port `OnboardingStore` et modèles associés (`module-info.java` JPMS).
- **`bank-connection-core`** : implémentations Java pures (`DefaultBankOnboardingService`, `DefaultBankConsentService`, `ControlPanelClient`, `EnableBankingApiClient`, `FileOnboardingStore`, `KeyPairService`).

### Rétro-compatibilité & Compatibilité binaire
Première version du silo.
