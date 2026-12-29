/*
 * words.c - Final Fantasy II: what has already been tried with somebody is grey where one asks about a word or shows a thing, if the player
 * asks for it (W64_WORDS=1). The game itself makes red the words that somebody has an answer to; that stays until the word is tried.
 *
 * The window (SecretWordController) fills each row with ContentUpdate, one for words and one for things. Both go through here: first the
 * game's own, then the colour. The choice is read where the game's script reads it (DataStorage.itemSelected, 0 from the moment when
 * the window opens), and who was asked is the script that runs (Integrator.scriptName): everybody has one for each time of the story in
 * which there is something else to say, so what was tried counts for as long as the answers are the same ones.
 *
 * What was tried stays in <user dir>/words.dat, not in the save, which is as without this. An entry has the play time and the flags of the
 * chests of its moment: it counts for a save that has all of that behind it, and only if it is of the same game played through. Which one
 * that is, is told by the last of the entries that could count. If in doubt a word is as if it had not been tried. (The flags of the
 * story would not do: some go out again.)
 */
#include "managed.h"
#include <unistd.h>

#define TRIES 1024
#define FLAGS 32                                              /* of 32 bits each: all that the game uses */
typedef struct { double time; uint64_t who; int32_t what; uint32_t game, chests[FLAGS]; } try_t;
static try_t g_try[TRIES]; static uint8_t g_mine[TRIES]; static int g_tries;
static uint32_t g_game;                                       /* of the save that is being played, 0 = not known yet */
static const char MARK[8] = "FFPRW1";
enum { SAID, SHOWN };
static uint64_t g_row[2];                                     /* the game's own ContentUpdate */

/* ---- what was tried ---- */
static void path_of(char *to, size_t cap, const char *end) { snprintf(to, cap, "%s/words.%s", w64_userdir, end); }
static void bring(void)
{
    char p[1100], m[8]; path_of(p, sizeof p, "dat");
    FILE *f = fopen(p, "rb");
    if (!f) return;
    if (fread(m, 8, 1, f) == 1 && !memcmp(m, MARK, 8)) g_tries = (int)fread(g_try, sizeof *g_try, TRIES, f);
    fclose(f);
}
static void keep(void)
{
    char p[1100], to[1100]; path_of(p, sizeof p, "new"); path_of(to, sizeof to, "dat");
    FILE *f = fopen(p, "wb");
    if (!f) return;
    int ok = fwrite(MARK, 8, 1, f) == 1 && fwrite(g_try, sizeof *g_try, (size_t)g_tries, f) == (size_t)g_tries && !fflush(f) && !fsync(fileno(f));
    if (fclose(f) || !ok || rename(p, to)) { w64_log("[words] not kept"); remove(p); }
}
static int within(const uint32_t *a, const uint32_t *b) { for (int i = 0; i < FLAGS; i++) if (a[i] & ~b[i]) return 0; return 1; }
/* A save has been loaded or a new game begun: which entries are its own. */
static void sort_out(const try_t *now)
{
    int last = -1, n = 0; uint32_t most = 0;
    for (int i = 0; i < g_tries; i++) {
        const try_t *t = &g_try[i];
        g_mine[i] = t->time <= now->time && within(t->chests, now->chests);
        if (g_mine[i] && (last < 0 || t->time >= g_try[last].time)) last = i;
        if (t->game > most) most = t->game;
    }
    g_game = last < 0 ? most + 1 : g_try[last].game;
    for (int i = 0; i < g_tries; i++) n += g_mine[i] = g_mine[i] && g_try[i].game == g_game;
    w64_log("[words] %d tried before in this game, of %d", n, g_tries);
}
static int tried(uint64_t who, int what)
{
    for (int i = 0; i < g_tries; i++) if (g_mine[i] && g_try[i].who == who && g_try[i].what == what) return 1;
    return 0;
}
static void add(const try_t *t)
{
    if (tried(t->who, t->what)) return;
    if (g_tries == TRIES) { memmove(g_try, g_try + 1, (TRIES - 1) * sizeof *g_try); memmove(g_mine, g_mine + 1, TRIES - 1); g_tries--; }
    g_try[g_tries] = *t; g_try[g_tries].game = g_game; g_mine[g_tries++] = 1;
    keep();
}

