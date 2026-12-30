# FFPR Recomp: notes for whoever changes the code

Read `README.md` first. This is a fork: `FORK.md` says what is ours and how the original's releases come in. The games: six Unity 2019.4.26f1 builds for Windows x86-64 (IL2CPP, metadata 24), with the same engine.
Each one loads five modules: the `.exe` (0x140000000), `UnityPlayer.dll` (0x180000000), `GameAssembly.dll` (0x182000000),
`DiskUtilsWinAPI.dll` (0x185000000) and `sead.dll` (0x186000000).

## Rules

- Never commit files of the games, translated code, saves, keys or captures. `ref/`, `gen/`, `build/`, `work/`, `third_party/`,
  `out/`, `*.apk`, `*.so` and `*.keystore` are ignored by git. `python scripts/audit-clean-tree.py` has to pass. The
  lists in `assets/functions/` hold addresses and nothing else.
- Never write in the folder of a game, nor in the saves of the PC.
- Texts of the app go in `res/values/strings.xml` (English) and `res/values-es/strings.xml` (Spanish).
- Steam (`Steam*.java`): without a sign-in, no connection. Only add: read what Steam has, OR the bits, raise the counts, read again.
  What a load brings needs the player's yes; only what comes after its baseline was earned by playing (`achievements.c`, `how_t`).
  Each load or new game is a run of its own (`start_run`): what it earns is sent, also when another save had it and the answer was no.
  The list on the device is of all runs, and without a sign-in it has to stay as it was before there was a sign-in.
  Nothing waits for it on the thread of the game or of the screen. No name of an account, token or password in a log or an exception.
  **Never sign in to a real account to test**: Steam does not take an achievement back. A game that the orders of a test have played
  (`W64_INPUT`, `W64_CTL`) has the line `test 1` in its `achievements.txt`, and the app sends nothing of it, ever. There is no
  other switch, and there must not be one that sends.
- A change in the translated code needs a higher `CACHE_VERSION` (`jit/src/cache.rs`), or the devices keep the old code.

## Where things are

