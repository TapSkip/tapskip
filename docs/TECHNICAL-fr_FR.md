# Conception technique — TapSkip

> Statut : brouillon v0.1 — 14 décembre 2026
> Complète le [PRD](PRD-fr_FR.md) : le PRD dit quoi et pourquoi, ce document dit comment. Les
> références F1 à F9 renvoient aux exigences du PRD. Version anglaise : [TECHNICAL.md](TECHNICAL.md).

## 1. Architecture

### 1.1 Modules Gradle

| Module | Type | Contenu |
| --- | --- | --- |
| `core` | Kotlin JVM pur, aucune dépendance Android | Modèle et validation des repères, correspondance, machine à états, tirage du délai et du point d'appui, comparaison de versions |
| `app` | Application Android | Service d'accessibilité, coupure du son, tuile, WorkManager, DataStore, interface Compose Material 3 (couleurs dynamiques, thème clair ou sombre selon le système) |
| `tools` | Kotlin JVM | Tâches de build : validation de `markers/markers.json`, contrôle des permissions du manifeste fusionné |

`app` et `tools` dépendent de `core`. `core` ne dépend de rien d'autre que de la bibliothèque
standard Kotlin et de la bibliothèque JSON (§9).

### 1.2 Identifiants

- `applicationId` et package Kotlin : `io.github.tapskip`.
- Dépôt : [TapSkip/tapskip](https://github.com/TapSkip/tapskip).
- `versionName` en semver (`1.2.3`) ; `versionCode = majeur × 10000 + mineur × 100 + correctif`.

### 1.3 Principe : le cœur décide, Android exécute

`core` ne voit jamais d'objet Android. Le service traduit l'écran en un instantané de données
(`ScreenSnapshot`), le passe à la machine à états, et exécute la décision qu'elle renvoie : une
liste d'actions, et l'heure du prochain scan. L'horloge et le générateur aléatoire sont injectés :
en test, tout est déterministe.

```text
AccessibilityEvent ou réveil ─► app : scan de l'arborescence ─► ScreenSnapshot
                                                                    │
                                                                    ▼
                                    core : AdStateMachine.onSnapshot(snapshot, now)
                                                                    │
                                                                    ▼
             Decision : actions (Tap, Mute, Unmute, RecordSkip, RecordMuted) + wakeUpAtMs
                                                                    │
                                                                    ▼
                      app : dispatchGesture, AudioManager, DataStore, un minuteur Handler
```

L'appli garde un seul minuteur, réglé sur `wakeUpAtMs` à chaque décision (`null` l'annule). Quand
il se déclenche, l'appli scanne l'écran et passe l'instantané à la machine, même sans événement.
Toutes les règles de temps du §4 vivent donc dans `core`. La pause et les changements de réglages
sont aussi des entrées (`onPausedChanged`, `onSettingsChanged`) et renvoient une décision.

## 2. Repères (`markers.json`)

### 2.1 Emplacements

- Source unique dans le dépôt : `markers/markers.json`.
- Une tâche Gradle (`copyMarkers`) le copie à chaque build dans un dossier généré sous
  `app/build/`, ajouté aux assets de chaque variante : le fichier intégré à l'APK est toujours
  celui du dépôt, et aucun fichier généré ne se trouve dans les sources.
- URL distante, fixe dans le code :
  `https://raw.githubusercontent.com/TapSkip/tapskip/main/markers/markers.json`.
  Tout fichier fusionné sur `main` est donc publié : la CI le valide avant (§8.2).

### 2.2 Schéma (version 1)

```json
{
  "schemaVersion": 1,
  "markersVersion": 12,
  "minAppVersionCode": 10000,
  "minYouTubeVersionCode": 0,
  "elements": {
    "skipButton": [
      { "viewId": "skip_ad_button" },
      { "contentDescription": { "match": "startsWith", "values": ["Ignorer", "Skip"] } }
    ],
    "adActive": [
      { "viewId": "ad_badge" },
      { "text": { "match": "equals", "values": ["Annonce", "Sponsorisé", "Ad", "Sponsored"] } }
    ],
    "adCountdown": [
      { "viewId": "ad_countdown" }
    ]
  }
}
```

Les identifiants et libellés ci-dessus sont des exemples : les vraies valeurs se relèvent sur
YouTube (§7).

| Champ | Type | Règle |
| --- | --- | --- |
| `schemaVersion` | entier | Doit valoir une version prise en charge par l'appli (aujourd'hui `1`) |
| `markersVersion` | entier | ≥ 1 ; augmente à chaque modification du fichier |
| `minAppVersionCode` | entier | ≥ 0 ; fichier ignoré si l'appli installée est plus ancienne |
| `minYouTubeVersionCode` | entier 64 bits | ≥ 0 ; fichier ignoré si YouTube installé est plus ancien ; `0` = toutes |
| `elements` | objet | Clés connues uniquement (tableau ci-dessous) |

