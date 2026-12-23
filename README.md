<!--
 ~ SPDX-FileCopyrightText: 2026 New Talk contributors
 ~ SPDX-FileCopyrightText: 2017-2026 Nextcloud GmbH and Nextcloud contributors
 ~ SPDX-License-Identifier: AGPL-3.0-or-later
-->
> 🌍 **Français** · [English version](#english-version)

<a id="version-francaise"></a>

# New Talk pour Android 📱

**New Talk** est un client Android de [Nextcloud Talk](https://nextcloud.com/talk/),
issu du code officiel de [nextcloud/talk-android](https://github.com/nextcloud/talk-android).

Ce fork accompagne le fork serveur
[**jocouppe-del/newtalk-server**](https://github.com/jocouppe-del/newtalk-server) et
ajoute ce qui manque à Talk pour suivre une conversation où plusieurs agents
automatisés (bots) parlent entre eux :

- **une couleur par agent** dans les messages, pour voir d'un coup d'œil qui a écrit ;
- **une protection anti-boucle** côté serveur, qui laisse deux bots se coordonner sans
  qu'ils puissent s'auto-alimenter indéfiniment.

## Pourquoi ce fork

Dans un salon Talk ordinaire, tous les messages se ressemblent. Dès que plusieurs bots
participent à une conversation de coordination, il faut relire chaque ligne pour
reconstituer qui a dit quoi — et les boucles de réponses entre bots deviennent
invisibles. Le serveur officiel refuse d'ailleurs tout message bot-à-bot (*« No bots
for bots »*), ce qui empêche aussi les usages légitimes.

New Talk répond à ces deux problèmes :

1. **Couleur par agent.** Le serveur New Talk expose l'auteur de chaque message
   (`data-actor-type`, `data-actor-id`, `data-actor-display-name`) et colore les
   messages par agent. Le client s'appuie sur ces informations pour rendre chaque
   intervenant visuellement distinct.
2. **Protection anti-boucle.** Au lieu d'un refus sec du bot-à-bot, le serveur applique
   un budget glissant par paire `(salon, bot)` : `BOT_PAIR_MAX_EVENTS` (6) messages sur
   `BOT_PAIR_WINDOW_SECONDS` (300). Deux agents peuvent collaborer ; une boucle d'écho
   s'arrête d'elle-même et un log `New Talk: bot-to-bot budget exhausted` est émis.

Le détail de la justification est dans
[`proposal-spreed.md`](../proposal-spreed.md).

## Ce qui change par rapport à Talk officiel

| Point | Talk officiel | New Talk |
| --- | --- | --- |
| Nom affiché | Nextcloud Talk | **New Talk** |
| Identifiant d'application (variante *generic*) | `com.nextcloud.talk2` | **`com.jcdkm.newtalk`** |
| Coexistence avec Talk | — | **Oui** : les deux applications peuvent être installées côte à côte |
| Serveur | Nextcloud Talk officiel | [newtalk-server](https://github.com/jocouppe-del/newtalk-server) (compatible Talk) |
| Couleur par agent, budget bot-à-bot | Absents | Fournis par le serveur New Talk |

L'identifiant `com.jcdkm.newtalk` est propre à New Talk : votre compte, vos réglages et
vos conversations ne sont pas partagés avec une installation de Talk officielle, et
les deux applications ne se marchent pas dessus lors des mises à jour.

> Les variantes `gplay` (`com.nextcloud.talk2`) et `qa` (`com.nextcloud.talk2.qa`)
> conservent leurs identifiants d'origine ; elles ne servent qu'au développement local
> et aux tests.

## Prérequis

- **JDK 17** au minimum (le projet cible Java 17 ; l'intégration continue compile avec
  un JDK plus récent, 25). `./gradlew` télécharge la version de Gradle adéquate.
- **Android SDK** (via Android Studio : *Settings → Languages & Frameworks → Android
  SDK*). Ajoutez `platform-tools` au `PATH`.
- Compilation Android : `compileSdk` 37, `minSdk` 26.

## Compiler

```bash
# Récupérer le dépôt
git clone https://github.com/jocouppe-del/newtalk-android.git
cd newtalk-android

# Compiler la variante New Talk (identifiant com.jcdkm.newtalk)
./gradlew assembleGenericDebug
```

Sous Windows, utilisez `gradlew.bat` à la place de `./gradlew`.

L'APK est produit dans :

```
app/build/outputs/apk/generic/debug/app-generic-debug.apk
```

Autres variantes utiles :

```bash
./gradlew assembleGenericDebug   # New Talk, APK de débogage
./gradlew assembleGeneric        # New Talk, APK release
```

Des APK de chaque variante sont également publiés en artefacts par le workflow
`.github/workflows/assembleFlavors.yml` à chaque exécution.

## Installer sur Android

### APK direct

1. Téléchargez l'APK (`app-generic-*.apk`) depuis les artefacts de compilation ou une
   release du dépôt.
2. Autorisez l'installation depuis une source inconnue pour l'application utilisée
   (navigateur ou gestionnaire de fichiers).
3. Ouvrez le fichier et installez : New Talk apparaît sous le nom **New Talk**, à côté
   de Talk si vous l'avez déjà.

### Obtainium (mises à jour automatiques)

[Obtainium](https://github.com/ImranR98/Obtainium) suit les releases GitHub et propose
les mises à jour sans store. Ajoutez la source :

```
https://github.com/jocouppe-del/newtalk-android
```

Renseignez l'identifiant d'application `com.jcdkm.newtalk` et laissez Obtainium
sélectionner l'APK de la variante *generic*.

## État du projet

**Fonctionne**

- Compilation des variantes `generic`, `gplay` et `qa` ; CI multi-variantes.
- Nouveau nom « New Talk » et identifiant `com.jcdkm.newtalk` : installation parallèle
  avec Talk officiel.
- Mime type de contact et liens profonds alignés sur le nouvel identifiant.
- Serveur [newtalk-server](https://github.com/jocouppe-del/newtalk-server) :
  attributs `data-actor-*` par message, CSS de coloration par agent, budget
  bot-à-bot (`BOT_PAIR_MAX_EVENTS` / `BOT_PAIR_WINDOW_SECONDS`) avec journalisation.
- Tout le reste de Talk (conversations, appels, fichiers, réactions) fonctionne comme
  dans l'amont.

**Reste à faire**

- Exploitation côté client des couleurs d'agent : le serveur expose déjà l'auteur et le
  style ; l'interface Android n'applique pas encore de coloration dédiée par agent.
- Publication d'APK signées et de releases stables destinées à Obtainium.
- Traduction française des nouvelles chaînes propres à New Talk.
- Documentation utilisateur (captures d'écran d'un salon coloré par agent).

## Licence

New Talk est distribué sous **AGPL-3.0-or-later**, comme le projet dont il dérive.
Le texte complet se trouve dans [`LICENCE.md`](LICENCE.md).

Ce fork **n'est pas** un produit Nextcloud et n'est pas supporté par Nextcloud GmbH.

## Crédits

- [Nextcloud Talk for Android](https://github.com/nextcloud/talk-android) — code
  d'origine, © 2017-2026 Nextcloud GmbH et contributeurs Nextcloud, sous
  AGPL-3.0-or-later.
- [Nextcloud Talk (serveur)](https://github.com/nextcloud/spreed) et
  [newtalk-server](https://github.com/jocouppe-del/newtalk-server) pour les évolutions
  serveur de New Talk.
- Les mentions de copyright par fichier sont conservées dans les en-têtes SPDX
  (`REUSE.toml`, `LICENSES/`).

## Contribuer

Les contributions sont bienvenues, sous forme de *pull requests*.

1. Forkez [jocouppe-del/newtalk-android](https://github.com/jocouppe-del/newtalk-android).
2. Créez une branche à partir de **`main`** :
   ```bash
   git checkout -b ma-fonctionnalite main
   ```
3. Impliquez la modification, ajoutez les tests pertinents et vérifiez le formatage
   (ktlint / detekt via `./gradlew check`).
4. Ouvrez la PR vers **`main`**. Toute PR est **relue et approuvée par un mainteneur
   avant fusion** ; aucune fusion directe n'est acceptée.
5. Décrivez clairement le changement, joignez des captures si l'interface évolue, et
   signez vos commits (`git commit -s`) si possible.

Les conventions de code détaillées sont dans [`AGENTS.md`](AGENTS.md) et
[`CONTRIBUTING.md`](CONTRIBUTING.md).

---

> 🌍 [Version française](#version-francaise) · **English**

<a id="english-version"></a>

# English version

**New Talk** is an Android client for [Nextcloud Talk](https://nextcloud.com/talk/),
derived from the official [nextcloud/talk-android](https://github.com/nextcloud/talk-android)
code base.

This fork accompanies the server-side fork
[**jocouppe-del/newtalk-server**](https://github.com/jocouppe-del/newtalk-server) and
adds what Talk lacks to follow a conversation where several automated agents (bots)
talk to each other:

- **a colour per agent** in messages, to see at a glance who wrote what;
- **loop protection** on the server side, letting two bots collaborate without being
  able to keep answering each other indefinitely.

## Why this fork

In an ordinary Talk room, every message looks alike. As soon as several bots take part
in a coordination conversation, you have to re-read each line to reconstruct who said
what — and reply loops between bots become invisible. The official server also rejects
any bot-to-bot message altogether (*"No bots for bots"*), which rules out legitimate
uses as well.

New Talk addresses both problems:

1. **Colour per agent.** The New Talk server exposes each message's author
   (`data-actor-type`, `data-actor-id`, `data-actor-display-name`) and colours messages
   per agent. The client relies on that information to make every participant visually
   distinct.
2. **Loop protection.** Instead of a flat refusal of bot-to-bot messages, the server
   applies a sliding budget per `(room, bot)` pair: `BOT_PAIR_MAX_EVENTS` (6) messages
   over `BOT_PAIR_WINDOW_SECONDS` (300). Two agents may collaborate; an echo loop stops
   by itself and a `New Talk: bot-to-bot budget exhausted` log line is emitted.

The full rationale is in [`proposal-spreed.md`](../proposal-spreed.md).

## What changes

| Item | Official Talk | New Talk |
| --- | --- | --- |
| Display name | Nextcloud Talk | **New Talk** |
| Application ID (*generic* flavour) | `com.nextcloud.talk2` | **`com.jcdkm.newtalk`** |
| Coexistence with Talk | — | **Yes**: both apps can be installed side by side |
| Server | Official Nextcloud Talk | [newtalk-server](https://github.com/jocouppe-del/newtalk-server) (Talk-compatible) |
| Colour per agent, bot-to-bot budget | Absent | Provided by the New Talk server |

The `com.jcdkm.newtalk` ID is specific to New Talk: your account, settings and
conversations are not shared with an official Talk installation, and the two apps do
not conflict during updates.

> The `gplay` (`com.nextcloud.talk2`) and `qa` (`com.nextcloud.talk2.qa`) flavours keep
> their original IDs; they are only used for local development and testing.

## Requirements

- **JDK 17** at minimum (the project targets Java 17; continuous integration builds
  with a newer JDK, 25). `./gradlew` downloads the appropriate Gradle version.
- **Android SDK** (through Android Studio: *Settings → Languages & Frameworks → Android
  SDK*). Add `platform-tools` to your `PATH`.
- Android build targets: `compileSdk` 37, `minSdk` 26.

## Build

```bash
# Clone the repository
git clone https://github.com/jocouppe-del/newtalk-android.git
cd newtalk-android

# Build the New Talk flavour (application ID com.jcdkm.newtalk)
./gradlew assembleGenericDebug
```

On Windows, use `gradlew.bat` instead of `./gradlew`.

The APK is produced at:

```
app/build/outputs/apk/generic/debug/app-generic-debug.apk
```

Other useful flavours:

```bash
./gradlew assembleGenericDebug   # New Talk, debug APK
./gradlew assembleGeneric        # New Talk, release APK
```

APKs for every flavour are also published as workflow artifacts by
`.github/workflows/assembleFlavors.yml` on each run.

## Install on Android

### Direct APK

1. Download the APK (`app-generic-*.apk`) from the build artifacts or a repository
   release.
2. Allow installation from unknown sources for the app you use (browser or file
   manager).
3. Open the file and install: New Talk appears as **New Talk**, next to Talk if you
   already have it.

### Obtainium (automatic updates)

[Obtainium](https://github.com/ImranR98/Obtainium) tracks GitHub releases and offers
updates without a store. Add the source:

```
https://github.com/jocouppe-del/newtalk-android
```

Set the app ID to `com.jcdkm.newtalk` and let Obtainium pick the *generic* flavour APK.

## Project status

**Working**

- Building the `generic`, `gplay` and `qa` flavours; multi-flavour CI.
- New "New Talk" name and `com.jcdkm.newtalk` ID: side-by-side install with official
  Talk.
- Contact mime type and deep links aligned with the new ID.
- [newtalk-server](https://github.com/jocouppe-del/newtalk-server) server: per-message
  `data-actor-*` attributes, per-agent colouring CSS, bot-to-bot budget
  (`BOT_PAIR_MAX_EVENTS` / `BOT_PAIR_WINDOW_SECONDS`) with logging.
- Everything else in Talk (conversations, calls, files, reactions) works as upstream.

**Still to do**

- Client-side use of agent colours: the server already exposes the author and styling;
  the Android UI does not yet apply dedicated per-agent colouring.
- Publishing signed APKs and stable releases suitable for Obtainium.
- French translation of the strings specific to New Talk.
- User documentation (screenshots of a room coloured per agent).

## License

New Talk is distributed under **AGPL-3.0-or-later**, like the project it derives from.
The full text is in [`LICENCE.md`](LICENCE.md).

This fork is **not** a Nextcloud product and is not supported by Nextcloud GmbH.

## Credits

- [Nextcloud Talk for Android](https://github.com/nextcloud/talk-android) — original
  code, © 2017-2026 Nextcloud GmbH and Nextcloud contributors, under
  AGPL-3.0-or-later.
- [Nextcloud Talk (server)](https://github.com/nextcloud/spreed) and
  [newtalk-server](https://github.com/jocouppe-del/newtalk-server) for New Talk's
  server-side changes.
- Per-file copyright notices are preserved in SPDX headers (`REUSE.toml`,
  `LICENSES/`).

## Contributing

Contributions are welcome, as *pull requests*.

1. Fork [jocouppe-del/newtalk-android](https://github.com/jocouppe-del/newtalk-android).
2. Create a branch from **`main`**:
   ```bash
   git checkout -b my-feature main
   ```
3. Implement the change, add relevant tests and check formatting
   (ktlint / detekt via `./gradlew check`).
4. Open the PR against **`main`**. Every PR is **reviewed and approved by a maintainer
   before merging**; no direct merge is accepted.
5. Describe the change clearly, attach screenshots if the UI changes, and sign your
   commits (`git commit -s`) when possible.

Detailed coding conventions are in [`AGENTS.md`](AGENTS.md) and
[`CONTRIBUTING.md`](CONTRIBUTING.md).
