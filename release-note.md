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
  - Ajout de `BankOnboardingService.reset()` et `OnboardingStore.clear()` pour permettre de réinitialiser l'onboarding local (identifiants Control Panel, application, clé privée, comptes connectés).
- **`bank-connection-core`** : implémentations Java pures (`DefaultBankOnboardingService`, `DefaultBankConsentService`, `ControlPanelClient`, `EnableBankingApiClient`, `FileOnboardingStore`, `KeyPairService`).
  - `DefaultBankOnboardingService.reset()` efface les identifiants locaux via `FileOnboardingStore.clear()`.
  - `DefaultBankOnboardingService.registerApplication(...)` est désormais synchronisé et idempotent : si une application est déjà enregistrée localement, son identifiant est retourné tel quel au lieu de recréer une application en double auprès d'Enable Banking.

### Rétro-compatibilité & Compatibilité binaire
Première version du silo. Les deux ajouts ci-dessus sont additifs (nouvelles méthodes d'interface, aucune signature existante modifiée) : le type de release reste **mineur**, conforme à la suggestion automatique (`version-suggestion.json`, source japicmp, aucun écart avec l'estimation par commits).