| Élément | Obligatoire | Sens |
| --- | --- | --- |
| `skipButton` | oui | Le bouton « Ignorer » touchable |
| `adActive` | oui | Un signe qu'une publicité est en cours (badge « Annonce », compte à rebours…) |
| `adCountdown` | non | Le nœud qui affiche la durée restante de la publicité |

Chaque élément est une liste de **critères** ; un nœud correspond à l'élément s'il satisfait au
moins un critère. Un critère a exactement une de ces clés :

- `viewId` : comparé à la partie de `viewIdResourceName` après `:id/`, à l'identique ;
- `text` ou `contentDescription` : `{ "match": "equals" | "startsWith" | "contains", "values": [...] }`.

Les textes sont normalisés des deux côtés avant comparaison : Unicode NFC, espaces insécables
remplacés par des espaces, espaces de début et de fin retirés, minuscules (`Locale.ROOT`).

Les critères `viewId` sont à privilégier : ils fonctionnent quelle que soit la langue de YouTube.
Les critères de texte, en français et en anglais, ne servent que de secours quand un identifiant
change. Chaque élément obligatoire devrait avoir au moins un critère `viewId`.

### 2.3 Validation

Le validateur, dans `core`, sert à l'appli, à la CI et aux tests. Un fichier est rejeté en entier
au premier écart :

- taille > 64 Kio (lecture interrompue à 64 Kio + 1 octet, sans charger le reste) ;
- UTF-8 invalide, JSON invalide (strict : ni commentaires, ni virgules finales, ni clés sans
  guillemets) ;
- clé inconnue, type inattendu, champ obligatoire absent ;
- entier non écrit comme un entier JSON (`"1"`, `1.0` et `1e0` sont refusés), ou hors des bornes
  du tableau ci-dessus ;
- `schemaVersion` non prise en charge, vérifiée avant les autres clés : un fichier écrit pour un
  schéma plus récent est signalé comme tel plutôt que comme ayant des clés inconnues ;
- élément obligatoire vide (l'élément facultatif `adCountdown` peut être absent ou une liste
  vide) ;
- critère qui n'a pas exactement une clé ;
- plus de 32 critères par élément, plus de 16 valeurs par critère, liste `values` vide (le
  critère ne correspondrait à rien) ;
- chaîne vide, de plus de 128 caractères (comptés en unités de code UTF-16), ou contenant un
  caractère de contrôle ;
- valeur de texte vide une fois normalisée (§2.2) : avec `contains` ou `startsWith`, elle
  correspondrait à tous les nœuds.

La raison du rejet donne l'emplacement du premier écart, par exemple
`elements.skipButton[0].text.values[1]: must not be blank`. Elle ne cite du fichier que des noms
de clés et des nombres.

Le format ne permet ni expression régulière, ni code, ni URL : il n'existe aucun champ pour en
porter.

### 2.4 Choix du jeu de repères actif

Au démarrage du service et après chaque téléchargement réussi :