| Folder | What |
|---|---|
| `jit/src/decoder.rs` | Finds the instructions of one function: branches, jump tables, calls that never return |
| `jit/src/lower.rs`, `lower_ext.rs` | Each instruction in Cranelift's language. Flags are only computed when something reads them |
| `jit/src/memory.rs`, `arena.rs`, `cache.rs` | Memory helpers, where the code lives, the file that keeps it |
| `jit/src/difftest.rs`, `offline.rs` | Tests: comparison with the real processor, and whole modules at once |
| `runtime/src/core.c` | Calls between the guest and the host, exceptions, crash reports |
| `runtime/src/k32_*.c`, `win_*.c`, `user32.c` | Windows: files, threads, waits, memory, windows, messages |
| `runtime/src/wasapi.c`, `xinput.c`, `ime.c`, `steam.c` | Sound, gamepads, text box, Steam that says it is not there |
| `runtime/src/achievements.c`, `Achievements.java` | The progress and the achievements that a Steam client would remember. The goals are read from the game |
| `runtime/src/speed.c`, `Speed.java` | Fast-forward: the game's own clock and the buttons for it. Off, nothing of it runs. `ExtrasPage` is the page of this and the next two |
| `runtime/src/logos.c` | Goes past the logos at the start, if the player asks for it (`W64_SKIP_LOGOS=1`) |
| `runtime/src/quick.c` | A save of its own at the press of two buttons (`W64_QUICK="a0 60"`). The slots of the games are never touched. An extra that a version of a game cannot do says so in `<user dir>/extras.txt`, and the Extras page shows it |
| `runtime/src/show.c` | The game's own mark on everything that can be touched, and the hidden passages, while a button is held (`W64_SHOW="<button> <passages>"`) |
| `runtime/src/words.c` | *Final Fantasy II*: the words and things already tried with somebody are grey (`W64_WORDS=1`); what was tried is in `<user dir>/words.dat` |
| `runtime/src/packs.c`, `packs_rule.c`, `Packs.java` | Packs made for Magicite: how the game's assets are seen when they arrive, and which files of a pack are harmless enough to take their place. Never loosen the rule without `packs_rule.c`'s reasons: older files lack instructions that set flags of the story |
| `runtime/src/run.c` | Runs on the map of the world, if the player asks for it (`W64_RUN=1`) |
| `runtime/src/looks.c`, `Looks.java` | The colour of the windows (`W64_LOOK=rrggbb`) and our pictures of the buttons (`W64_BUTTONS=<file>`): the drawings and the colours are in `Looks.java`, which runs on a PC |
| `runtime/src/portraits.c` | The portrait beside the dialogue (`W64_PORTRAITS=1`): who speaks, which picture, where there is room |
| `SteamSync.java` | What goes to Steam and when, for the six games; its thread does all the work. `SteamLink` is one connection, `SteamLogin` one attempt to sign in, `SteamWire` the messages, `SteamSocket` the WebSocket, `SteamNet` TLS, `SteamStore` what is remembered, `QrCode`. None of them uses Android, so a PC can run them against a server of its own |
| `Steam.java`, `SteamActivity.java` | The same in the app: the token under the Keystore, the question, the page. `Achievements.of` adds what the account has to the list, and the guide gets its goals from there. The files are in `no_backup/steam/`. `<app id>.txt` holds the counts that Steam has; `W64_STEAM_COUNTS` names it, and `w64_stat_get` gives the game that number and what was counted here since |
| `known` and `beaten` in `runtime/src/deck.c`, `FoeSheet.java`, `FoeArt.java` | What the bestiary of the game knows of the enemies in a battle. `deck.c` hands over nothing of a kind that the player has never beaten, so nothing after it can show it |
| `runtime/src/guide.c`, `Guide*.java`, `assets/guide/` | The guide of the second screen (see "The guide"): what the game says of the progress, what to say of it, how it looks, our own data |
| `Page.java`, `Home.java`, `AchievementsPage.java`, `SteamPage.java`, `OptionsPage.java`, `SavesPage.java`, `Question.java` | The pages of the app: `Page` is the field, the windows, the text and the hand of the pad, `Question` an AlertDialog in the same windows. `Library` reads what is on the storage away from the main thread; `Scene` and `PageArt` are the drawings. What a player has not seen the end of stays under mist (`Library.END`) |
| `runtime/src/one_map.c` | The game's small map is not seen while the second screen shows its own, if the player asks for it |
| `runtime/src/autosave.c`, `may_save.h` | The save on leaving: the texts of a `SaveSlotData`, made into a file of the autosave slot by `SaveSlotManager.CloudConvertEncryptData`, in `left.sav`. No slot of the game is written. `GameActivity` asks for it in `onPause`, waits in `onStop`, and offers it before the game starts. `left.no` says why there was no save on leaving. `may_save.h` is the one rule for where the party may save, also for `quick.c` |
| `runtime/src/wait.c` | *IV* to *VI*: the time of a battle stands still for as long as the player chooses (`W64_WAIT=1`); what the games' own Wait mode leaves out |
| `runtime/src/sound.c`, `Feel.java` | What a touch of the second screen sounds and feels like, if the player asks for it: `Feel.Event` is the table, the running game plays its own sound (`sound <name> [late]`), Android does the vibration. The app has no sound of its own |
| `runtime/src/failure.c`, `gfx/dxvk/hp_why.h`, `Failure.java` | Why a game did not get to its first image, and the notice of the start screen |
| `runtime/src/modules_lazy.c`, `w64_jit.c` | Loads the modules, asks for the translation of what is called |
| `runtime/src/tour.c` | Only in the test build: goes to any map, battle or scene |
| `gfx/hp_d3d11.cpp`, `gfx/dxvk/` | Direct3D entry points, and the changes to DXVK |
| `gfx/bc.cpp`, `bc.h`, `bc7tables.h` | BC texture decompression for graphics chips without it (PowerVR); `hp_d3d11.cpp` uses it |
| `android/native/android_main.c` | The native side of the app |
| `android/app/src/main/java/org/ffpr/android/` | `Launcher` holds the pages and does what they ask, `PlayActivity` what the shortcuts open, `GameActivity` runs the game. A process runs one game and ends with it. `GameVersions` reads each copy's Unity and game version from its `globalgamemanagers` and holds the versions the app knows. Copying another version over a game, `GameImporter` takes all its files out first; the mark in the folder (`Games.COPY_MARK`) says what is half done, so that a cut copy never mixes two versions |
| `SaveCopies.java`, `App.java` | The copies of the saves and the way back. The number in a copy's name says the order, its date is only shown. A way back makes a whole new folder and then changes the two folders by their names (`saves kept/ready`, `saves kept/was`), so that the saves are never half old and half new. If the app dies between the two names, `finish` ends it: `App` at each start of the process, also when RecompLauncher asks; `GameActivity` before the game runs; `SaveTransfer` and each copy before they touch the saves |
| `host/` | The same runtime as a Linux x86-64 program |

