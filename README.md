<p align="center"><img src="docs/icon.png" width="112" alt=""></p>

# FFPR Recomp Steam

**English** · [Español](README.es.md)

A **fork by catmona** of [FFPR Recomp](https://github.com/ElKiro1311/ffpr-recompiled) by ElKiro1311, which plays the six Final Fantasy
Pixel Remasters on Android. **This is not the official app**, and its author is not responsible for this version. The port itself, and
most of what makes the games run, is his work. This fork adds:

- **A guide on the second screen, for all six games**: what you can still find where you are, a warning before it is lost for good, and
  hints when you are stuck. It keeps quiet about what you have not met yet. (The original has the guide for *Final Fantasy I*, also from
  this fork; the others are being offered to it.)
- **Steam sign-in, if you want it**: what you earn, and your hours, count on your own Steam account.
- **Copies of your saves** that the app makes by itself, with a way back, and a save when you leave the app.
- **Extras, each with its own switch**: fast-forward, a quick save, packs made for Magicite, running on the world map, no logos, marks on
  what you can open or read, words you have already tried, battles that wait, and other colours, buttons and portraits.
- **Another start screen**, drawn as a sea chart, with pages for the options, the achievements, the saves and Steam.
- **A little more on the second screen**: more movement on it, a map that fills its window, what the bestiary knows of the enemies in a
  battle, and the notice in the corner also says when a last chance begins.

The guide, Steam, the copies of the saves and the extras are off until you turn them on. Without a sign-in to Steam the app never connects to the internet.

It installs next to the original as **FFPR Recomp Steam**, with games and saves of its own. To bring your saves over, use **Copy saves to
a folder** in the original and **Saves**, **Bring saves** here, with that folder. You need your own copy of each game.

## Steam (optional)

**Steam**, next to **Achievements** on the start screen, connects the app to your Steam account, with a QR code for the Steam app or with your name,
password and Steam Guard.

- **It is not Valve's client.** It is a small connection written for this app. Steam's terms do not cover it, and Valve has not approved
  it: using it is your choice and your risk.
- **Your password is never kept.** It goes to Steam and nowhere else. The app keeps the name of the account, and a token that is encrypted
  with a key of the device. They are not in backups, in **Copy saves**, in the saved log or in RecompLauncher's saves.
- **To leave**: **Sign out** deletes both. To be sure, also remove the device in Steam, under
  [your authorised devices](https://store.steampowered.com/account/authorizeddevices). It is called *FFPR Recomp Steam* and the model of yours.
- **What you earn by playing goes to Steam.** What you had before, or comes with a save that you load, waits for your answer in the list of
  games: *Send N achievements to Steam?* The answer is for those, and another save asks again. If you say no, you can still earn them:
  a new game that gets there sends them. Steam does not take an achievement back, so nothing goes without one or the other.
- The app only adds; it takes nothing away, and it sends nothing for a game that the account does not have.
- What Steam already has shows as earned in **Achievements** and in the guide while you are signed in. The monsters, and in I to III the
  gil, go on from the number that Steam has.
- While a game is in front, Steam counts your hours. If your account is playing on another device, the app leaves it alone.
- Without a connection you play as always, and what you earn waits on the device.

## The guide (optional)

On a console with two screens, turn on **Second screen** and then **Guide**, under it. It covers *Final Fantasy I* to *VI*, follows the
game by itself, and uses no network.

Four tiles stay at the left, and the one that you touch opens beside them:

- **Before you go on**: what would be lost for good if you went on now, with where it is, also when it is in another place. If nothing would be lost,
  it says that. A touch on a line tells more, and what it would cost to miss it.
- **Behind you**: the places where you have been and what is left there, those that have just opened up first, and the fewest places where the enemies
  live that you have never beaten. The chests and hidden things of a place can be shown on the map.
- **Achievements**: how far you are, which one is closest, and for those that the game does not explain, how to get them, if you ask.
- **Stuck?**: a nudge first, and the answer only if you ask again. Side trips have theirs too, where they can be done.
- **It moves with you**: a chest that you open becomes a dot, the gate comes down when a last chance is near, and a goal that you reach gets its
  moment. If Android's animations are off, nothing moves.
- **A look for each game**: a season, a light and a sea of its own, with its own chests, coins and owl. It says nothing about the story.
- **No spoilers**: it names nothing that you have not met, unless you ask for it. Three levels say how much it shows: **Counts only**,
  **Hints** and **Everything**.

It was checked against the games' own data in many thousands of moments of their stories, but nobody has played all six from start to finish
with it yet. If it says something wrong, please [tell me](https://github.com/catmona/ffpr-recompiled/issues).

## Extras (optional)

**Options**, **Extras**. Each has its own switch, and counts from the next start of a game.

- **Fast-forward**: while you hold a button, or on and off with a tap, at the speed that you choose, up to 5x. If you gave it RT, the
  game's own use of RT is still there: Select and RT opens the Pause Menu. In battle the enemies are
  faster too. It stays out of menus, minigames and whatever has a time limit. With **Walking speed** on in *Final Fantasy I* it goes less
  far outside of battles, so that no step is skipped.
- **Quick save**: save and load with two buttons, wherever the game would open its menu, on foot. There is one for each game. It never
  touches the game's own saves. **Copy saves** does not take it along.
- **Safe saves**: the app copies the saves of a game when you open it, before the game runs, and when you switch to another app or the
  device goes to sleep, if something has changed. After you quit in the game's own menu, the copy is made the next time you open it. The
  last 10 copies stay, and before them one for each of 10 days: usually less than half a megabyte each. **Older saves**, on the page
  **Saves**, puts one back and copies the saves of now first. RecompLauncher does not see the copies, and uninstalling the app deletes
  them too. With less than 64 MB free, no copy is made and there is no going back.
- **Save when you leave**, under **Safe saves**: the games save by themselves only when a map opens. With this on, the app also makes a save
  when you go to another app or the device goes to sleep, on foot and where the game's menu opens. If Android closes the game, the app asks
  the next time whether you want to go on from there. Only then does it take the place of the game's autosave, once your saves are copied.
  If there was no save when you left, it says so.
- **Touch**: what you touch on the second screen answers with a vibration, or with a sound and a vibration, and so do a goal you reach, a
  place where nothing is left and a last chance. The running game plays its own sounds, so nothing is added to the app, and its volume and
  packs that change sounds count here too. It keeps quiet while the game loads, tells a scene or is paused.
- **Filter**: the picture of the game as on an old television (fine lines, softer edges) or an old handheld (a fine grid), as bright as before. The page of the
  extras shows an example. It is over the game only, not over the second screen or the notices. Off, nothing is added.
- **Packs** made for [Magicite](https://github.com/Silvris/Magicite), a mod loader for the PC versions: other colours, pictures and texts.
  They come along when you copy a game that has them, and you choose which ones count. What does not fit your version of the game is left out,
  and the page says why.
- **Marks**: while you hold a button, the game's own mark is on everything that you can open, read or talk to. Hidden passages have a choice
  of their own, because they give something away (*Final Fantasy III* to *VI*; the maps of the first two have none).
- **Words tried (II)**: in *Final Fantasy II*, the words and things that you have already tried with somebody are grey. **Copy saves** does
  not take this along.
- **Battles wait** (*IV* to *VI*): the time of a battle stands still for as long as you choose, from the first command to the target. The games' own
  Wait mode only does that in some of the lists. While you run away, on auto-battle and with a time limit it goes on.
- **Only one map**: the game's small map is away while the second screen shows its map. The game's own button for it brings it back until
  you close the second screen or, in a place, press it again. On the world map it changes the size, as always.
- **Who acts next**: in a battle the top of the second screen says who acts now and who comes next. In *I* to *III* that is known as soon as everybody
  has chosen; in *IV* to *VI* it shows whose turn is ready and how full the gauges of the others are, those of the enemies too.
- **Looks**: another colour for the games' windows and the second screen, our own pictures for the gamepad's buttons, and portraits in the dialogue: whoever of
  your party speaks stands beside the box, with the picture of the game's own menu (*II*, *IV*, *V* and *VI*).
- **Run on the map**: B runs on the world map too.
- **Skip the logos**: a game opens at its title.

## About this fork

- **Problems with this app go to [the fork](https://github.com/catmona/ffpr-recompiled)**, not to the original project.
- [`FORK.md`](FORK.md) says what differs from the original, how it follows its releases, and how to build and test it.
- **Frontends** can start a game directly: activity `org.ffpr.android.PlayActivity`, text extra `play` with the name of the game, such as
  `FINAL FANTASY IV`, or with the path of a file called `FINAL FANTASY IV.ffpr`.
- With [RecompLauncher](https://recomplauncher.com), add this app to its Library by hand: its list only knows the original.
- Not affiliated with Valve, Steam or Square Enix. Most of what the fork adds was written with AI assistance (Anthropic's Claude).
  The licences and the credits are those of the original, below.

---

# The original: FFPR Recomp

What follows is the original's README, changed where this app is different: its names and places, the guide for six games, Steam, and the
options.

An unofficial port of the six **Final Fantasy Pixel Remasters** (the PC versions, from Steam) to **Android**. The app
recompiles the code of each game to ARM64 on the device itself, and does for the game what Windows would do: windows, files,
threads, sound, gamepads, and Direct3D 11 on top of Vulkan. There is no Windows, Wine or Box64 inside.

> **Legal notice.** This is a non-profit fan project, **not affiliated with or endorsed by Square Enix**. *FINAL FANTASY* is
> a trademark of Square Enix, and the games are © Square Enix. Neither this repository nor its releases contain any of
> their files, code, graphics, music or text. To play you need **your own copy** of each game for PC. Don't share your
> installation: the files of the games belong to the games.

## Status

Alpha. All six games work: maps, menus, battles, shops, saves, sound, story scenes and endings. A test program has visited
them place by place, 3,131 places and 1,107 battles, and has started their 4,598 story scenes one by one: 3,657 ran to their end, the
others were cut short or need what comes before them in the story, and none of them closed the game. Nobody has played a whole game
from start to finish yet.

It has been tested on one device, an AYN Thor (Snapdragon 8 Gen 2, Android 13), with the Steam versions of December 2026: 1.2.0,
and 1.2.1 for VI. There the six run at 60 fps in 1080p, and take about 20 seconds to get to the title (V takes 30, because of its
own opening).

What changed in each version: [`CHANGELOG.md`](CHANGELOG.md).

## Playing

You need Android 10 or later, a 64-bit ARM processor and Vulkan 1.1.
Each game has to be version 1.2.0 (1.2.1 for VI): with an older copy the app warns you, and the game closes as it starts.
Only Adreno graphics chips have been seen working: on chips that cannot read the compressed textures of the PC games, such as PowerVR,
the games should now open, using more memory.

1. Install `FFPR-Recomp-VERSION.apk` from the
   [releases of this fork](https://github.com/catmona/ffpr-recompiled/releases). Not the one of the
   [original](https://github.com/ElKiro1311/ffpr-recompiled/releases): that is another app, without what this fork adds.
2. Copy the folder of your PC installation to the device, to a card or to a USB drive: the one that holds
   `FINAL FANTASY….exe` next to its `_Data` folder. Each game takes between 0.4 and 1 GB.
3. Open the app, tap **Add a game** and choose that folder. If you prefer, copy it over USB straight to
   `Android/data/org.ffpr.android.steam/files/games/ANY_NAME/`.
4. Tap the game. The first start takes longer: the app recompiles the code and keeps the result, about 90 MB per game.

One app holds the six games. If you only have one of them, add just that one.

**Shortcuts.** **More**, **Put it on the home screen** puts a game on your home screen: *FF1PR Recomp* to *FF6PR Recomp*, each with
the picture that your own copy carries. A front end can open a game directly too:

```sh
am start -n org.ffpr.android.steam/org.ffpr.android.Launcher --es play "FINAL FANTASY IV"
```

**Saves.** **Bring saves** takes the `Documents\My Games\FINAL FANTASY … PR` folder of your PC, and keeps the saves that
were on the device in a folder next to them. **Copy saves** is the way back. Do that before uninstalling the app:
Android deletes its games and saves with it.

**Cloud saves.** With [RecompLauncher](https://recomplauncher.com) on the same device and this app in its Library, its cloud saves work:
the app has RecompLauncher's save door, which lets RecompLauncher alone (it checks its name and signature) copy the saves of the
six games, and nothing else, while no game is open.

**Achievements.** The app keeps the achievements of the six games on the device, says when you earn one, and lists them with your
progress in **Achievements**. The goals are the game's own. With a save brought from a PC, the ones that the save proves arrive
when you load it or after its next scene. What only Steam counted, the defeated monsters and (in I to III) the gil, starts from
zero, unless you sign in to Steam. Uninstalling the app deletes them, and **Copy saves** does not take them.

**Controls.** Gamepads work, and the games draw the buttons of the one you use. Without a gamepad there is one on the screen, and
the menus can be tapped: the first tap selects and the second one confirms.

**Walking speed.** The games walk at a speed that does not fit 60 images per second, so the background moves in small jerks.
**Options**, **Walking speed** offers **Smooth, a little faster**, **Smooth, slower (75%)** and **Smooth, faster (150%)**, in all six
games; it stays **As in the game** until you change it, and takes effect the next time you open a game. Smooth, the party is a
little faster than in the game (seen on an AYN Thor in *I*: walking 11%, running 4%; in *II* and *III* the speed stays the same). The slower and the faster one change running and the ship too. **Extras**, **Run on the map** is something else: it lets the party run on
the world map, as fast as **Walking speed** says.

**Second screen.** On a device with two screens of its own, such as the AYN Thor, the switch on the start screen turns it on.
The other screen then shows the map of the place with its
doors and shops, your party, the items with what they do, the enemies and their HP in a battle, and the boosts of the game, to
change with a tap. **Hide** closes it until you come back to the game. It is off until you turn it on. A TV or a monitor keeps mirroring the game.
Under **Boosts**, **What to show of the enemies** can be set to **Bestiary**: a battle then also shows weaknesses, resistances, and what can be
stolen or dropped, but only of the kinds of enemies that you have beaten before. What you have already stolen in this battle is marked, in the games that keep it. It is off until you choose it.

**Guide.** With **Second screen** on, the **Guide** switch under it adds a guide to the other screen, for the six games. It says what
you would lose for good before you go on. It counts the chests and the hidden things that are left, and shows them on the map if you ask. When you are stuck it gives a nudge first, and the answer only if you ask again. It also remembers what you found in the
places behind you, and how far your goals are. It follows the game by itself, names nothing that you have not met unless you ask for
it, and its settings say how much it shows. It uses no network. It is off until you turn it on.

**Settings.** If the device gets hot, **Options**, **Picture**, **Lighter** helps a little. If its own Vulkan driver gives trouble, the app can
use one that you import: an Adrenotools `.zip` or an `.so`.

The games follow the language of the device, among the twelve that they have. The app is in English and Spanish.

## Known issues

- One device tested. Reports from others are welcome, above all from those without an Adreno graphics chip.
- No Steam Cloud: signing in to Steam does not bring or take saves. RecompLauncher's cloud saves do work.
- The list of saves can show today's date on a save made by a PC with other regional settings. The games read that date in the
  format of the current region. The save itself is fine.

## Building

On Windows, with Git Bash. It needs the Android SDK (platform 36, build-tools 36.1.0) with NDK 29.0.14206865, CMake and Ninja,
JDK 21, Python 3, and Rust with the `aarch64-linux-android` target. Write the paths in `tools/local.env`: `ANDROID_SDK`,
`JAVA_HOME` and `KEYSTORE`, the key that signs the app (`keytool` makes one; `KEYSTORE_PASSWORD` and `KEY_ALIAS` too).

```sh
sh tools/fetch_deps.sh            # DXVK Native, SDL 3 and libadrenotools, into third_party/
sh tools/build_android_win.sh     # the translator, DXVK, the runtime and SDL
sh tools/build_apk_win.sh         # out/FFPR-Recomp-VERSION.apk
```

`tools/build_host_lazy.sh` builds the same runtime as a Linux x86-64 program, inside the image of `docker/Dockerfile`. Most of
the testing is done there.

## How it works

- **`jit/`**, the translator, reads the x86-64 code of the game function by function and compiles it with Cranelift the first time
  that each one is needed. The result goes to a file, so it is done once. It keeps the memory order of x86-64, which ARM does not
  give for free, and it has been compared with a real processor: 516 instructions, 427,000 cases.
- **`runtime/`** loads the `.exe` and `.dll` files of the game and offers the Windows functions that they call.
- **`gfx/`** is DXVK Native 1.9.2b, which turns Direct3D 11 into Vulkan, with what it needs to draw on Android.
- **`android/`** is the app: the list of games, the import, the saves and the on-screen pad.
- `android/app/src/main/assets/functions/` lists the functions that each game uses, to have them ready before they are needed. They
  are addresses and nothing else.

[`AGENTS.md`](AGENTS.md) has the details for whoever wants to change something.

## Credits and licences

This project starts from **[No, I'm not a Human for Android](https://github.com/zwaetschge/no-im-not-a-human-android)** by
zwaetschge (MIT): its runtime, its translator and its way of using DXVK made it possible. The state of the processor and the C++
exceptions (`runtime/include/`) come from [pcrecomp](https://github.com/sp00nznet/pcrecomp) by sp00nz (MIT). It also uses
[DXVK Native](https://github.com/Joshua-Ashton/dxvk-native) (zlib), [SDL 3](https://libsdl.org) (zlib),
[Cranelift](https://cranelift.dev) (Apache 2.0 with LLVM exception), [iced-x86](https://github.com/icedland/iced) (MIT) and
[libadrenotools](https://github.com/bylaws/libadrenotools) (BSD 2-clause). [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) has the
list, and the app shows their licences in **About and licences**.

The code of this project has the MIT licence ([`LICENSE`](LICENSE)). It covers nothing of Square Enix. The app also includes
RecompLauncher's save door ([`RecompSaveDoor.java`](android/app/src/main/java/com/recomplauncher/savedoor/RecompSaveDoor.java),
unchanged, from [RecompLauncher](https://github.com/elripalda/RecompLauncher) by elripalda), which is under the GNU GPL 3.0
([its licence](android/app/src/main/java/com/recomplauncher/savedoor/LICENSE)). Because of that file, the APK as a whole is
distributed under the GPL 3.0, and its full source is this repository.

## Problems and suggestions

Open an [issue here](https://github.com/catmona/ffpr-recompiled/issues). Say which device and which game, and attach what
**Options**, **Save a log to report a fault** saves. Please don't report them to the authors of the projects above: this port is not theirs.
