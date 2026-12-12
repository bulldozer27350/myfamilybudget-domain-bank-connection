# enable-banking-connect-poc

POC d'integration Enable Banking pour MyFamilyBudget (MFB).

Objectif final : valider le parcours complet (creation de connexion Enable
Banking -> recuperation des transactions d'un compte) via un depot
independant dote de sa propre IHM de test, avant cablage dans MFB.

## Etape 0 : onboarding automatique (aucune connaissance technique requise)

Un utilisateur MFB n'a, au depart, ni compte Enable Banking, ni
application, ni cle privee. Cette etape automatise tout cela **depuis
cette IHM**, sans jamais naviguer soi-meme dans le Control Panel Enable
Banking : seule interaction incontournable, cliquer le lien recu par
email (necessaire pour prouver que cet email appartient bien a
l'utilisateur).

Deroule :
1. Saisir son email et cliquer "M'envoyer le lien de connexion"
   (`POST /api/onboarding/start-signin`). Enable Banking envoie un email
   contenant un lien de connexion.
2. Ouvrir cet email et cliquer sur le lien : le navigateur est redirige
   vers `GET /onboarding/cp-callback`, qui termine la connexion au Control
   Panel Enable Banking. La page de test se met a jour automatiquement
   (sondage toutes les 3 secondes) des que la connexion est detectee.
3. Cliquer "Creer mon application Enable Banking"
   (`POST /api/onboarding/register-application`) : une paire de cles RSA
   est generee localement (la cle privee ne quitte jamais la machine),
   l'application est creee cote Enable Banking avec la cle publique et
   l'URL de callback bancaire (`enablebanking.redirect-url`) deja
   autorisee en liste blanche, et les identifiants sont enregistres dans
   `%USERPROFILE%\.enablebanking-poc\` (hors du depot Git) :
   - `cp-auth.json` : jeton de connexion au Control Panel
   - `application.json` : identifiant de l'application creee
   - `application-key.pem` : cle privee generee (format PKCS#8, directement
     utilisable, aucune conversion necessaire)

Une fois l'application creee, les etapes 1 et 2 ci-dessous l'utilisent
automatiquement, sans aucune variable d'environnement a definir.

**Point d'attention constate en pratique** : le callback de connexion
(`enablebanking.control-panel-callback-url`) utilise `localhost` et non
`127.0.0.1`. Le login est gere par Firebase Authentication cote Enable
Banking, qui rejette toute URL de redirection dont le domaine n'est pas
dans sa liste blanche ("UNAUTHORIZED_DOMAIN") — liste que nous ne
controlons pas, puisque c'est le projet Firebase d'Enable Banking, pas le
notre. Seul `localhost` y est present par defaut (comportement standard
de tout projet Firebase) ; `127.0.0.1`, bien qu'equivalent reseau, est une
chaine differente et n'y figure jamais automatiquement.

`enablebanking.redirect-url` (callback du consentement bancaire) utilise
`localhost` et le schema `https` : `POST /api/applications` rejette le
schema `http` tel quel, quel que soit l'hote (`127.0.0.1` comme
`localhost` donnent exactement la meme erreur "unsupported scheme"),
constate en conditions reelles. Ce n'est donc pas une question d'IP
litterale vs nom d'hote, mais bien du schema lui-meme, qui doit etre
`https` - y compris pour une adresse purement locale.

Pour satisfaire cette exigence sans jamais exposer de serveur public,
l'application genere elle-meme, au premier demarrage, un certificat
auto-signe pour `localhost` (via `keytool`, fourni avec le JDK - voir
`LocalTlsBootstrap`), et sert desormais tout son contenu en HTTPS sur le
meme port. Ce certificat n'etant pas signe par une autorite reconnue, le
navigateur affichera un avertissement de securite a la premiere visite
("Votre connexion n'est pas privee" ou equivalent) : c'est attendu, il
faut accepter de poursuivre ("Parametres avances" -> "Continuer vers
localhost" dans Chrome, ou l'equivalent de votre navigateur). Cet
avertissement ne concerne que la machine locale de l'utilisateur et ne
revele rien a un tiers.

**Activation obligatoire, en dehors de cette IHM** : une application de
production nouvellement creee demarre inactive, et Enable Banking bloque
alors toute l'API bancaire (y compris la simple liste des banques, pas
seulement les donnees de compte - constate en conditions reelles).
Il faut, une seule fois, lier un premier compte bancaire reel via le
Control Panel Enable Banking lui-meme (bouton "Link accounts" sur la
tuile de l'application, `https://enablebanking.com/cp/applications`) :
ce n'est pas automatisable via l'API. Une fois ce premier compte lie,
l'application passe active et le reste (liste des banques, connexion
d'autres comptes) fonctionne depuis cette IHM.

**Protocole reconstruit d'apres le CLI officiel Apache-2.0**
`enablebanking/enablebanking-cli` (modules `auth.py`/`cp_client.py`) : la
connexion est un lien de connexion par email (mecanisme Firebase Auth
"email link sign-in"), jamais un mot de passe. Ce protocole n'a pas pu
etre execute reellement avant livraison (pas d'acces reseau vers Enable
Banking dans l'environnement de preparation de ce patch) ; a confirmer en
conditions reelles.

## Etape 1 : tester l'authentification

Une fois l'etape 0 terminee (ou si vous preferez utiliser une application
Enable Banking existante, voir "Configuration manuelle" ci-dessous), cette
etape valide que l'application arrive a s'authentifier aupres d'Enable
Banking : generation d'un JWT signe avec la cle privee de l'application,
puis appel en lecture seule a `GET https://api.enablebanking.com/application`.
Aucune donnee bancaire n'est touchee a ce stade.

## Prerequis

- Java 21
- Maven (ou le wrapper `mvnw` si vous en ajoutez un)
- Un email valide, pour l'onboarding automatique (etape 0) — c'est tout.

## Configuration manuelle (optionnelle, usage avance)

Si vous preferez reutiliser une application Enable Banking existante
plutot que de passer par l'onboarding automatique (etape 0), deux
variables d'environnement, definies avant de lancer l'application,
prennent le pas sur les identifiants generes automatiquement :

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

Puis ouvrir `https://localhost:8080` dans un navigateur (accepter
l'avertissement de securite du certificat auto-signe, voir plus haut) et
cliquer sur "Tester la connexion".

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

**Prealable** : si vous etes passe par l'onboarding automatique (etape 0),
`https://localhost:8080/callback` a deja ete enregistre en liste blanche
a la creation de l'application - rien a faire. En configuration manuelle,
ajoutez cette URL (ou celle correspondant a `ENABLEBANKING_REDIRECT_URL`
si vous la surchargez) a la liste blanche des URL de redirection de votre
application dans le Control Panel. Sans cette etape, Enable Banking
refusera la demande d'autorisation.

**Rappel** : l'application doit aussi etre active (voir "Activation
obligatoire" plus haut) - sinon, erreur 403 "Application is not active"
des le premier appel, liste des banques comprise.

Le callback est expose par ce meme serveur Spring, desormais en HTTPS sur
le meme port (8080) : pas de second serveur a gerer.

### Deroule dans l'IHM (`https://localhost:8080`)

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

## Ecriture directe dans l'installation MyFamilyBudget (recommande)

Par defaut (si `enablebanking.mfb-install-dir` n'est pas renseigne), la
page de succes de l'etape 2 affiche un bloc `MYFAMILYBUDGET_ENABLE_BANKING_*`
a copier a la main dans le `.env` de MyFamilyBudget. **Deconseille pour un
utilisateur non technique** : risque d'erreur de manipulation sur un
fichier de configuration.

Pour que ce POC ecrive lui-meme ces valeurs, definissez :

```
ENABLEBANKING_MFB_INSTALL_DIR=<chemin du repertoire d'installation de MyFamilyBudget>
```

C'est le repertoire qui contient `MyFamilyBudget.jar`/`MyFamilyBudget.bat`
(exemple Windows : `D:\Depots\MyFamilyBudgetApplication`). A chaque
consentement reussi, ce POC y ecrit alors directement :

- `secrets/enable-banking/private_key.pem` (cle privee de l'application,
  meme emplacement que celui deja documente pour Docker) ;
- `.env` : les trois variables `MYFAMILYBUDGET_ENABLE_BANKING_APPLICATION_ID`
  / `_PRIVATE_KEY_PATH` / `_ACCOUNTS` sont inserees ou mises a jour **sans
  toucher au reste du fichier** (autres variables, commentaires) ; le
  fichier est cree s'il n'existe pas encore.

**Cote MyFamilyBudget** : la distribution portable (hors Docker) ne savait
jusqu'ici lire sa configuration que via de vraies variables d'environnement
systeme ou le `.env` de Docker Compose (jamais lu hors conteneur). Un
chargeur (`DotEnvLoader`, charge par `ServerApplication.main` avant Spring)
a ete ajoute cote MyFamilyBudget pour lire `./.env` (meme repertoire que
`./data`, donc le meme que `ENABLEBANKING_MFB_INSTALL_DIR` ci-dessus) sur
les installations portables. Une variable d'environnement systeme deja
definie reste toujours prioritaire sur la meme cle lue dans ce fichier,
exactement comme avec Docker Compose - **un redemarrage de MyFamilyBudget
est necessaire** pour qu'un `.env` modifie soit pris en compte (il n'est lu
qu'au demarrage).

## Et apres ?

Avec l'etape 0, le parcours complet (compte Enable Banking -> application
-> consentement bancaire -> transactions) est desormais jouable de bout en
bout sans que l'utilisateur ne quitte cette IHM ni ne comprenne le
fonctionnement interne d'Enable Banking, conformement a l'objectif pose
dans le document de conception. Reste a valider ce parcours en conditions
reelles (email reel, activation de l'application via la liaison d'un
compte bancaire personnel) avant d'ajuster les points signales comme non
executables dans cet environnement.

Une fois l'ensemble valide de bout en bout (transactions effectivement
recuperees pour un utilisateur n'ayant rien configure au prealable), cette
IHM de test sera retiree ; les fonctionnalites deviendront des API
exposees par cette brique, consommees par l'IHM definitive de MFB.