Guest memory is the memory of the process: a guest pointer is a host pointer. Windows functions are tables of
`{dll, name, function}` (`w64_export_t`) that `w64_register` adds. A translated function is `int32_t f(SeCpu *)`.

## Memory order

x86-64 keeps loads and stores in order between threads, and ARM64 does not. The runtime of Unity depends on it.

- Shared loads and stores of general registers become LDAPUR and STLUR (LDAR and STLR without RCPC). `lower.rs` marks them and
  changes the instruction after Cranelift is done (`ordered_form`). Stack accesses and XMM registers stay plain.
- `XCHG` with memory is a SWPAL (`exchange_form`). A LDAXR/STLXR loop is not a full barrier, and with it the garbage collector and
  the job system lose work now and then: an endless "Loading" after dozens of map changes.
- Cranelift may merge two equal loads, or drop a store that is overwritten. When a function loses a marked access, it is compiled
  again with volatile accesses (`Pass::exact`), which Cranelift never touches. It costs speed, so only those functions get it.
- Source locations are the marks: 1 for ordered accesses, 3 for exchanges. Never 2: Cranelift keeps the distance from the first mark,
  and -1 means "none".
- An access that crosses 16 bytes raises SIGBUS with these instructions; `w64_jit_misaligned` does it by hand.

`W64_JIT_ORDER=0` turns the order off (to see whether a fault comes from it), and `2` uses LDAR/STLR.

## The guide

Off unless the player turns it on (`Launcher.PREF_GUIDE`). While it is off, `Deck` opens no data and shows no tab, and `guide.c` asks the
game nothing. `guide.c` says how far the player is, and that no save is loaded until the opening scene is over and the party has walked;
`Guide.java` works out what to say (no Android in it, so that it runs on a PC),
`GuideView.java` draws it and `GuideArt.java` has the drawings. The sentences and the drawings are ours, none is taken from the games.
The `answer` of a hint names places, people and items of the game, because that is what the player asks for; nothing else in our texts does.
The other names on the screen come from the running game, and only those that the player has met.
An achievement that names somebody or something of the story has a second text without the name until it is earned (`ach_…_unmet`).

`assets/guide/ff<n>.json`: numbers and our sentences in both languages. A key is only there when the game has some of it. `cost`: what it means to miss a thing (2 = an achievement is lost in
this save, 1 = another save makes up for it); `ways`: how to get a goal that no warning and no hint leads to, for who asks.

