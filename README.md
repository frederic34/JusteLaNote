# Juste La Note

[![Android CI](https://github.com/frederic34/JusteLaNote/actions/workflows/android.yml/badge.svg)](https://github.com/frederic34/JusteLaNote/actions/workflows/android.yml) [![Dernière version](https://img.shields.io/github/v/release/frederic34/JusteLaNote)](https://github.com/frederic34/JusteLaNote/releases/latest) [![Android](https://img.shields.io/badge/Android-minSdk%2024-3DDC84?logo=android&logoColor=white)](https://developer.android.com) [![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org) [![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose) [![Licence : GPL v3](https://img.shields.io/badge/Licence-GPLv3-blue.svg)](LICENSE)

Application Android d'**entraînement à la justesse vocale** et d'**accordage d'instrument**.
On choisit une note sur un clavier de piano, on l'écoute (diapason ou instrument
réel), on la chante, et l'app mesure l'écart en cents. Un mode accordeur analyse
la hauteur en temps réel avec un vu-mètre analogique.

<p align="center">
  <img src="docs/screenshots/entrainement.png" width="280" alt="Écran d'entraînement"/>
  &nbsp;&nbsp;&nbsp;
  <img src="docs/screenshots/accordeur.png" width="280" alt="Mode accordeur"/>
</p>
<p align="center">
  <img src="docs/screenshots/paysage.png" width="560" alt="Mise en page paysage"/>
</p>

## Téléchargement

Les versions publiées sont sur la **[page des releases](https://github.com/frederic34/JusteLaNote/releases/latest)** :

- **`app-release.apk`** — à installer directement sur un appareil Android (activer « sources inconnues »).
- **`app-release.aab`** — bundle destiné au Google Play Store.

L'APK est signé. N'étant pas distribué via le Play Store, Android peut afficher un avertissement à l'installation — c'est normal.

## Fonctionnalités

- **Clavier de piano** (Do2–Do6) pour choisir et écouter la note cible, **polyphonique** : taper plusieurs touches les fait sonner ensemble.
- **Instruments** : diapason (sinus pur) plus des timbres réels — piano, orgue, flûte, violon, guitare. Joués par des **échantillons VSCO 2** (CC0) lorsqu'ils sont présents dans `assets/samples/`, sinon par le **synthétiseur General MIDI intégré** d'Android. Boutons-icônes dédiés.
- **Lecture de mélodie** : un morceau de démonstration (« Au clair de la lune », chargé depuis un fichier **MusicXML**) se joue sur le clavier avec surlignage des touches au fil des notes.
- **Test vocal** : enregistre 3 s au micro, détecte la hauteur (algorithme **YIN**) et affiche le verdict. La comparaison **ignore l'octave** (chanter le bon nom de note dans sa propre tessiture est compté juste — pratique pour les voix graves), avec l'octave réelle indiquée et des **conseils vocaux** (« Soulevez le palais » / « Abaissez le larynx »).
- **Mode accordeur** : analyse en temps réel, note la plus proche, écart en cents (aiguille lissée) et **vu-mètre analogique vintage**. Détecte jusqu'aux cordes graves (~31 Hz, basse 5 cordes).
- **Solfège pour choristes** : choix du pupitre (soprano/alto en clé de sol, ténor en clé de sol 8, basse en clé de fa).
  - *Lecture* : nommer un maximum de notes en 60 s, avec 4 niveaux (dans la portée, puis 1 à 3 lignes supplémentaires) débloqués à 85 % de réussite. Les notes souvent ratées reviennent plus souvent, et le bilan les montre sur la portée.
  - *Chant* : 10 notes lues dans sa tessiture, validées au micro quand on tient la note juste (±40 cents, octave ignorée).
- **Thème clair/sombre** (suit le système, bascule manuelle) et **mise en page adaptative** portrait/paysage.

## Construire et lancer

Projet Gradle standard (le SDK Android est lu depuis `local.properties`, non versionné) :

```bash
./gradlew assembleDebug      # construire l'APK de debug
./gradlew installDebug       # installer sur l'appareil/émulateur connecté
./gradlew testDebugUnitTest  # tests unitaires JVM
./gradlew lint               # analyse statique Android
```

Lancer un test précis :

```bash
./gradlew :app:testDebugUnitTest --tests "com.justelanote.app.PitchDetectorTest"
```

L'app demande la permission **micro** (`RECORD_AUDIO`) au premier enregistrement / à l'ouverture de l'accordeur.

## Architecture

Tout est dans le package `com.justelanote.app`. Pas de DI ni de ViewModel : l'état de l'UI est porté par les composables (`remember` / `mutableStateOf`). Le traitement audio est du **DSP Kotlin pur**, sans bibliothèque audio tierce.

| Fichier | Rôle |
| --- | --- |
| `MainActivity.kt` | Activité unique, navigation entraînement ↔ accordeur ↔ solfège, écran `PitchTrainerScreen`, thème, permission micro |
| `PianoKeyboard.kt` | Clavier de piano scrollable (touches blanches/noires, surlignage des notes en cours) |
| `NotePlayer.kt` | Lecture **polyphonique** : échantillons VSCO 2 si disponibles, sinon synthé MIDI (`MediaPlayer`), sinon sinus (`AudioTrack`) pour le diapason |
| `SampledNotePlayer.kt` | Sampler : lit des échantillons **OGG/WAV** depuis `assets/samples/` et les **transpose** par rééchantillonnage à la hauteur cible (OGG décodé via `MediaCodec`, WAV décodé en interne) |
| `MidiBuilder.kt` | Génère en mémoire un fichier MIDI (SMF) jouant une note avec un programme General MIDI |
| `Instrument.kt` | Définition des instruments (programme GM + dossier d'échantillons + icône) |
| `NoteLibrary.kt` | Tables de notes (tempérament égal, La=440), note la plus proche, calcul des cents et du décalage d'octave |
| `PitchDetector.kt` | Détection de hauteur **YIN** (CMNDF + interpolation parabolique), médiane sur fenêtres glissantes |
| `AudioRecorderHelper.kt` | Enregistrement micro ponctuel (test vocal de 3 s) |
| `TunerEngine.kt` | Analyse micro **en continu** pour l'accordeur (fréquence + niveau d'entrée) |
| `Staff.kt` | Portée dessinée au `Canvas` avec les glyphes SMuFL de **Bravura** (clés, rondes, lignes supplémentaires) ; degrés diatoniques, clés et pupitres |
| `SolfegeProgress.kt` | Niveaux et statistiques par note (`SharedPreferences`), tirage pondéré par le taux d'erreur |
| `SolfegeScreen.kt` | Module solfège : menu, jeu de lecture chronométré, jeu de chant validé par `TunerEngine`, bilan |
| `TunerScreen.kt` | UI de l'accordeur : note, jauge de cents lissée, vu-mètre vintage dessiné au `Canvas` |

Les notes sont en tempérament égal et coïncident avec les numéros MIDI : jouer un instrument revient donc à jouer la note MIDI correspondante, et la justesse de référence est exacte.

## Tests

Tests unitaires JVM (sans appareil) :

- `NoteLibraryTest` — comparaison octave-agnostique et décalage d'octave.
- `SolfegeTest` — placement des notes selon les clés, clé de ténor, niveaux, tirage pondéré.
- `PitchDetectorTest` — détection de sinusoïdes synthétiques, des graves (Si0 ~31 Hz, Mi1) aux aigus.

## Pile technique

Kotlin · Jetpack Compose (Material 3) · AGP 9.2.1 · Kotlin 2.2.10 · `compileSdk` 36 · `minSdk` 24. Synthèse audio via `AudioTrack` / `MediaPlayer` (synthé Sonivox intégré), décodage des échantillons OGG via `MediaExtractor` / `MediaCodec`, captation via `AudioRecord`.

## Licence

Distribué sous licence **GNU General Public License v3.0** — voir le fichier [LICENSE](LICENSE).
Vous pouvez l'utiliser, l'étudier, le modifier et le redistribuer, à condition que les
versions dérivées restent sous la même licence (copyleft).

### Crédits

Les échantillons d'instruments (`app/src/main/assets/samples/`) proviennent de
[VSCO 2 Community Edition](https://versilian-studios.com/vsco-community/) — Versilian Studios LLC,
sous licence [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/) (domaine public).

La police musicale [Bravura](https://github.com/steinbergmedia/bravura) (`app/src/main/res/font/bravura.otf`)
est © Steinberg Media Technologies GmbH, sous licence [SIL Open Font License 1.1](app/src/main/assets/licenses/Bravura-OFL.txt).

© 2026 Frédéric France
