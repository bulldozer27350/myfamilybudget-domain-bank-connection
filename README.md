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

## Et apres ?

Une fois cette premiere brique validee (authentification OK), l'etape
suivante ajoutera le flux de consentement bancaire complet (liste des
banques, redirection, callback en loopback, recuperation des comptes puis
des transactions). Cette IHM de test sera retiree une fois l'ensemble
valide de bout en bout ; MFB consommera alors ce depot via les API qu'il
exposera.
