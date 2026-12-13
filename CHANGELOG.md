# Changelog — Connexion bancaire

Toutes les évolutions notables de ce dépôt sont documentées dans ce fichier,
régénéré automatiquement par [git-cliff](https://git-cliff.org/) à partir des
messages de commit ([Conventional Commits](https://www.conventionalcommits.org/fr/)).
Pour le résumé rédigé à la main par version (type de release, rétro-compatibilité),
voir `release-note.md`.

## [0.1.0] - 2026-12-13

### Ajouté

- Ajouter le flux de consentement bancaire via callback loopback (7b8522f)

- Automatiser la creation du compte et de l'application Enable Banking depuis l'IHM (52ad33b)

- Servir l'application en https via un certificat auto-signe local (7c7028e)

- Ajouter un diagnostic de recuperation des transactions par UID (0d26f5b)

- Generer les lignes .env MyFamilyBudget sur la page de succes (2b73dd0)

- Persister automatiquement les comptes connectes (4e804f9)

- Ecrire directement .env/secrets de MyFamilyBudget + corriger 2 bugs (e3267b4)

- Migrate POC to Maven multi-module domain silo (EB-01 to EB-03) (d435044)

- Add onboarding reset support (4609050)


### Autres

- POC : test de connexion (6af347a)

- Release 0.1.0 (bcc1b85)


### Corrigé

- Utiliser localhost au lieu de 127.0.0.1 pour le callback de connexion au Control Panel (f1a42d2)

- Revérifier le statut dès que l'onglet redevient actif (7c0bf33)

- Utiliser localhost au lieu de 127.0.0.1 pour le callback de consentement bancaire (a05f8d5)

- Utiliser le schema https pour l'URL de redirection enregistree aupres d'Enable Banking (bbfede4)

- Fournir des URLs de confidentialite/CGU par defaut (4715870)

- Synchronize registerApplication to prevent duplicate apps (0ff502b)


### Divers

- Met a jour version-suggestion.json (REL-050) [skip ci] (d58ad7e)

- Met a jour version-suggestion.json (REL-050) [skip ci] (b1ac5a5)

- Met a jour version-suggestion.json (REL-050) [skip ci] (624f456)


### Documentation

- Completer release-note.md avec le reset onboarding et le correctif anti-doublon (b202e5a)


### Intégration continue

- Add CI, version suggestion, changelog and release workflow (816d0b9)


<!-- genere automatiquement par git-cliff, ne pas editer a la main -->
