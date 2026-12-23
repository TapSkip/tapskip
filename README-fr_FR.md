# TapSkip

[English version](README.md)

TapSkip touche automatiquement le bouton « Ignorer » des publicités dans l'application YouTube
officielle pour Android, et coupe le son des publicités pendant qu'elles passent. Vous gardez
l'application officielle, votre compte Google et ses mises à jour.

> **Statut :** premières versions. TapSkip n'a encore été testé que sur peu de versions de YouTube
> et de téléphones : si quelque chose ne marche pas,
> [signalez-le](https://github.com/TapSkip/tapskip/issues).

## Ce que fait TapSkip

- Dès que le bouton « Ignorer » apparaît, TapSkip le touche après un court délai aléatoire, comme
  le ferait une personne.
- Pendant chaque publicité, TapSkip coupe le son, puis le rétablit à la reprise de la vidéo.
- Une tuile des réglages rapides met TapSkip en pause ou le réactive d'un appui.
- Les repères (ce qui permet à TapSkip de reconnaître l'écran de YouTube) sont mis à jour depuis
  ce dépôt : TapSkip continue de fonctionner quand YouTube change, sans nouvelle version.

## Ce que TapSkip ne fait pas

- Il ne bloque pas les publicités : elles se chargent toujours, et vous les voyez jusqu'à
  l'apparition du bouton « Ignorer ».
- Il ne fonctionne pas en image dans l'image, où YouTube n'affiche pas de bouton « Ignorer ».
- Il ne couvre pas YouTube Music, YouTube Kids ni YouTube dans un navigateur.
- Il ne modifie pas YouTube, n'intercepte aucun trafic et ne demande pas le root.
- Il n'est pas sur le Play Store : Google n'autorise pas cet usage des services d'accessibilité.

## Prérequis

- Android 13 ou plus récent.
- L'application YouTube officielle.

## Installation

1. Téléchargez l'APK depuis la
   [dernière version](https://github.com/TapSkip/tapskip/releases/latest) et installez-le.
2. Ouvrez TapSkip et suivez le tutoriel. Android 13 et plus bloque les services d'accessibilité
   des applis installées hors du Play Store : il faudra les autoriser dans
   Paramètres → Applications → TapSkip → menu ⋮ → **Autoriser les paramètres restreints**.
3. Activez le service TapSkip dans Paramètres → Accessibilité.

Play Protect peut afficher un avertissement, car TapSkip utilise un service d'accessibilité. Le
code source est ouvert : vous pouvez vérifier ce qu'il fait.

## Confidentialité

- Aucun compte, aucune télémétrie, aucune publicité, aucun traceur.
- TapSkip lit l'écran de YouTube pour trouver le bouton « Ignorer » et le badge de publicité. Il
  n'en garde rien : ni titre de vidéo, ni chaîne, ni texte affiché. Seuls des compteurs
  (publicités ignorées, temps gagné) sont enregistrés, sur votre téléphone.
- Pour savoir si YouTube est encore au premier plan, TapSkip lit aussi le nom des autres applis
  affichées, jamais leur contenu.
- TapSkip ne se connecte qu'à GitHub, au plus deux fois par jour : une fois pour récupérer les
  repères à jour, une fois pour vérifier s'il existe une nouvelle version. Ces connexions révèlent
  votre adresse IP à GitHub. Vous pouvez les désactiver dans les réglages (« Connexions réseau »).

## Contribuer

YouTube change régulièrement son interface. Le moyen le plus rapide d'aider est de signaler ce qui
ne fonctionne plus et de corriger les repères. Voir [CONTRIBUTING-fr_FR.md](CONTRIBUTING-fr_FR.md).

Documentation :

- [Exigences produit](docs/PRD-fr_FR.md)
- [Conception technique](docs/TECHNICAL-fr_FR.md)

## Licence

[GPLv3](LICENSE-fr_FR.md).

TapSkip est un projet indépendant. Il n'est ni affilié à Google ou YouTube, ni approuvé ou
sponsorisé par eux. YouTube est une marque de Google LLC.
