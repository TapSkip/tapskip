# Tester sur un téléphone — TapSkip

[English version](DEVICE-TESTING.md)

Comment installer la version debug de TapSkip sur un téléphone Android, capturer des écrans de
YouTube pour les fixtures de régression, et essayer un fichier de repères avant sa fusion. La
compilation se fait dans Docker (voir [CONTRIBUTING-fr_FR.md](../CONTRIBUTING-fr_FR.md)) ; le
téléphone se pilote avec `adb`.

## 1. Ce qu'il faut

- Un téléphone sous Android 13 (API 33) ou plus récent, avec l'application YouTube officielle.
- Un câble USB, ou le téléphone et l'ordinateur sur le même réseau Wi-Fi.
- L'APK debug, construit avec :

  ```sh
  docker compose run --rm build ./gradlew assembleDebug
  ```

  Il est écrit dans `app/build/outputs/apk/debug/app-debug.apk`.

## 2. Installer adb

`adb` (Android Debug Bridge) fait partie des Platform-Tools de Google. Installez-le sur
l'ordinateur lui-même, pas dans Docker : la règle « Gradle ne tourne que dans Docker » concerne la
compilation, et Docker Desktop ne sait pas transmettre un appareil USB à un conteneur sous Windows
ou macOS.

| Système | Commande |
| --- | --- |
| Windows | `winget install Google.PlatformTools` |
| macOS | `brew install --cask android-platform-tools` |
| Debian, Ubuntu | `sudo apt install adb` |
| Fedora | `sudo dnf install android-tools` |

Sans gestionnaire de paquets, téléchargez « SDK Platform-Tools » sur
<https://developer.android.com/tools/releases/platform-tools>, dézippez-le et ajoutez le dossier
`platform-tools` au `PATH`. Ouvrez un nouveau terminal, puis vérifiez :

```sh
adb version
```

## 3. Préparer le téléphone

1. Paramètres → À propos du téléphone → touchez 7 fois **Numéro de build** pour activer les
   options pour les développeurs.
2. Paramètres → Système → Options pour les développeurs → activez **Débogage USB**. Les noms des
   menus varient un peu selon les fabricants.
3. Branchez le téléphone et acceptez la fenêtre **Autoriser le débogage USB ?**.
4. Vérifiez que le téléphone apparaît comme `device` (et non `unauthorized`) :

   ```sh
   adb devices
   ```

Sans câble, utilisez **Débogage sans fil** dans les options pour les développeurs : **Associer
l'appareil avec un code d'association** affiche une adresse et un code pour
`adb pair <adresse>`, puis `adb connect <adresse>` avec l'adresse affichée sur l'écran Débogage
sans fil.

## 4. Installer la version debug

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

La clé de signature debug est créée une fois et gardée dans le volume Docker
`android-user-home` : chaque APK debug construit s'installe donc par-dessus le précédent. Si
l'installation échoue avec `INSTALL_FAILED_UPDATE_INCOMPATIBLE`, l'APK a été signé avec une autre
clé que celui installé : construit sur un autre ordinateur, ou après la suppression du volume.
Désinstallez d'abord, ce qui efface aussi les données de l'appli et désactive son service
d'accessibilité :

```sh
adb uninstall io.github.tapskip
```

Un APK installé avec `adb` n'est pas soumis aux paramètres restreints d'Android. Un APK ouvert
depuis un gestionnaire de fichiers l'est : avant de pouvoir activer son service d'accessibilité,
ouvrez Infos sur l'appli → TapSkip → menu ⋮ → **Autoriser les paramètres restreints**.

## 5. Activer le service

1. Paramètres → Accessibilité → TapSkip → activez-le et acceptez l'avertissement.
2. Pour la capture de debug, autorisez les notifications : Infos sur l'appli → TapSkip →
   Notifications. Sans elles, la notification de capture ne s'affiche pas.

La version debug affiche une notification permanente « TapSkip débogage » tant que le service
tourne.
Si vous la balayez, ou si vous autorisez les notifications plus tard, elle revient dès que YouTube
est à l'écran.

## 6. Capturer des écrans de YouTube

1. Lancez une vidéo sur YouTube jusqu'à ce qu'une publicité commence.
2. Déroulez le volet des notifications et touchez **Capturer dans 3 s** sur la notification
   « TapSkip débogage », puis refermez le volet : l'écran est capturé 3 secondes plus tard.
3. Un message donne le nom du fichier, par exemple `capture-20261218-203000.json`.

Cas utiles : une publicité avant l'apparition du bouton « Ignorer », une publicité avec le bouton
affiché, une publicité sans bouton, et une vidéo sans publicité pour comparer.

Une capture contient l'arbre de la fenêtre YouTube : identifiants de vue, noms de classe, limites
et états. Les textes qui ne correspondent à aucun repère connu sont remplacés par `…` sur le
téléphone avant tout enregistrement ; seuls les temps `m:ss` sont gardés. Relisez tout de même une
capture avant de la partager.

## 7. Récupérer les captures

Les captures sont dans le stockage privé de l'appli, lisible seulement par `run-as`, qui
fonctionne avec la version debug.

```sh
# Lister les captures
adb shell run-as io.github.tapskip ls files/fixtures

# En copier une sur l'ordinateur
adb exec-out run-as io.github.tapskip cat files/fixtures/<nom>.json > <nom>.json
```

Sous Windows, PowerShell réencode ce qui passe par `>` et peut abîmer des caractères comme `…`.
Lancez la copie dans `cmd`, ou passez par le dossier temporaire du téléphone et `adb pull`, qui
copie les octets tels quels :

```sh
adb shell "run-as io.github.tapskip cat files/fixtures/<nom>.json > /data/local/tmp/capture.json"
adb pull /data/local/tmp/capture.json <nom>.json
adb shell rm /data/local/tmp/capture.json
```

Pour faire d'une capture une fixture de régression, voir [TECHNICAL-fr_FR.md](TECHNICAL-fr_FR.md)
§7.

## 8. Essayer un fichier de repères

Le service utilise le fichier de repères intégré à l'APK, ou une copie téléchargée gardée dans
`files/markers.json` quand elle est plus récente ([TECHNICAL-fr_FR.md](TECHNICAL-fr_FR.md) §2.4).
Sans aucun des deux, il ne fait rien. Pour essayer un fichier avant sa fusion, mettez-le à la place
de la copie téléchargée :

```sh
adb push markers.json /data/local/tmp/markers.json
adb shell run-as io.github.tapskip cp /data/local/tmp/markers.json files/markers.json
```

Le fichier doit être valide ([TECHNICAL-fr_FR.md](TECHNICAL-fr_FR.md) §2.3) et sa
`markersVersion` supérieure à celle du fichier intégré, s'il y en a un. Le fichier est lu au
démarrage du service : désactivez puis réactivez le service dans les paramètres d'accessibilité.

Pour le retirer :

```sh
adb shell run-as io.github.tapskip rm files/markers.json
```

## 9. Une fois terminé

- Désactivez le débogage USB, ou les options pour les développeurs, si vous n'en avez plus besoin.
- Si le son reste coupé après un test, remontez le volume des médias : TapSkip le rétablit aussi
  au prochain démarrage du service.
