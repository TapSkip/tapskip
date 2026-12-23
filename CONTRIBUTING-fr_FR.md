# Contribuer à TapSkip

[English version](CONTRIBUTING.md)

Merci de votre aide ! TapSkip a besoin de ses contributeurs pour continuer à fonctionner quand
YouTube change son interface. Ce guide explique comment signaler un problème, corriger les repères
et modifier le code.

Avant tout, lisez le [PRD](docs/PRD-fr_FR.md) (ce que TapSkip fait et ne fait pas) et, pour le
code, la [conception technique](docs/TECHNICAL-fr_FR.md).

## Signaler un problème

Ouvrez une [issue](https://github.com/TapSkip/tapskip/issues), en anglais si possible, avec :

- la version de TapSkip et celle des repères (« À propos », en bas de l'écran principal) ;
- la version de YouTube (Paramètres Android → Applications → YouTube) ;
- la version d'Android et le modèle du téléphone ;
- la langue de YouTube ;
- ce qui s'est passé et ce que vous attendiez : bouton non touché, son non coupé ou non rétabli…

Ne collez jamais de capture d'écran ou de journal qui montre votre compte, votre historique ou les
vidéos que vous regardez.

## Corriger les repères

Quand YouTube change son interface, TapSkip ne trouve plus le bouton « Ignorer ». La correction
est en général une modification de [`markers/markers.json`](markers/markers.json), sans toucher au
code.

1. Installez la version **debug** de TapSkip et lancez une publicité sur YouTube. La préparation
   du téléphone et d'`adb` est décrite dans [Tester sur un téléphone](docs/DEVICE-TESTING-fr_FR.md).
2. Capturez l'écran avec l'action de la notification de debug. Les textes qui ne sont pas des
   repères connus sont remplacés sur le téléphone avant tout enregistrement.
3. Récupérez la capture :

   ```sh
   adb exec-out run-as io.github.tapskip cat files/fixtures/<nom>.json
   ```

4. Repérez le nouvel identifiant de vue de l'élément (`viewId`) et mettez à jour
   `markers/markers.json`. Préférez les identifiants de vue aux libellés : ils fonctionnent dans
   toutes les langues.
5. Augmentez `markersVersion` de 1.
6. Ajoutez la capture comme fixture dans `core/src/test/resources/fixtures/<versionYouTube>/`,
   avec le résultat attendu.
7. Ouvrez une pull request (voir plus bas).

Le format du fichier et ses limites sont décrits dans la
[conception technique](docs/TECHNICAL-fr_FR.md) §2.

## Modifier le code

### Installation

Seuls Git et Docker sont nécessaires. Gradle tourne toujours dans Docker :

```sh
# Vérification complète : à lancer avant chaque commit
docker compose run --rm build ./gradlew check koverVerify

# APK de debug
docker compose run --rm build ./gradlew assembleDebug

# Formatage du code Kotlin
docker compose run --rm build ./gradlew ktlintFormat
```

### Branches

- `main` : code publié.
- `dev` : branche d'intégration, cible de toutes les pull requests.
- Les branches de travail partent de `dev` et se nomment `<type>/<mots-clés>` : un type de
  commit, puis des mots en minuscules séparés par des tirets, en anglais. Exemples :
  `feat/remote-markers`, `fix/mute-restore`.

### Commits

Les commits suivent les
[conventions git de l'EU component library](https://ec.europa.eu/component-library/v1.15.0/eu/docs/conventions/git/) :

```text
<type>(<scope>): <sujet>

<corps>

<pied>
```

- **Types :** `feat`, `fix`, `docs`, `style`, `refactor`, `perf`, `test`, `chore`, `build`
  (Gradle, Docker, dépendances), `ci` (GitHub Actions), `revert`.
- **Scopes** (facultatifs) : `core`, `app`, `tools`, `markers`, `ci`, `docs`, `build`. Un nouveau
  scope peut être ajouté si aucun ne convient.
- **Sujet :** en anglais, à l'impératif présent, sans majuscule au début, sans point final.
- **Pied :** `Closes #<numéro>` quand une issue existe, `BREAKING CHANGE: …` pour un changement
  incompatible.
- 100 caractères au plus par ligne.
- Un changement logique par commit ; chaque commit compile et passe les tests.

Exemple :

```text
fix(app): restore sound when youtube goes to picture-in-picture

The service only checked whether a YouTube window was visible, so the sound stayed muted when the
video moved to picture-in-picture. Treat picture-in-picture as leaving the foreground.

Closes #42
```

### Pull requests

- Cible : `dev`.
- Le titre est l'en-tête du commit dans lequel la pull request sera squashée, par exemple
  `feat(core): add marker validation`.
- La description dit ce qui change et pourquoi, comment c'est testé, et quels tests manuels sur
  téléphone sont nécessaires.
- Les pull requests sont squashées dans `dev`. `dev` est fusionné dans `main` au moment d'une
  release.
- Demandez avant d'ajouter une dépendance, de modifier la CI, la signature, les permissions ou la
  structure de `markers/markers.json` : ouvrez d'abord une issue.

### Code

- Le code, les identifiants, les commentaires et les messages de commit sont en anglais.
- [Conventions de code Kotlin](https://kotlinlang.org/docs/coding-conventions.html),
  100 caractères par ligne, vérifiées par ktlint.
- KDoc sur toute l'API publique ; dans le code, commentez le *pourquoi*, pas le *quoi*.
- Toute modification de `core` arrive avec ses tests ; toute correction de bug avec un test qui le
  reproduit.
- La couverture des lignes de `core` reste à 70 % ou plus.
- Rien de l'écran de YouTube ne doit finir dans les journaux : utilisez uniquement `TapLog`.

### Documentation

Chaque document existe en anglais et en français (suffixe `-fr_FR`). Mettez à jour les deux dans
la même pull request. Si vous ne parlez pas français, dites-le dans la pull request et le
mainteneur traduira.

## Releases

Le mainteneur fusionne `dev` dans `main` et crée le tag `vX.Y.Z`. La CI compile et signe alors
l'APK, et prépare la release en brouillon. Le mainteneur complète les notes de version et la publie.
Voir [docs/RELEASING-fr_FR.md](docs/RELEASING-fr_FR.md).

## Licence

TapSkip est sous licence [GPLv3](LICENSE-fr_FR.md). En contribuant, vous acceptez que votre contribution
soit publiée sous la même licence.