/* ---- the game's side, on its main thread ---- */
static uint64_t of(CPU *c, const char *ns, const char *name) { return class_of(c, "Assembly-CSharp", ns, name); }
static uint64_t one(CPU *c, const char *ns, const char *name, const char *how) { return invoke(c, method_of(c, of(c, ns, name), how, 0), 0, NULL, NULL); }
static uint64_t speaker(CPU *c)
{
    uint64_t s = field(c, one(c, "Last.Interpreter", "Integrator", "get_Instance"), "<scriptName>k__BackingField"), h = 1469598103934665603ull;
    int n = s ? (int)rd32(s + 16) : 0;
    for (int i = 0; i < n; i++) h = (h ^ rd16(s + 20 + 2 * (uint64_t)i)) * 1099511628211ull;
    return n > 0 ? h : 0;
}
static int moment(CPU *c, uint64_t store, try_t *t)
{
    uint64_t user = one(c, "Last.Management", "UserDataManager", "Instance"), box = user ? invoke(c, method_of(c, class_of_object(c, user), "get_PlayTime", 0), user, NULL, NULL) : 0;
    memset(t, 0, sizeof *t);
    if (!box) return 0;
    memcpy(&t->time, (void *)(uintptr_t)(box + 16), 8);
    uint64_t bits = field(c, field(c, store, "treasure"), "bits");
    for (int i = 0; bits && i < FLAGS && i < (int)rd32(bits + 24); i++) t->chests[i] = rd32(bits + 32 + 4 * (uint64_t)i);
    return 1;
}
/* One of the colours of the game (TextColors). */
static int colour(CPU *c, const char *name, float to[4])
{
    API(class_get_field_from_name); API(field_static_get_value);
    uint64_t k = of(c, "Last.UI", "TextColors"), f = k ? w64_call(c, f_class_get_field_from_name, 2, k, PTR(name)) : 0; uint8_t b[4] = { 0 };
    if (!f) return 0;
    w64_call(c, f_field_static_get_value, 2, f, PTR(b));
    for (int i = 0; i < 4; i++) to[i] = (float)b[i] / 255;
    return 1;
}
/* The method with n parameters of which the first is of that type (part of its name). */
static uint64_t method_with(CPU *c, uint64_t klass, const char *name, int n, const char *first)
{
    API(class_get_methods); API(method_get_name); API(method_get_param_count); API(method_get_param); API(type_get_name); API(free);
    uint64_t it = 0, m;
    while (klass && (m = w64_call(c, f_class_get_methods, 2, klass, PTR(&it)))) {
        if ((int)w64_call(c, f_method_get_param_count, 1, m) != n || strcmp((const char *)(uintptr_t)w64_call(c, f_method_get_name, 1, m), name)) continue;
        uint64_t t = w64_call(c, f_type_get_name, 1, w64_call(c, f_method_get_param, 2, m, 0ull));
        int same = t && strstr((const char *)(uintptr_t)t, first);
        if (t) w64_call(c, f_free, 1, t);
        if (same) return m;
    }
    return 0;
}
static uint64_t part(CPU *c, uint64_t object, const char *name)
{
    API(class_get_type); API(type_get_object);
    static uint64_t m;
    uint64_t k = of(c, "Last.UI.KeyInput", name);
    if (!m) m = method_with(c, class_of(c, "UnityEngine.CoreModule", "UnityEngine", "GameObject"), "GetComponent", 1, "System.Type");
    if (!k || !m) return 0;
    void *a[1] = { (void *)(uintptr_t)w64_call(c, f_type_get_object, 1, w64_call(c, f_class_get_type, 1, k)) };
    return invoke(c, m, object, a, NULL);
}
/* The row under the hand keeps the game's yellow. A row of the list of things is used again for another one, and only gets its white back from here. */
static void paint(CPU *c, int kind, uint64_t data, uint64_t object)
{
    if (!data || !object || (field(c, data, "<IsFocus>k__BackingField") & 0xFF)) return;
    int was = tried(speaker(c), (int)(uint32_t)field(c, data, kind == SAID ? "<UniqueId>k__BackingField" : "<contentId>k__BackingField"));
    float to[4]; void *a[1] = { to };
    if ((kind == SAID && !was) || !colour(c, was ? "Gray" : "White", to)) return;
    uint64_t row = part(c, object, kind == SAID ? "SelectContentController" : "ItemListContentController");
    uint64_t text = kind == SAID ? row : field(c, field(c, field(c, row, "view"), "IconTextView"), "nameText");
    if (text) invoke(c, method_of(c, class_of_object(c, text), kind == SAID ? "SetTextColor" : "set_color", 1), text, a, NULL);
}
/* ContentUpdate(data, object) */
static void row(CPU *c, int kind)
{
    uint64_t self = A(0), data = A(1), object = A(2), method = A(3);
    w64_call(c, g_row[kind], 4, self, data, object, method);
    paint(c, kind, data, object);
    RETV();
}
static void row_of_word(CPU *c) { row(c, SAID); }
static void row_of_thing(CPU *c) { row(c, SHOWN); }