1. charger le fichier intégré (toujours valide : la CI l'a vérifié) ;
2. charger le fichier distant en cache (`filesDir/markers.json`), s'il existe et reste valide ;
3. retenir le distant seulement si sa `markersVersion` est supérieure à celle de l'intégré et si
   `minAppVersionCode` et `minYouTubeVersionCode` sont satisfaits ; sinon l'intégré. Si la
   version de YouTube ne peut pas être lue, seul `minYouTubeVersionCode = 0` est satisfait.

Sans aucun des deux fichiers, le service ne lit rien.

La version de YouTube s'obtient par `PackageManager.getPackageInfo`, ce qui demande la déclaration
`<queries><package android:name="com.google.android.youtube" /></queries>` dans le manifeste.
Ce n'est pas une permission.

### 2.5 Téléchargement (F6)

- `PeriodicWorkRequest` de 24 h, contrainte `NetworkType.CONNECTED`, nom unique, politique `KEEP`.
  Programmé au démarrage du service et à l'ouverture de l'écran principal, c'est-à-dire
  après l'accueil.
- `HttpURLConnection`, HTTPS uniquement, délais de connexion et de lecture de 10 s,
  en-tête `If-None-Match` avec l'ETag précédent : une réponse `304` ne coûte presque rien.
  L'ETag n'est envoyé que si le fichier téléchargé existe encore : sinon, une réponse `304` ne
  laisserait rien à utiliser.
- Les redirections ne sont pas suivies. Le `User-Agent` est `TapSkip` : celui d'Android par défaut
  donne le modèle du téléphone et la version du système.
- Fichier valide : écrit dans un fichier temporaire puis renommé (écriture atomique), ETag
  enregistré, service et écran principal prévenus. Fichier invalide : ignoré, le cache
  précédent reste.
- Rien n'est fait si le réglage « Connexions réseau » est désactivé : le travail est annulé et le
  worker vérifie aussi le réglage au lancement.
- Une connexion par jour au plus : une vérification en échec n'est pas retentée avant le lendemain.
  La date (`markersCheckedAt`) est enregistrée à chaque tentative, même en échec, et fixe le délai
  initial du travail : désactiver puis réactiver le réglage ne provoque pas de seconde connexion
  le même jour.

## 3. Lecture de l'écran

### 3.1 Configuration du service

`res/xml/accessibility_service.xml` :

| Attribut | Valeur |
| --- | --- |
| `packageNames` | `com.google.android.youtube` |
| `accessibilityEventTypes` | `typeWindowStateChanged \| typeWindowContentChanged \| typeWindowsChanged` |
| `accessibilityFlags` | `flagReportViewIds \| flagRetrieveInteractiveWindows` |
| `canRetrieveWindowContent` | `true` |
| `canPerformGestures` | `true` |
| `notificationTimeout` | `100` (ms) |

`flagRetrieveInteractiveWindows` donne la liste des fenêtres affichées (`getWindows`), qui sert à
savoir si YouTube est au premier plan (§3.2). Pour les autres fenêtres, le service ne lit que le
nom du paquet, jamais leur contenu.

### 3.2 Scan

- Déclenché par un événement, au plus une fois toutes les 100 ms (les événements suivants sont
  regroupés).
- **Premier plan :** YouTube est au premier plan si la fenêtre d'application active
  (`AccessibilityWindowInfo.TYPE_APPLICATION`, `isActive`) appartient à
  `com.google.android.youtube` et n'est pas en image dans l'image
  (`isInPictureInPictureMode == false`). Sinon, aucun parcours : l'instantané vaut
  `youTubeForeground = false`.
- Parcours en largeur de la fenêtre de YouTube, bornes : 40 niveaux (la racine est le niveau 1)
  et 2 000 nœuds par scan. Le parcours est fait par `core` (`ScreenScanner`) à travers l'interface
  `ScreenNode`, que l'appli implémente au-dessus d'`AccessibilityNodeInfo` : les fixtures de
  régression (§7) passent par le même code. Lire un enfant coûte un appel au système : le scan ne
  lit pas plus d'enfants qu'il ne peut encore en visiter.
- Chaque nœud est converti en `NodeView` (identifiant de vue, texte, description, rectangle,
  visible, activé), donné à `core` pour classement, puis oublié. Rien n'est gardé entre deux scans.
- Règles de classement :
  - un nœud non visible ne correspond à aucun élément ;
  - `skipButton` exige aussi que le nœud soit activé ; si plusieurs nœuds correspondent, le
    premier dans l'ordre du parcours en largeur l'emporte ;
  - les critères `viewId` sont comparés à la partie après `:id/`, ou à l'identifiant entier s'il
    n'a pas de `:id/` ; les textes ne sont normalisés (§2.2) que si un critère de texte en a
    besoin ;
  - `remainingMs` est lu dans le texte du nœud `adCountdown`, ou dans sa description si le texte
    est absent ; un nœud correspondant sans durée lisible n'arrête pas la recherche d'un autre.
- Le parcours s'arrête dès que `skipButton`, `adActive` et un `adCountdown` lisible sont tous
  trouvés (sans `adCountdown` si le jeu de marqueurs n'a aucun critère `adCountdown`), sinon à la
  fin de l'arborescence ou aux bornes. S'arrêter avant d'avoir lu `adCountdown` ferait perdre la
  durée restante, et le temps gagné (F7) retomberait sur l'estimation de 10 s.

Le scan produit un `ScreenSnapshot` :

```kotlin
data class ScreenSnapshot(
    val youTubeForeground: Boolean,   // YouTube au premier plan, hors image dans l'image
    val adActive: Boolean,
    val skipButton: Rect?,            // seulement si visible et activé
    val remainingMs: Long?,           // lu depuis adCountdown, null si absent ou illisible
)
```

`remainingMs` est extrait par du code de `core` : le dernier motif `m:ss` ou `mm:ss` du texte.
Un motif collé à d'autres chiffres ou deux-points, comme la fin de `h:mm:ss`, ne donne aucune
valeur plutôt qu'une valeur fausse. Aucune règle de lecture ne vient du fichier distant.

### 3.3 Surveillance hors événements

Le filtre `packageNames` prive le service des événements des autres applis : il ne voit pas
toujours YouTube partir. Pendant une publicité, la machine demande un scan au moins chaque
seconde (`wakeUpAtMs`, §1.3) ; chaque scan relit la liste des fenêtres et produit un instantané
`youTubeForeground = false` si YouTube n'est plus au premier plan (autre appli, écran d'accueil,
image dans l'image). Hors publicité, la machine ne demande aucun réveil.

## 4. Machine à états

### 4.1 États

```mermaid
stateDiagram-v2
    [*] --> OutsideYouTube
    OutsideYouTube --> Video : YouTube au premier plan
    Video --> Ad : adActive
    Ad --> TapScheduled : skipButton immobile sur 2 scans
    TapScheduled --> TapSent : délai écoulé, bouton inchangé
    TapScheduled --> TapScheduled : bouton déplacé (nouvelle tentative)
    TapScheduled --> GaveUp : bouton déplacé, tentative 2 faite
    TapScheduled --> Ad : bouton absent à l'échéance
    TapSent --> Ad : bouton disparu (passage enregistré)
    TapSent --> TapScheduled : bouton encore là après 1 s, tentative 2
    TapSent --> GaveUp : bouton encore là après 1 s, tentative 2 faite
    GaveUp --> Video : fin de publicité
    Ad --> Video : fin de publicité
    TapScheduled --> Video : fin de publicité
    TapSent --> Video : fin de publicité
    Video --> OutsideYouTube : YouTube quitte le premier plan
```

Depuis tous les états, `YouTube quitte le premier plan` mène à `OutsideYouTube` et la mise en
pause mène à `Paused` (non dessiné) ; la reprise mène à `OutsideYouTube`, et le scan suivant
replace la machine.

| État | Sens |
| --- | --- |
| `OutsideYouTube` | YouTube pas au premier plan : autre appli, écran d'accueil, image dans l'image |
| `Video` | YouTube affiché, pas de publicité |
| `Ad` | Publicité en cours, bouton « Ignorer » absent (pas encore apparu, ou jamais) |
| `TapScheduled` | Délai tiré, appui en attente |
| `TapSent` | Geste envoyé, attente de la disparition du bouton |
| `GaveUp` | Deux tentatives sans effet, plus rien jusqu'à la publicité suivante |
| `Paused` | Service en pause : aucun appui, aucune coupure |

### 4.2 Règles

- **Fin de publicité :** `adActive` absent pendant 500 ms d'affilée. Le délai évite de couper et
  rétablir le son entre deux publicités enchaînées.
- **Type de publicité :** YouTube n'annonce pas à l'avance si une publicité sera désactivable ;
  le bouton apparaît après un temps variable. La machine ne classe donc pas les publicités : elle
  reste en `Ad` jusqu'au bouton ou jusqu'à la fin.
- **Réveils :** pendant une publicité, la machine demande un scan à la plus proche de ces
  heures : la fin de la publicité (500 ms après le dernier signe), le contrôle du bouton immobile,
  l'appui, la vérification après un appui, et dans tous les cas une seconde plus tard (§3.3). Une
  heure déjà passée qui attend une autre condition (comme un signe de publicité à l'échéance) est
  laissée au scan de chaque seconde.
- **Bouton immobile :** le bouton peut apparaître avec une animation. La machine ne passe en
  `TapScheduled` que lorsque deux scans successifs donnent le même rectangle. À la première
  apparition, elle demande un scan de contrôle 150 ms plus tard, sans attendre un nouvel
  événement. Ce temps d'attente compte dans le délai tiré : l'appui est dû à la première
  apparition du bouton plus le délai, il reste donc dans la plage réglée. Si l'immobilité a pris
  plus longtemps que le délai, l'appui a lieu aussitôt.
- **Appui :** au passage en `TapScheduled`, la machine tire le délai et le geste (§5) et demande un
  scan à l'échéance. À ce scan : bouton absent → retour à `Ad` ; bouton déplacé → la tentative
  compte et une nouvelle est planifiée avec un nouveau délai à partir de maintenant ; sinon elle
  renvoie `Tap(action, bounds)` et passe en `TapSent`.
- **Après un appui :** bouton disparu → `RecordSkip` (§4.4) et retour à `Ad`, où la fin de la
  publicité est attendue ; bouton encore là 1 s après l'appui → nouvelle tentative, ou `GaveUp`
  après la seconde.
- **Tentatives :** au plus 2 par publicité. Une tentative est un geste ou, si
  `dispatchGesture` renvoie `false` ou appelle `onCancelled`, un `ACTION_CLICK` sur le nœud : ce
  repli est fait par l'appli dans la même tentative. Un passage réussi remet les tentatives à
  zéro : la publicité suivante de la même période (publicités enchaînées) a droit aux siennes.
- **Cible du clic :** l'appli cherche le premier nœud visible, en largeur d'abord et dans les
  limites du parcours, dont les limites égalent celles du bouton ; s'il n'est pas cliquable, son
  plus proche ancêtre cliquable, jusqu'à 4 niveaux au-dessus, et sinon le nœud lui-même. Un clic
  qui échoue laisse le bouton à l'écran : la vérification 1 s après l'appui le compte comme une
  tentative ratée.
- **Jamais d'appui hors publicité :** un appui n'est planifié que si `adActive` est vrai dans
  l'instantané courant, et `Tap` n'est renvoyé que s'il l'est encore dans l'instantané pris à
  l'échéance ; sinon la machine attend le signe de publicité ou la fin de la publicité.

### 4.3 Coupure du son (F3)

La coupure se décide d'après l'état et les réglages :

- option « Couper le son » désactivée ou `Paused` : jamais ;
- à l'entrée en `Ad` : couper ;
- le son reste coupé jusqu'à la fin de la publicité (retour à `Video` ou `OutsideYouTube`), y
  compris pendant l'appui sur « Ignorer ». Entre deux publicités enchaînées, il n'est pas rétabli
  (§4.2, fin de publicité) ;
- désactiver l'option pendant une publicité rétablit le son aussitôt ; l'activer le coupe
  aussitôt ;
- la mise en pause ou le départ de YouTube pendant une publicité rétablit le son.

Exécution dans `app` (`MuteController`) :

1. Avant de couper, lire `AudioManager.isStreamMute(STREAM_MUSIC)`. Déjà coupé par
   l'utilisateur : ne rien faire et ne rien enregistrer.
2. Enregistrer `mutedByTapSkip = true` dans DataStore, **puis** appeler `ADJUST_MUTE`. Si le
   processus meurt entre les deux, le rétablissement au démarrage suivant est sans effet.
3. Pour rétablir : si `mutedByTapSkip` vaut `true`, `ADJUST_UNMUTE` puis
   `mutedByTapSkip = false`. Si le flux n'est plus coupé, l'utilisateur l'a rétabli : seulement
   `mutedByTapSkip = false`.
4. Si l'utilisateur rétablit le son lui-même pendant la publicité, TapSkip oublie la coupure et ne
   recoupe pas avant la publicité suivante.
5. `onServiceConnected` (y compris après un redémarrage du téléphone) : si `mutedByTapSkip` vaut
   `true`, rétablir. Même chose dans `onUnbind` et `onDestroy`.

### 4.4 Statistiques (F7)

- `RecordSkip(savedMs)` à la disparition du bouton après un appui : `savedMs = remainingMs` lu
  au moment de l'appui, ou 10 000 ms s'il était absent.
- `RecordMuted` à la fin d'une période de publicité dont le son a été coupé par TapSkip et sans
  passage réussi : une publicité sans bouton « Ignorer », ou dont le bouton n'a pas pu être
  touché, passée en silence. La machine ne sait pas si `MuteController` a réellement coupé :
  l'appli ne compte `RecordMuted` que s'il l'a fait pendant cette période de publicité, pas quand
  l'utilisateur avait déjà coupé le son.
- Rien n'est enregistré quand YouTube quitte le premier plan ou que le service est mis en pause
  pendant une publicité.
- Les compteurs sont des entiers dans DataStore ; aucune donnée d'écran n'y est jointe.

## 5. Algorithmes

### 5.1 Délai avant l'appui (F2)

Loi bêta de paramètres (2, 5) ramenée sur la plage réglée :

```text
délai = min + (max − min) × X,   X ~ Bêta(2, 5)
```

- Mode à 20 % de la plage, moyenne à 29 % : la plupart des appuis sont rapides, quelques-uns
  plus lents, comme un temps de réaction humain. Avec la plage par défaut (0,4 – 1,5 s) : mode
  0,62 s, moyenne 0,71 s.
- Tirage sans bibliothèque : pour des paramètres entiers, Bêta(2, 5) est la 2ᵉ plus petite valeur
  de 6 tirages uniformes sur [0, 1].
- Si `min = max`, le délai vaut `min`.

### 5.2 Point et durée du geste

- Zone autorisée : le rectangle du bouton réduit de 25 % de chaque côté (le quart central de sa
  surface).
- Sur chaque axe, moyenne de deux tirages uniformes dans la zone : distribution triangulaire,
  plus dense au centre.
- Durée : entier uniforme de 40 à 120 ms.
- Geste : un `Path` réduit à un point (`moveTo`), une `StrokeDescription(path, 0, durée)`.
- Bouton de moins de 8 px de côté : pas de geste, `ACTION_CLICK` directement.

### 5.3 Comparaison de versions (F8)

Semver `majeur.mineur.correctif` comparé numériquement. Une étiquette de release qui ne suit pas
exactement le format `vX.Y.Z` est ignorée.

## 6. Composants Android

### 6.1 Réglages et état (DataStore Preferences)

| Clé | Type | Défaut | Rôle |
| --- | --- | --- | --- |
| `paused` | booléen | `false` | Pause (F5), conservée après redémarrage |
| `muteEnabled` | booléen | `true` | F3 |
| `delayMinMs`, `delayMaxMs` | entier | 400, 1500 | Plage du délai, 0 – 5000 |
| `networkEnabled` | booléen | `true` | F6 et F8 |
| `updateNotifications` | booléen | `true` | F8 |
| `mutedByTapSkip` | booléen | `false` | F3, rétablissement après plantage |
| `statSkipped`, `statMuted`, `statSavedMs` | entier long | 0 | F7 |
| `markersEtag`, `markersCheckedAt` | texte, long | — | F6 |
| `updateCheckedAt` | long | — | F8 |
| `updateLatestTag` | texte | — | F8, bannière |
| `updateNotifiedTag` | texte | — | F8, une notification par version |
| `onboardingDone` | booléen | `false` | Tutoriel |

Le service observe le flux DataStore : un changement de réglage s'applique sans redémarrer.

### 6.2 Tuile (F5)

- `TileService` en mode actif (`META_DATA_ACTIVE_TILE`), déclaré comme interrupteur
  (`META_DATA_TOGGLEABLE_TILE`). Le service d'accessibilité demande la mise à jour avec
  `requestListeningState` à son démarrage, à son arrêt, et à chaque changement des réglages qu'il
  observe, `paused` compris, qu'il vienne de la tuile ou de l'écran de l'appli.
- États : actif, en pause, indisponible (service désactivé dans l'accessibilité). Dans ce dernier
  cas, un appui ouvre l'appli sur l'écran d'état, après déverrouillage si le téléphone est
  verrouillé. « Indisponible » s'affiche comme une tuile inactive avec son propre sous-titre, et
  non comme `Tile.STATE_UNAVAILABLE` : Android ignore les appuis sur une telle tuile.
- Mise en pause : `paused = true` ; la machine passe en `Paused`, ce qui annule l'appui planifié et
  rétablit le son coupé par TapSkip.

### 6.3 Vérification des mises à jour (F8)

- `PeriodicWorkRequest` de 24 h, mêmes contraintes que §2.5, et mêmes règles : pas de nouvelle
  tentative avant le lendemain, date (`updateCheckedAt`) enregistrée à chaque tentative,
  redirections non suivies. C'est un travail à part : avec les repères, TapSkip se connecte au
  plus deux fois par jour.
- `GET https://api.github.com/repos/TapSkip/tapskip/releases/latest` (l'API exclut d'elle-même les
  brouillons et les préversions), en-têtes `Accept: application/vnd.github+json` et
  `User-Agent: TapSkip/<versionName>`, sans authentification.
- Seul `tag_name` est lu, et une réponse de plus de 1 Mo est ignorée. L'URL ouverte est
  construite par l'appli :
  `https://github.com/TapSkip/tapskip/releases/tag/<tag>`, après validation du format du tag.
  L'appli ne suit aucune URL fournie par la réponse.
- Le dernier tag est enregistré dans `updateLatestTag`. L'écran principal affiche une bannière tant
  qu'il est supérieur à la version installée, même si les notifications sont refusées.
- Canal de notification « Mises à jour », importance par défaut ; une seule notification par
  version. Le tag n'est enregistré dans `updateNotifiedTag` que si la notification a pu être
  envoyée : si l'utilisateur autorise les notifications plus tard, la vérification suivante
  annonce la version.

### 6.4 Tutoriel

- État du service : `AccessibilityManager.getEnabledAccessibilityServiceList` contient-il le
  composant de TapSkip.
- Affiché au lancement tant qu'il n'est pas terminé (`onboardingDone`), puis l'écran principal.
  Cinq étapes : bienvenue, paramètres restreints, activation, notifications, vérification finale ;
  chaque étape après la première a un bouton « Retour ».
- Paramètres restreints : l'appli ne peut lire ni cet état, ni si le service peut être activé.
  Elle ouvre l'écran Infos de l'appli (`ACTION_APPLICATION_DETAILS_SETTINGS`) avec les
  explications ; la vérification est celle de l'étape d'activation, dont le message d'échec
  renvoie à cette étape.
- Activation : `ACTION_ACCESSIBILITY_SETTINGS`, puis contrôle de l'état dans `onResume`. Toujours
  désactivé au retour : l'étape le dit et propose de réessayer. L'utilisateur peut aussi
  continuer sans l'activer (« Plus tard ») ; la vérification finale dit alors que les publicités
  ne seront pas passées et propose de revenir en arrière ou de terminer quand même, et l'écran
  principal affiche le service comme désactivé.
- Notifications : demande de `POST_NOTIFICATIONS` à l'étape dédiée du tutoriel, sautée si elle
  est déjà accordée. Un refus est accepté sans insister ; la bannière dans l'appli (F8) reste
  affichée.

### 6.5 Permissions

| Permission | Origine | Usage |
| --- | --- | --- |
| `INTERNET` | déclarée | F6, F8 |
| `POST_NOTIFICATIONS` | déclarée | F8, demandée à l'exécution |
| `BIND_ACCESSIBILITY_SERVICE` | protège le service | F1 |
| `BIND_QUICK_SETTINGS_TILE` | protège la tuile | F5 |
| `ACCESS_NETWORK_STATE` | WorkManager | Contrainte réseau |
| `RECEIVE_BOOT_COMPLETED` | WorkManager | Replanification après redémarrage |
| `WAKE_LOCK` | WorkManager | Exécution des tâches |
| `FOREGROUND_SERVICE` | WorkManager | Retirée (`tools:node="remove"`) |
| `<applicationId>.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | AndroidX Core | Retirée (`tools:node="remove"`), avec sa déclaration `<permission>` : ne sert qu'avant Android 13 |

La tâche `app:checkPermissions`, lancée par `check`, lit le manifeste fusionné de la release via
l'API des variantes et échoue si sa liste de `uses-permission` diffère des permissions déclarées
et des bibliothèques de ce tableau, hors permissions retirées, ou s'il déclare une `<permission>`.
Elle est dans `app` plutôt que `tools` car elle a besoin de l'artefact du manifeste fusionné de
l'appli.

### 6.6 Journaux

Un seul point d'entrée, `TapLog`, qui n'accepte qu'un type énuméré d'événements (transition
d'état, durée de scan, résultat de geste, version de repères). Il n'existe aucune fonction pour
journaliser une chaîne libre : aucun texte de l'écran ne peut finir dans les journaux.

## 7. Fixtures de non-régression

### 7.1 Capture

- Fonction présente **uniquement dans la variante debug** : l'action « Capturer dans 3 s » de la
  notification de debug enregistre la fenêtre d'application de YouTube 3 s plus tard, ce qui
  laisse le temps de refermer le volet des notifications. L'arborescence est copiée dans les
  bornes d'un scan (§3.2).
- L'anonymisation se fait sur le téléphone, avant toute écriture : les textes et descriptions qui
  ne correspondent à aucun critère de texte des repères connus (pour leur propre champ) sont
  remplacés par `"…"`, suivi des durées `m:ss` qu'ils contenaient, pour que le compte à rebours
  d'une publicité garde sa durée restante : `"Ad · 0:12"` devient `"… 0:12"`. Les identifiants
  de vue, classes, rectangles et états sont conservés. Tant qu'aucun fichier de repères n'existe,
  tous les textes sont masqués.
- Le fichier, nommé `capture-<date>-<heure>.json`, est écrit dans le stockage privé de l'appli,
  puis récupéré par `adb exec-out run-as io.github.tapskip cat files/fixtures/<nom>.json`.
- La variante release ne contient pas cette fonction.

### 7.2 Format

`core/src/test/resources/fixtures/<versionYouTube>/<cas>.json` :

```json
{
  "youTubeVersion": "20.49.37",
  "case": "skippable-button-visible",
  "tree": { "viewId": "…", "className": "…", "text": "…", "contentDescription": "…",
            "bounds": [0, 0, 1080, 2400], "visible": true, "enabled": true,
            "children": [] },
  "expected": { "adActive": true, "skipButton": true, "remainingMs": 12000 }
}
```

- `bounds` vaut `[gauche, haut, droite, bas]` ; les champs nuls d'un nœud et les `children`
  vides sont omis.
- Une capture neuve a `"expected": null` : le contributeur le remplit, et renomme `case` et le
  fichier, avant d'ajouter la fixture.

Le test charge chaque fixture, la scanne avec les repères de `markers/markers.json` et compare
le résultat à `expected`. Chaque bug corrigé ajoute sa fixture.

## 8. Build, CI et releases

### 8.1 Build local dans Docker

- `compose.yaml`, service `build` : image avec le JDK qu'exige la version du plugin Android
  Gradle retenue (fixée à la création du projet) et le SDK Android (cmdline-tools,
  plateforme et build-tools de la `compileSdk`), dépôt monté dans `/workspace`, cache Gradle dans
  un volume nommé.
- Clé de signature debug : `ANDROID_USER_HOME` pointe vers un second volume nommé,
  `android-user-home`, où le plugin Android Gradle crée la clé une seule fois. Chaque APK debug
  est signé avec la même clé et s'installe par-dessus le précédent ; sinon, chaque nouveau
  conteneur créerait une nouvelle clé. La signature des versions publiées n'est pas concernée
  (§8.3).
- Commande : `docker compose run --rm build ./gradlew assembleDebug`.
- `compileSdk` et `targetSdk` : dernière API stable ; `minSdk` : 33. Versions fixées dans
  `gradle/libs.versions.toml`.

### 8.2 CI (GitHub Actions)

Sur chaque pull request et sur chaque push vers `dev` et `main`, dans la même image Docker :

1. `./gradlew check` : tests unitaires de `core` (fixtures comprises), lint Android, style
   (ktlint) ;
2. couverture de `core` (Kover) : au moins 70 % des lignes, sinon échec ;
3. `tools:validateMarkers` : `markers/markers.json` valide, et, si le fichier a changé,
   `markersVersion` supérieure à celle de la version de référence : la branche cible pour une
   pull request, le commit précédent (`HEAD~1`) pour un push ;
4. `app:checkPermissions` (§6.5).

Les étapes 3 et 4 tournent dans `check` : une vérification locale les lance aussi. L'image de
build n'a pas git : le workflow récupère tout l'historique, extrait le fichier de repères de
référence dans `build/` et passe son chemin dans `MARKERS_REFERENCE`. Sans cette variable, comme
en local, `validateMarkers` ne vérifie que la validité.

Les tests instrumentés (démarrage du service, geste sur un écran de test, tuile) tournent sur un
émulateur dans un job séparé.

### 8.3 Releases

Déclenchées par un tag `vX.Y.Z`, après approbation de l'exécution par le mainteneur :

1. contrôle que le tag est sur `main` ;
2. `./gradlew check koverVerify assembleRelease`, sans aucun secret ;
3. contrôle que le paquet et la version lus dans l'APK correspondent au tag ;
4. signature avec `apksigner`, dans un conteneur à part, sans réseau, après la compilation Gradle :
   la clé est décodée depuis le secret `SIGNING_KEYSTORE_BASE64` en mémoire uniquement (tmpfs),
   avec `SIGNING_KEYSTORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`. Aucun plugin ni
   bibliothèque ne peut la lire, et elle disparaît avec le conteneur ;
5. `apksigner verify` ;
6. release GitHub en **brouillon** avec l'APK, son empreinte SHA-256 et des notes de version
   générées. Le mainteneur réécrit les notes, teste l'APK et publie à la main : d'ici là, la
   vérification des mises à jour (§6.3) ne la voit pas.

Les quatre secrets appartiennent à un environnement GitHub `release`, limité aux tags `v*` : un
workflow lancé depuis une branche ne peut pas les lire. Aucun cache n'est utilisé, car un autre
workflow aurait pu y écrire. Les scripts sont dans `scripts/release/`, et les étapes du mainteneur
dans [RELEASING-fr_FR.md](RELEASING-fr_FR.md).

## 9. Dépendances proposées

Aucune n'est installée tant qu'elle n'est pas validée.

| Dépendance | Module | Raison |
| --- | --- | --- |
| Kotlin, Android Gradle Plugin | tous | Langage et build |
| kotlinx.serialization (JSON) | `core` | Lecture stricte de `markers.json` et de la réponse GitHub |
| Jetpack Compose (BOM), Material 3, Activity Compose | `app` | Interface |
| AndroidX DataStore Preferences | `app` | Réglages, état, statistiques |
| AndroidX WorkManager | `app` | Vérifications quotidiennes |
| JUnit 5 | `core`, `tools` | Tests unitaires |
| ktlint (plugin Gradle) | tous | Style Kotlin, vérifié en CI |
| Kover | `core` | Mesure de couverture, seuil de 70 % |
| AndroidX Test, Espresso | `app` | Tests instrumentés |
| Action d'émulateur Android pour GitHub Actions | CI | Tests instrumentés en CI |

Pas de client HTTP (`HttpURLConnection` suffit), pas d'injection de dépendances, pas de
bibliothèque de journalisation.
