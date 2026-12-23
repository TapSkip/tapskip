# Publier une version — TapSkip

[English version](RELEASING.md)

Comment le mainteneur crée la clé de signature, une seule fois, puis publie une version. Le workflow
[release.yml](../.github/workflows/release.yml) compile et signe l'APK quand un tag `vX.Y.Z` est
poussé, et prépare la release GitHub en brouillon. Rien n'est public tant que vous ne la publiez
pas.

## 1. Créer la clé de signature (une seule fois)

Android n'installe une mise à jour que si elle est signée avec la même clé que la version installée.
**Si la clé est perdue, plus personne ne peut mettre TapSkip à jour** : chacun doit le désinstaller
puis le réinstaller. Si elle est volée, quelqu'un d'autre peut signer de fausses mises à jour.

1. Créez la clé dans un dossier hors du dépôt. La commande demande un mot de passe : choisissez-en
   un long, avec un gestionnaire de mots de passe.

   ```sh
   docker compose build
   docker run --rm -it -v "${HOME}/tapskip-key:/key" tapskip-build keytool -genkeypair -keystore /key/tapskip-release.p12 -storetype PKCS12 -alias tapskip -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=TapSkip"
   ```

2. Affichez l'empreinte SHA-256 de son certificat, et notez-la. Elle est publique, et permet de
   vérifier plus tard qu'une version est signée avec cette clé.

   ```sh
   docker run --rm -it -v "${HOME}/tapskip-key:/key" tapskip-build keytool -list -v -keystore /key/tapskip-release.p12
   ```

3. Sauvegardez `tapskip-release.p12` et son mot de passe à deux endroits sûrs, dont un au moins
   hors de cet ordinateur. GitHub ne rend jamais un secret : ce n'est pas une sauvegarde.

## 2. Configurer GitHub (une seule fois)

1. Dans les réglages du dépôt, **Environments**, créez un environnement nommé `release` :
   - **Required reviewers :** vous-même. Laissez « Prevent self-review » désactivé, sinon vous ne
     pouvez pas approuver vos propres releases.
   - **Deployment branches and tags :** « Selected branches and tags », avec une règle de tag :
     `v*`.
2. Ajoutez les quatre secrets **à cet environnement**, pas au dépôt. Les trois dernières commandes
   demandent la valeur. L'alias est `tapskip` ; les deux mots de passe sont celui de l'étape 1.1,
   car un fichier PKCS12 n'a qu'un mot de passe.

   Dans PowerShell :

   ```powershell
   [Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME/tapskip-key/tapskip-release.p12")) | gh secret set SIGNING_KEYSTORE_BASE64 --env release
   ```

   Sous macOS ou Linux :

   ```sh
   base64 < ~/tapskip-key/tapskip-release.p12 | gh secret set SIGNING_KEYSTORE_BASE64 --env release
   ```

   Puis, sur tous les systèmes :

   ```sh
   gh secret set SIGNING_KEY_ALIAS --env release
   gh secret set SIGNING_KEYSTORE_PASSWORD --env release
   gh secret set SIGNING_KEY_PASSWORD --env release
   ```

3. Recommandé : dans **Rules**, **Rulesets**, ajoutez une règle de tags sur `v*` qui interdit de
   modifier et de supprimer les tags, pour qu'une version publiée ne puisse pas être remplacée.

## 3. Préparer une version

1. Dans une pull request vers `dev`, changez `versionMajor`, `versionMinor` et `versionPatch` dans
   [app/build.gradle.kts](../app/build.gradle.kts). Chaque version doit être supérieure à la
   précédente.
2. Déroulez la [liste de contrôle](#6-liste-de-contrôle-avant-une-version) sur un téléphone, avec la
   version debug (voir [DEVICE-TESTING-fr_FR.md](DEVICE-TESTING-fr_FR.md)).
3. Fusionnez `dev` dans `main` avec un commit de fusion, et attendez ses vérifications.

## 4. La publier

1. Créez le tag sur `main` et poussez-le :

   ```sh
   git switch main
   git pull
   git tag vX.Y.Z
   git push origin vX.Y.Z
   ```

2. Dans l'onglet **Actions**, ouvrez l'exécution « Release » et approuvez-la. Elle vérifie que le
   tag est sur `main` et correspond à la version de l'APK, lance la vérification complète, puis
   compile et signe.
3. Dans le journal de l'étape « Sign the APK », comparez « certificate SHA-256 digest » à
   l'empreinte de l'étape 1.2 (mêmes chiffres, sans les deux-points).
4. Ouvrez le brouillon dans **Releases**. Réécrivez les notes, générées à partir des pull requests,
   pour les utilisateurs.
5. Téléchargez l'APK du brouillon et installez-le sur un téléphone. Une version debug a une autre
   clé : désinstallez-la d'abord. Vérifiez qu'une publicité est passée, et que la version s'installe
   par-dessus la précédente.
6. Publiez la release, comme la plus récente. Les téléphones l'annoncent dans la journée.

## 5. En cas d'échec

- **Avant la publication :** supprimez le brouillon. Si le code doit changer, corrigez-le par une
  pull request et sortez une version supérieure plutôt que de déplacer le tag.
- **« is not on main », « has version » :** le tag est sur le mauvais commit, ou la version n'a pas
  été changée dans `app/build.gradle.kts`.
- **« is not set », « keystore password was incorrect » :** un secret manque dans l'environnement
  `release`, ou est faux.
- **Après la publication :** publiez une version supérieure avec la correction. Supprimer une
  release ne la retire pas des téléphones, et Android refuse de revenir à une version inférieure.

## 6. Liste de contrôle avant une version

Sur un vrai téléphone, avec la dernière version de YouTube. Indiquez le téléphone, la version
d'Android et celle de YouTube dans les notes de version. Si un point échoue, ne publiez pas.

**Publicités**

- [ ] Une publicité avec un bouton « Ignorer » est passée, en portrait et en plein écran. Sur
      20 publicités, au moins 19 le sont.
- [ ] Le son est coupé pendant la publicité et revient avec la vidéo, même après deux publicités
      de suite.
- [ ] Une publicité sans bouton « Ignorer » passe en silence, et le son revient.
- [ ] Un son que vous aviez coupé vous-même avant la publicité reste coupé après.
- [ ] Quitter YouTube pendant une publicité rétablit le son.
- [ ] Rien n'est touché ni coupé pendant une vidéo sans publicité.

**Appli**

- [ ] Après `adb shell pm clear io.github.tapskip`, l'accueil mène à un service qui fonctionne.
- [ ] La pause depuis l'appli ou la tuile arrête les appuis, et la reprise les relance.
- [ ] La tuile ouvre l'appli quand le service est désactivé.
- [ ] Chaque réglage garde sa valeur après un redémarrage du téléphone, et le service refonctionne.
- [ ] Les écrans sont lisibles en français et en anglais, en thème clair et sombre, avec la plus
      grande taille de police, et utilisables avec TalkBack.
- [ ] Avec « Connexions réseau » activé, « À propos » affiche les derniers repères dans la journée.