| Key | What |
|---|---|
| `places` | `[area, its name in the game (number or key), story flag of the visit (or several), drawing (GuideArt.place), flag that closes it]`, in the order of the story. The game takes some visits back: from the closing flag on the record of all saves says whether the party has been there |
| `chests`, `hidden` | `[treasure flag, area, map, x, y]`, in pixels of the game's map from its upper left corner; without a spot when a person has it |
| `later` | `[[story flags], [treasure flags], [story flags], [maps]]`: these can only be reached once all the first flags are on, and until all the last ones are (left out: for good), and not while the party is on one of these maps (left out: from every map). A find in several rows needs only one of them |
| `hints` | Shown from `from` until `until`: a nudge (`first`) and the `answer`. `areas`: where it comes before the others; `optional`: only there. A number is a flag of the story, `["w", 926, 927]` one of these words (`Guide.has` has the letters) |
| `unless` | In a warning: the areas where it is not shown |
| `at` | In a warning or a hint whose sentence says "here" or "this place": the areas that it means. Elsewhere the name of that place stands before it |
| `cards`, `warnings`, `sea`, `lost` | The parts of the story, what can be missed in them and until when, the enemies of the sea, and what is in the chests that can be lost |
| `say` | Our words for counts and goals: one and many, `{n}` is the number |

## Testing

```sh
cd jit && cargo test --release                                     # x86-64 Linux; compares with the processor it runs on
JIT_PE=<GameAssembly.dll> JIT_BASE=182000000 JIT_ISA=arm cargo test --release offline::all -- --nocapture     # a whole module
JIT_VA=<address> … offline::clif                                   # one function, before and after the optimizer
tools/build_host_lazy.sh                                           # the Linux program: build/host-lazy/ffprhost
python -X utf8 tools/test_bc.py                                    # bc.cpp against Pillow and the games' textures; BC safety net on WARP (Windows, msys2)
```

The program and the app read settings from the environment. On Android they come from the property `debug.ffpr.env` (`A=1;B=2`) or from
`files/user/<game>/debug.env`. The useful ones:

| Setting | What it does |
|---|---|
| `W64_TRACE=1\|2\|3`, `W64_FILES=1`, `W64_EH_TRACE=1` | Windows calls, files, exceptions |
| `W64_WATCH=<s>` | Every so many seconds, says what each thread is doing if the game has stopped |
| `W64_PROF=1` | Samples all the threads to `prof.txt`; `tools/prof.py` reads it |
| `W64_INPUT`, `W64_CTL=<file>` | Orders for the keyboard, mouse and gamepad: at the start, or added to a file while it runs |
| `W64_RENDER_SIZE`, `W64_LANG`, `W64_CPUS` | Resolution, language, processors that the game sees |
| `W64_SPEED="5 3 1.5 3 20000 20000"`, `W64_SPEED_LOG=1` | Fast-forward, as the app asks for it; every five seconds, how fast the game's clock really goes |
| `W64_FILTER=tv\|lcd` | A filter for the finished picture: `gfx/dxvk/hp_filter_<name>.frag` in the place of the shader with which DXVK copies the picture to the screen. A new file is a new filter |
| `W64_AHEAD=0` | Does not translate ahead |
| `HP_DXVK_LACKS=<feature or extension>,…` | DXVK sees a graphics chip without them (`tools/test_failure.sh`) |
| `W64_JIT_ORDER`, `NINAH_JIT_VERBOSE` | Memory order, messages of the translator |

Orders: `click:x:y`, `key:vk`, `pad:buttons[:frames]`, `hold:buttons:ms`, `stick:x:y[:ms]`, `text:abc`, `wait:ms`, separated by `;`. The
test build also takes `map:<map>:<point>`, `fight:<party>`, `event:<scene>`, `win:`, `state:<n>` and `peek:<address>`.

Not faults, although the log shows them, because the PC does the same: `FileNotFoundException (pal_anim)`, `FormatException` when the list
of saves opens, `callback is not registered` on quitting.
