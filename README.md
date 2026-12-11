# enable-banking-connect-poc

POC d'integration Enable Banking pour MyFamilyBudget (MFB).

Objectif final : valider le parcours complet (creation de connexion Enable
Banking -> recuperation des transactions d'un compte) via un depot
independant dote de sa propre IHM de test, avant cablage dans MFB.

## Etape 1 (celle-ci) : tester l'authentification

Avant de toucher au consentement bancaire (redirection, loopback, etc.),
cette premiere etape valide uniquement que l'application arrive a
s'authentifier aupres d'Enable Banking : generation d'un JWT signe avec la
cle privee de l'application, puis appel en lecture seule a
`GET https://api.enablebanking.com/application`. Aucune donnee bancaire
n'est touchee a ce stade.

## Prerequis

- Java 21
- Maven (ou le wrapper `mvnw` si vous en ajoutez un)
- Une application Enable Banking deja existante (celle que vous avez deja
  configuree pour votre propre usage) : son `application_id` et le fichier
  `.pem` de sa cle privee.

## Configuration

Deux variables d'environnement, a definir avant de lancer l'application :

```
ENABLEBANKING_APPLICATION_ID=<votre application_id>
ENABLEBANKING_PRIVATE_KEY_PATH=<chemin absolu vers votre cle privee .pem>
```

**Point d'attention probable** : si le fichier `.pem` commence par
`-----BEGIN RSA PRIVATE KEY-----`, c'est le format PKCS#1 et il n'est pas
gere directement par ce POC. Message d'erreur explicite si c'est le cas,
avec la commande de conversion a lancer (via OpenSSL) :

```
openssl pkcs8 -topk8 -nocrypt -in <votre_cle>.pem -out <votre_cle>.pkcs8.pem
```

Si le fichier commence par `-----BEGIN PRIVATE KEY-----`, c'est deja le bon
format (PKCS#8), rien a faire.

## Lancer le POC

```
mvn spring-boot:run
```

Puis ouvrir `http://localhost:8080` dans un navigateur et cliquer sur
"Tester la connexion".

## Resultat attendu

- **Succes** : la page affiche "OK (HTTP 200)" et un JSON contenant les
  informations de votre application Enable Banking (nom, environnement,
  etc.).
- **Echec** : la page affiche le statut HTTP et le corps de la reponse
  d'erreur renvoyee par Enable Banking (ou un message indiquant qu'une
  configuration manque). Dans les deux cas, ce message est ce qu'il faut
  remonter pour la correction suivante.

## Etape 2 : consentement bancaire complet

Une fois l'etape 1 validee, l'etape 2 ajoute le flux de consentement
bancaire : liste des banques, redirection vers la banque, retour via un
callback en loopback, puis recuperation des transactions.

**Prealable obligatoire** : dans le Control Panel Enable Banking, ajouter
`http://127.0.0.1:8080/callback` (ou l'URL correspondant a
`ENABLEBANKING_REDIRECT_URL` si vous la surchargez) a la liste blanche des
URL de redirection de votre application. Sans cette etape, Enable Banking
refusera la demande d'autorisation.

Le callback est expose par ce meme serveur Spring (port 8080) : pas de
second serveur HTTP a gerer, c'est le choix le plus simple puisque
l'application tourne deja en local a ce moment-la.

### Deroule dans l'IHM (`http://localhost:8080`)

1. Indiquer le pays (FR par defaut) et cliquer sur "Lister les banques"
   (`GET /api/enable-banking/banks`) pour retrouver le nom exact tel que
   connu par Enable Banking (utile notamment pour une banque ayant change
   de nom, ex. CCF anciennement HSBC France).
2. Choisir la banque dans la liste deroulante (ou saisir son nom
   manuellement) puis cliquer sur "Connecter ce compte"
   (`POST /api/enable-banking/consent/start`) : redirection vers la page
   d'authentification de la banque.
3. Apres authentification et consentement cote banque, retour automatique
   sur `GET /callback`, qui echange le code recu contre une session
   (`POST /sessions`) puis recupere les transactions du premier compte
   autorise (`GET /accounts/{uid}/transactions`). La page affichee est le
   resultat final : succes (transactions en JSON brut) ou erreur
   explicite.

### Point d'attention

Les echanges avec `/auth`, `/sessions` et `/accounts/{uid}/transactions`
suivent la documentation Enable Banking, mais n'ont pas pu etre executes
reellement avant livraison (pas d'acces reseau vers Enable Banking dans
l'environnement de preparation de ce patch). Les reponses de chaque appel
sont affichees brutes sur la page de callback pour faciliter l'ajustement
si un champ different de ce qui est documente officiellement.

## Et apres ?

Une fois l'etape 2 validee de bout en bout (transactions effectivement
recuperees), cette IHM de test sera retiree ; les fonctionnalites
deviendront des API exposees par cette brique, consommees par l'IHM
definitive de MFB.