/* The first that this version of the game does not have, NULL = all there. */
static const char *lacking(CPU *c)
{
    static const struct { const char *ns, *name, *what; int n; } need[] = {      /* n: how many arguments, -1 = a field */
        { "Last.Management", "SceneManager", "GetCurrentSubSceneManager", 0 }, { "Last.Interpreter", "Integrator", "get_Instance", 0 }, { "Last.Interpreter", "Integrator", "<scriptName>k__BackingField", -1 },
        { "Last.Interpreter", "DataStorage", "get_Instance", 0 }, { "Last.Interpreter", "DataStorage", "selected", -1 }, { "Last.Interpreter", "DataStorage", "itemSelected", -1 }, { "Last.Interpreter", "DataStorage", "global", -1 },
        { "Last.Interpreter", "DataStorage", "treasure", -1 }, { "Last.Management", "UserDataManager", "Instance", 0 }, { "Last.Management", "UserDataManager", "get_PlayTime", 0 },
        { "Last.UI", "TextColors", "Gray", -1 }, { "Last.UI", "TextColors", "White", -1 }, { "Last.UI", "ItemListContentData", "<contentId>k__BackingField", -1 }, { "Last.UI", "ItemListContentData", "<IsFocus>k__BackingField", -1 },
        { "Last.UI.KeyInput", "SelectContentController", "SetTextColor", 1 }, { "Last.UI.KeyInput", "ItemListContentController", "view", -1 } };
    API(class_get_field_from_name);
    for (size_t i = 0; i < sizeof need / sizeof *need; i++) {
        uint64_t k = of(c, need[i].ns, need[i].name);
        if (!k || !(need[i].n < 0 ? w64_call(c, f_class_get_field_from_name, 2, k, PTR(need[i].what)) : method_of(c, k, need[i].what, need[i].n))) return need[i].what;
    }
    uint64_t k = of(c, "Last.UI.KeyInput", "SecretWordController"), word = method_with(c, k, "ContentUpdate", 2, "SelectFieldContentData"), thing = method_with(c, k, "ContentUpdate", 2, "ItemListContentData");
    if (!word || !thing || !rd64(word) || !rd64(thing)) return "ContentUpdate";
    /* WHY: the list calls it through a delegate, and that takes the address from the MethodInfo, where it is the first field, not from the table of the class. */
    g_row[SAID] = rd64(word); g_row[SHOWN] = rd64(thing);
    wr64(word, w64_hostfn("words.word", row_of_word)); wr64(thing, w64_hostfn("words.thing", row_of_thing));
    return NULL;
}

/* Called each time the main thread looks for messages, once per frame. */
void w64_words_poll(CPU *c)
{
    int w64_deck_game(void);
    static uint64_t main_thread, m_store, global; static int inside, on = -1, warm, last; static double time;
    if (on < 0) { const char *e = getenv("W64_WORDS"); on = e && *e == '1' && w64_deck_game() == 2; }
    if (!on) return;
    if (!main_thread) main_thread = w64_thread_id();
    if (w64_thread_id() != main_thread || inside) return;
    if (warm < 300) { warm += api("il2cpp_domain_get") != 0; return; }          /* the engine has started by then */
    inside = 1;
    if (!m_store) {
        const char *no = lacking(c);
        if (no) { w64_log("[words] this game has no %s", no); lacks("words"); on = 0; inside = 0; return; }
        m_store = method_of(c, of(c, "Last.Interpreter", "DataStorage"), "get_Instance", 0);
        bring();
    }
    uint64_t store = invoke(c, m_store, 0, NULL, NULL); try_t now;
    if (warm++ >= 310) {                                      /* now and then: another save, or a new game */
        warm = 300;
        int state = game_state(c);
        if (store && state >= GS_READY && state != GS_TITLE && moment(c, store, &now)) {
            uint64_t g = field(c, store, "global");
            if (!g_game || g != global || now.time < time) sort_out(&now);
            global = g; time = now.time;
        }
    }
    int what = (int)(uint32_t)field(c, store, "itemSelected"), how = (int)(uint32_t)field(c, store, "selected");
    if (what > 0 && !last && (how == 0 || how == 2) && g_game && moment(c, store, &now) && (now.who = speaker(c))) { now.what = what; add(&now); }
    last = what;
    inside = 0;
}
