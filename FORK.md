# FFPR Recomp Steam: how this fork is kept

For whoever changes, builds or releases the fork. `README.md` is for players; `AGENTS.md` explains the code.

The original is [ElKiro1311/ffpr-recompiled](https://github.com/ElKiro1311/ffpr-recompiled). Its author took the corner notice
(pull request 4, in 0.5.1-alpha) and takes the guide as pull requests, and not the Steam sign-in: an app that works offline should not
ask for the internet and for Steam logins (pull request 3, 2026-12-25). So the sign-in lives here. The branch is `main`; the other branches are pull requests to the original.

## What differs

| What | Where | Goes to the original? |
|---|---|---|
| Two more kinds of the corner notice: a last chance (an hourglass, larger), and what waits for an answer for Steam. The notice itself is the original's since 0.5.1-alpha | `Note`, `warn` and the second number of `size` in `EarnedNotice.java`; `notice()`, `lastChance`, `sayEarned` and `steamChanged` in `GameActivity.java` | The last chance with the guide, Steam's no |
| The guide | `Guide*.java`, `runtime/src/guide.c`, `assets/guide/`, `ic_hourglass.xml`, and its part of `Deck.java` and `DeckView.java` | Yes, each game as a pull request of its own |
| The movements of the second screen, and the map's picture before the game's own image is bright again | `Motion.java`, `DeckView.java`, `runtime/src/deck.c` | The way from one map to the next is the original's since 0.7.0-alpha (pull request 7). Ours is the larger, later form of the same code, with its fixes in it but for two that do not fit here: the arrow does not fade in (ours glides from the old map to the new one, and is there with the first frame of a map), and a second door does not give the old map another 1.5 s (ours goes 1.5 s after the first word of the place behind the first door; "no map here" counts for each place anew). The map of a world is taken as soon as the game has loaded its drawing (`world` in `deck.c`, `tools/test_deck_world.sh`), and not only when the player may move |
| The number and the name of a game on the black while it opens | `Opening.java`, `firstImage` in `GameActivity.java`, `first_image` in `android_main.c`, `w64_first_image` in `runtime/src/failure.c` | Not offered yet; the number is of our start screen |
| What the bestiary knows of the enemies, on the second screen in a battle | `FoeSheet.java`, `FoeArt.java`, `Known` in `DeckState.java`, `known`, `beaten`, `unseen` and `robbed` (what was already stolen) in `runtime/src/deck.c`, the choice in `drawHelps` of `DeckView.java` | No: its author does not want it for now (2026-12-28) |
| Who acts next in a battle, at the top of the second screen | `TurnStrip.java`, `Turn` in `DeckState.java`, `order` and `turn` in `runtime/src/deck.c`, its row in `ExtrasPage.java` | Not asked |
| The start screen and its pages | `Page.java`, `Home.java`, `*Page.java`, `Question.java`, `Library.java`, `Copying.java`, `Scene.java`, `PageArt.java`, `res/values*/pages.xml`, and what they took out of `Launcher.java` | No |
| The extras: fast-forward and its buttons, no logos, running on the map of the world, packs for Magicite, a quick save of its own, marks and hidden passages while a button is held, grey words in *Final Fantasy II*, colours for the windows, our own pictures of the buttons, portraits in the dialogue, only one map, copies of the saves and a save on leaving, battles that wait, a filter for the picture | `runtime/src/speed.c`, `logos.c`, `run.c`, `packs.c`, `packs_rule.c`, `quick.c`, `show.c`, `words.c`, `one_map.c`, `looks.c`, `portraits.c`, `autosave.c`, `wait.c` and their lines in `user32.c`, `xinput.c`, `w64.h` and `android_main.c`; `gfx/dxvk/hp_filter_*.frag` and its part of `prepare.py`; `Speed.java`, `Packs.java`, `Looks.java`, `Filters.java`, `SaveCopies.java`, `ExtrasPage.java`, `ic_fast.xml`, `ic_quick.xml`, `res/values*/extras.xml` | No, but for the copies of the saves: its author wants to see them as a pull request (2026-12-28) |
| **Walking speed** in *Final Fantasy II* to *VI* too (the original has it for *I*). Whatever moves by tiles gets whole frames, in one place that the six games share; the game's own stop at half a tile stays, so fast-forward is as fast as without it | from `w64_walk_change_t` to `apply_later` in `runtime/src/walk.c` | No |
| The list of functions to translate ahead is found by `GameAssembly.dll` alone. The original names it after the code of every module, so a changed `UnityPlayer.dll` (mods with changed bundles) or a **Walking speed** finds none, and the first session hitches | `translate_ahead` in `runtime/src/w64_jit.c`, the names in `assets/functions`, `tools/function_list.py` | No |
| Where **Walking speed** (the original's since 0.7.0-alpha, there for *Final Fantasy I* only) is chosen: a line of the options, instead of the list of games | `pace`, `paces` and `walked` in `OptionsPage.java`, `page_walk` in `res/values*/pages.xml`; `walk.c`, its texts and `PREF_WALK` are the original's. `CHANGELOG.md` is the original's too and says "the list of games": here it is **Options**, **Walking speed**, and "same speed" is called "a little faster", which is what was measured | No |
| With **Walking speed** on in *Final Fantasy I*, fast-forward goes outside of battles only so far that the party is seen on the second half of every tile, because `walk.c` takes out the game's own stop at the half. At 60 images per second, of 5x: running or on the ship 4.4x (75%), 3.4x (same speed), 2.1x (150%); walking 4.6x, 4.3x, 2.8x; in the airship 2x, 1.9x, 2x | `frames` and `longest` in `runtime/src/speed.c`, `w64_speed_tiles` in `modules.c`, `tools/test_walk_speed.c` | No |
| The Steam sign-in | `Steam*.java`, `QrCode.java`, the permission INTERNET, most of what changed in `runtime/src/achievements.c` | No |
| The colour behind the icon, so that the two apps look different side by side | `res/drawable/ic_launcher_background.xml` | No |
| Name, version, About | `android/version.properties`, `res/values*/fork.xml`, `app_name`, `about` in `Launcher.java`, `--rename-manifest-package` in `tools/build_apk_win.sh` | No |
| `README.md`, `README.es.md` | Their first part is of the fork. Below the line it is the original's, with our package name and links, and changed where the guide, Steam and the options differ | No |

**The name that Android knows the app by is one line**: `applicationId` in `android/version.properties`. The authority of RecompLauncher's
save door follows it. The Java package, `R` and the names of the native functions stay `org.ffpr.android`, so that the original's code
merges as it is. Outside of the app a screen is therefore `<applicationId>/org.ffpr.android.Launcher`, not `<applicationId>/.Launcher`.
Only the READMEs and a comment in `Launcher.java` have the name written out.

Where the guide and Steam meet, and neither branch has it alone:

- `Achievements.of` is the one place that reads the goals of `achievements.txt`, adds what the account has, and takes back what was only
  the account's. `Deck` hands that same list to the guide (`Achievements.lines`). `Guide.goals` alone does not understand the longer
  lines that `achievements.c` writes here.
- `Guide.account`: the counts that only Steam keeps are then not "in this app".
- Every notice goes through `GameActivity.notice()`: one box, one after the other, and all of them wait while the game is on no screen
  (`unseen`).

**Frontends**: `PlayActivity` is open to other apps here (the original's is not), so that a frontend can start a game:
`am start -n org.ffpr.android.steam/org.ffpr.android.PlayActivity --es play "FINAL FANTASY IV"`. Instead of the name it also takes the path
of a file called like the game, with the ending `.ffpr`: an empty one for each game is enough for frontends that want files.

**RecompLauncher**: the door stays. The launcher asks `<package>.recompsaves` of each app in its Library, also of the ones that a player
adds by hand (`find_doors` in its `src-tauri/src/android.rs`, read on 2026-12-25). Its own list only has the original.

## A new release of the original

```sh
git fetch upstream
git switch main && git merge upstream/main
```

1. `android/version.properties`: `versionName` is the original's and `-steam1`, then `-steam2`…; `versionCode` is the original's times 100
   and that number (8 gives 801), so it is always above. `applicationId` never changes: with another one Android sees another app, without
   the games and saves.
2. When the original has taken a part of the guide, or changed the notice, take its version of those files, then put back the three
   points of "Where the guide and Steam meet" and, in `EarnedNotice.java`, our two kinds of notice.
3. `runtime/src/achievements.c`: if the original changed it, read both sides line by line. What a save brought must never count as earned
   by playing: Steam does not take an achievement back.
4. In the READMEs, below the line: our package name and our links.
5. Compare with the original (`git diff upstream/main -- <file>`) every file that both sides changed, and run the tests.

## Building

As in the README ("Building"), with a `tools/local.env` of its own in this checkout. `sh tools/build_apk_win.sh` makes
`out/FFPR-Recomp-<versionName>.apk`.

**The key.** A release is not signed with the shared test key: anybody can sign with that one, and Android only updates an app that has the
same key as before. It is made once, by the maintainer, in a folder outside of the repository:

```sh
keytool -genkeypair -keystore PATH/TO/release.p12 -storetype PKCS12 -alias NAME -keyalg RSA -keysize 4096 -validity 10000
```

It asks for a password and for a name, which anybody can read in the app. Then `KEYSTORE`, `KEYSTORE_PASSWORD` and `KEY_ALIAS` go in
`tools/local.env`, which git ignores. Keep a copy of the key and of its password somewhere else: without them there are no more updates,
only a new app. Whoever has a build with the test key has to uninstall it first, and that deletes its games and saves: **Copy saves to
a folder** before.

The APK is under the GPL 3.0 (see the README), so the source of each release has to be public when the release is: push first.

## Testing

- `python -I scripts/audit-clean-tree.py`
- The tests of the guide, of Steam and of both together run on a PC, without a device or an account. They need the maintainer's own copies
  of the games, so they are not in this repository. Each takes the path of the checkout: `guide_test/run.py --quick`,
  `guide_test/compile.py`, `steam_test/run.py`, `fork_test/run.py`.
- On a device: install it next to the original and check that both open; a save; a notice; the second screen with the guide on; the page of
  Steam without signing in.
- **Never sign in to a real account to test**, and never with invented progress (`AGENTS.md`).
