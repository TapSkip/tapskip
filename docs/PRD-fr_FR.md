# PRD — TapSkip

> Statut : brouillon v0.1 — 14 décembre 2026
> Projet personnel open source. La conception technique est décrite dans
> [TECHNICAL-fr_FR.md](TECHNICAL-fr_FR.md). Version anglaise : [PRD.md](PRD.md).

## 1. Résumé

TapSkip est une application Android qui ignore automatiquement les publicités de l'application
officielle YouTube. Dès que le bouton « Ignorer » apparaît, elle le touche après un délai aléatoire,
comme le ferait une personne. Pendant chaque publicité, elle coupe le son, puis le rétablit à la
reprise de la vidéo. L'utilisateur l'active une fois et n'a plus rien à faire.

TapSkip ne modifie pas l'application YouTube, n'intercepte aucun trafic et ne demande pas le root.

## 2. Problème

Les publicités de YouTube interrompent les vidéos. Les solutions existantes demandent toutes un
compromis :

| Solution | Compromis |
| --- | --- |
| YouTube Premium | Payant. |
| ReVanced | Application modifiée à repatcher à chaque mise à jour, connexion Google par GmsCore. |
| NewPipe et similaires | Pas de compte Google, pas de recommandations. |
| Filtrage DNS | Ne fonctionne plus sur YouTube. |

Certains utilisateurs veulent garder l'application officielle, leur compte et ses mises à jour, et
seulement ne plus avoir à toucher « Ignorer ».

## 3. Objectifs et non-objectifs

### Objectifs

1. Ignorer chaque publicité désactivable sans action de l'utilisateur.
2. Couper le son de chaque publicité et le rétablir à la reprise de la vidéo.
3. Rester utilisable plusieurs mois sans nouvelle version, grâce à des repères mis à jour à distance.
4. Ne collecter aucune donnée : tout reste sur le téléphone.

### Non-objectifs

- Bloquer ou faire disparaître les publicités (impossible sans modifier YouTube).
- Passer les publicités avant l'apparition du bouton « Ignorer ».
- Agir en image dans l'image (PiP) : YouTube n'y affiche pas le bouton « Ignorer ». Passer en
  image dans l'image revient à quitter YouTube (F3).
- Couvrir YouTube Music, YouTube Kids, YouTube sur le web ou d'autres applications.
- iOS (aucune API équivalente).
- Publication sur le Play Store (Google interdit cet usage de l'accessibilité).
- Ignorer les segments sponsorisés intégrés aux vidéos (domaine de SponsorBlock).

## 4. Utilisateurs

- **Utilisateur principal :** personne à l'aise avec l'installation d'un APK, qui garde
  l'application YouTube officielle.
- **Contributeur :** développeur qui corrige les repères quand YouTube change son interface.

## 5. Parcours

### 5.1 Installation et premier lancement

1. L'utilisateur télécharge l'APK depuis les releases GitHub et l'installe.
2. Au premier lancement, un tutoriel guidé :
   1. explique ce que fait TapSkip et ce qu'il lit : le contenu de l'écran de YouTube, et le nom
      des autres applis affichées pour savoir si YouTube est encore au premier plan ;
   2. explique comment autoriser les « paramètres restreints » (Android 13 et plus bloque
      l'activation de l'accessibilité pour un APK installé à la main) : écran Infos de l'appli →
      menu ⋮ → « Autoriser les paramètres restreints » ;
   3. ouvre les réglages d'accessibilité pour activer le service TapSkip ;
   4. demande l'autorisation d'envoyer des notifications, en expliquant qu'elle ne sert qu'à
      signaler une nouvelle version ; un refus n'empêche pas TapSkip de fonctionner ;
   5. vérifie au retour que le service est actif et affiche « Tout est prêt ».
3. Si une étape échoue, le tutoriel le dit et propose de recommencer l'étape.

### 5.2 Usage courant

1. L'utilisateur regarde YouTube normalement.
2. Une publicité commence : TapSkip coupe le son. YouTube n'indique pas à l'avance si la
   publicité sera désactivable.
3. Si le bouton « Ignorer » apparaît (après un temps variable : 5 s, 10 s, 20 s…), TapSkip le
   touche après un délai aléatoire. La vidéo reprend avec le son.
4. Sinon, TapSkip rétablit le son dès la fin de la publicité.

### 5.3 Pause rapide

L'utilisateur ajoute la tuile « TapSkip » aux réglages rapides. Un appui met le service en pause
(rien n'est touché, le son n'est jamais coupé) ou le réactive. L'état est visible sur la tuile et
dans l'application.

## 6. Exigences fonctionnelles

### F1 — Détection des publicités

- Le service d'accessibilité n'observe **que** l'application YouTube officielle, et seulement
  quand elle est au premier plan.
- Il détecte :
  - le bouton « Ignorer » visible et activé ;
  - l'état « publicité en cours » (badge « Annonce », compte à rebours…).
- La détection s'appuie sur une liste de **repères** : en priorité les identifiants internes des
  éléments de l'écran de YouTube, qui ne dépendent pas de la langue ; en secours, des libellés et
  descriptions en français et en anglais. Si YouTube est dans une autre langue, seuls les
  identifiants fonctionnent.
- Les repères viennent d'un fichier de données (voir F6) ; la logique de correspondance ne contient
  aucun libellé en dur.
- La détection fonctionne en lecture plein écran et en mode portrait. Dans le mini-lecteur, elle
  fonctionne si YouTube y affiche le bouton « Ignorer ».

### F2 — Appui simulé

- Délai aléatoire avant l'appui, tiré dans la plage réglée par l'utilisateur
  (défaut : **0,4 s à 1,5 s**, bornes possibles 0 s à 5 s). Distribution non uniforme : plus
  d'appuis rapides que lents, pour ressembler à un temps de réaction humain.
- L'appui est un geste tactile simulé, à un point aléatoire de la zone du bouton, loin de ses
  bords, d'une durée aléatoire de 40 à 120 ms. Si le geste échoue, TapSkip active le bouton par
  l'accessibilité.
- L'appui n'est prévu qu'une fois le bouton immobile : s'il apparaît avec une animation, TapSkip
  attend la fin du mouvement.
- Avant l'appui, vérifier à nouveau que le bouton est toujours affiché et à la même place.
- Un seul appui par apparition du bouton ; au plus 2 tentatives, puis abandon jusqu'à la publicité
  suivante.
- Jamais d'appui en dehors d'une publicité détectée.

### F3 — Coupure du son

- Option activée par défaut, désactivable.
- Couper le son des médias du téléphone dès qu'une publicité est détectée, désactivable ou non :
  YouTube ne l'indique qu'à l'apparition du bouton « Ignorer », après un délai variable.
- Rétablir le son dès que la publicité se termine, que YouTube quitte le premier plan (autre
  appli, écran d'accueil, passage en image dans l'image), que le service est mis en pause ou
  arrêté.
- Ne jamais rétablir un son que l'utilisateur avait coupé lui-même avant la publicité.
- La coupure ne dépend pas de la sortie audio : même comportement sur le haut-parleur, un casque
  filaire ou Bluetooth, sans option dédiée.
- L'état « son coupé par TapSkip » est enregistré : si le service est tué, il rétablit le son au
  redémarrage suivant.

### F4 — Réglages

- Activer ou désactiver la coupure du son.
- Plage du délai aléatoire (curseur à deux poignées).
- Pause ou reprise du service.
- « Connexions réseau » : désactivé, TapSkip ne se connecte plus jamais à Internet (ni repères
  distants, ni vérification des mises à jour).
- Activer ou désactiver la notification de nouvelle version (F8).
- État du service (actif, en pause, désactivé dans l'accessibilité) avec un bouton pour corriger.
- Version des repères en cours d'utilisation et date de la dernière mise à jour.
- Liens : code source, signaler un problème, licence.

### F5 — Pause rapide

- Tuile des réglages rapides, à trois états :
  - **actif** : un appui met en pause ;
  - **en pause** : un appui réactive ;
  - **indisponible** : le service est désactivé dans l'accessibilité ; un appui ouvre l'appli sur
    l'écran d'état pour le réactiver.
- La pause est conservée après un redémarrage du téléphone.
- Mettre en pause pendant une publicité dont le son est coupé par TapSkip rétablit le son
  aussitôt et annule tout appui en attente.

### F6 — Repères distants

- Un fichier de repères est intégré à l'appli et utilisé par défaut.
- Au plus une fois par jour, et seulement s'il y a un réseau, l'application télécharge le fichier
  de repères depuis le dépôt [TapSkip/tapskip](https://github.com/TapSkip/tapskip) (HTTPS,
  adresse fixe dans le code).
- Le fichier contient **uniquement des données** : version de format, version des repères,
  versions minimales de TapSkip et de YouTube concernées, listes d'identifiants et de libellés.
  Jamais de code, d'expression régulière arbitraire ni d'URL.
- Validation stricte : taille maximale (64 Ko), format, longueur des textes. Un fichier invalide
  est ignoré et l'application garde la dernière version valide.
- Le fichier distant n'est retenu que si sa version est supérieure à celle intégrée.

### F7 — Statistiques

- Stockées sur le téléphone uniquement.
- Totaux : publicités ignorées, publicités sans bouton « Ignorer » passées en silence, temps
  estimé gagné.
- Temps gagné : durée restante de la publicité au moment de l'appui, si YouTube l'affiche ; sinon
  estimation fixe de **10 s**.
- Bouton « Remettre à zéro » avec confirmation.

### F8 — Vérification des mises à jour

- Au plus une fois par jour, demander à GitHub la dernière release publiée du dépôt
  `TapSkip/tapskip`, hors préversions (adresse fixe dans le code).
- Si une version plus récente existe : bannière dans l'application et notification (désactivable,
  F4).
- L'appui ouvre la page de la release dans le navigateur. TapSkip ne télécharge ni n'installe
  d'APK lui-même.
- Rien n'est vérifié si « Connexions réseau » est désactivé (F4).

### F9 — Langues

- Interface en français et en anglais, selon la langue du téléphone ; anglais par défaut pour
  toute autre langue.
- Les repères (F1) sont indépendants de la langue de l'interface de TapSkip. Ils fonctionnent dans
  toutes les langues de YouTube par les identifiants, et en français et en anglais par les
  libellés.

## 7. Exigences non fonctionnelles

### Confidentialité et sécurité

- Aucune télémétrie, aucune publicité, aucun traceur, aucun compte.
- Le service lit le contenu des seules fenêtres de YouTube et ne garde rien de ce contenu : ni
  titre de vidéo, ni chaîne, ni texte affiché. Seuls les compteurs de F7 sont enregistrés.
- Pour savoir si YouTube est encore au premier plan, le service lit aussi le nom des autres
  applis affichées, jamais leur contenu.
- Aucune donnée de l'écran dans les journaux, même en mode debug.
- Exception réservée à la version debug, destinée aux contributeurs : une capture volontaire de
  l'écran de YouTube peut être enregistrée pour créer un cas de test. Les textes qui ne sont pas
  des repères connus sont remplacés avant l'enregistrement. Cette fonction n'existe pas dans la
  version publiée.
- Seules connexions réseau : F6 et F8, vers GitHub. Elles révèlent l'adresse IP à GitHub : le dire
  dans le README et dans le tutoriel.
- Permissions : accès à Internet, notifications, service d'accessibilité, et celles qu'exigent
  les vérifications quotidiennes (état du réseau, relance après redémarrage du téléphone). Rien
  d'autre ; la liste exacte est dans la conception technique et vérifiée automatiquement.

### Performance

- Appui dans la plage de délai réglée, à ±100 ms près.
- Traitement d'un événement d'accessibilité en moins de 5 ms en moyenne ; lecture de l'écran
  limitée et uniquement quand YouTube est au premier plan.
- Impact batterie négligeable : aucun travail en tâche de fond hors YouTube, hormis les deux
  vérifications quotidiennes.

### Compatibilité

- Android **13** minimum, dernière version stable visée.
- Versions de YouTube : les deux dernières versions majeures au moment d'une release, testées.

### Interface et accessibilité

- Interface Material You : couleurs dynamiques, thème clair et sombre selon le système.
- L'écran de réglages est lui-même accessible : libellés TalkBack, contraste, tailles de police
  système.
- TapSkip ne gêne pas TalkBack ni les autres services d'accessibilité.

## 8. Contraintes de réalisation

- Toute la logique de décision est testable automatiquement, sans téléphone.
- La compilation est reproductible : la même sur le poste d'un contributeur et sur la CI.
- La clé de signature des APK n'est jamais dans le dépôt.
- Toute dépendance ajoutée se propose avant d'être installée.

Le détail est dans [TECHNICAL-fr_FR.md](TECHNICAL-fr_FR.md).

## 9. Tests

- **Unitaires :** correspondance des repères, enchaînement des états (publicité désactivable, non
  désactivable, enchaînement de deux publicités, sortie de YouTube pendant une publicité, service
  tué pendant une coupure), tirage du délai (bornes, distribution), validation du fichier de
  repères (valide, invalide, trop gros, version inférieure).
- **Non-régression :** écrans réels de YouTube capturés (anonymisés), un par version de YouTube et
  par cas ; chaque bug corrigé ajoute le sien.
- **Sur appareil :** démarrage du service, geste simulé sur un écran de test, tuile.
- **Manuel avant release :** liste de contrôle sur un vrai téléphone avec la dernière version de
  YouTube.

## 10. Distribution et licence

- Code sur GitHub dans le dépôt [TapSkip/tapskip](https://github.com/TapSkip/tapskip), licence
  **GPLv3**.
- APK signés dans les releases GitHub, avec notes de version.
- README (anglais) et README-fr_FR : rôle, limites, installation, paramètres restreints,
  confidentialité, contribution aux repères.
- Nom et icône sans la marque ni le logo YouTube. Le README précise que TapSkip n'est pas affilié à
  Google.

## 11. Mesure du succès

Pas de télémétrie, donc mesures indirectes :

- Plus de 95 % des publicités désactivables ignorées sur la liste de contrôle manuelle.
- Délai entre un changement d'interface de YouTube et la mise à jour des repères : moins de
  7 jours.
- Issues GitHub « ne fonctionne plus » fermées en moins de 7 jours.

## 12. Risques

| Risque | Effet | Parade |
| --- | --- | --- |
| YouTube change ses identifiants ou libellés | Plus aucune publicité ignorée | Repères distants (F6), cas de test réels, plusieurs repères par élément |
| YouTube passe aux publicités insérées côté serveur | Détection plus difficile | Détection par plusieurs signaux (badge, compte à rebours) |
| Android restreint davantage l'accessibilité des APK installés à la main | Activation plus difficile | Tutoriel mis à jour à chaque version d'Android |
| Play Protect signale l'application | Utilisateurs inquiets | Code ouvert, explication dans le README |
| Demande de retrait de Google | Dépôt retiré | Pas de marque YouTube, aucun code de Google, aucune modification de YouTube |
| Son laissé coupé après un plantage | Mauvaise expérience | État persistant, rétablissement au redémarrage (F3) |
