/*
 * quick.c - a save of its own at the press of two buttons, if the player turns it on, and the way back to it.
 *
 * A save of the games is four texts, and each has its method: UserDataManager.ToJSON and ConfigToJSON, DataStorage.Serialize and
 * SaveMapManager.ToJson. Here they go to <user dir>/quick.sav, the one before to quick.old. The slots of the games are never touched:
 * SaveSlotManager.Save with a number of its own would write over the first one in its list. To go back, a SaveSlotData gets the texts and
 * SaveSlotManager.GotoLoadSaveData does what it does for the game's own window.
 *
 * Only where the game would open its menu: the party stands on the map, no script runs or waits, no time limit.
 *
 * From GotoLoadSaveData until the map goes, the state of the game is neither the old nor the new one, so the game hears no pad (xinput.c)
 * and nobody can save it. If the map does not go, there is only the title, asked for until it comes.
 *
 * W64_QUICK="<save> <load>": the buttons, as in speed.c, always with Select. To load they are pressed twice.
 */
#include "managed.h"
#include <pthread.h>
#include <sys/stat.h>
#include <time.h>
#include <unistd.h>

#define SELECT 0x20u
#define AGAIN 4000000000ull                                   /* how long the second press may take */
#define STUCK 6000000000ull                                   /* a load that has not begun by then */
#define ASK 3000000000ull                                     /* the title is asked for again */
enum { NOTHING, SAVE, LOAD };
static pthread_mutex_t g_mu = PTHREAD_MUTEX_INITIALIZER;      /* the buttons come on another thread */
static uint32_t g_key[3]; static int g_on = -1, g_down[3], g_wish; static volatile int g_shut;
void (*w64_quick_said)(int what);                             /* (the game's main thread) QUICK_... */

static int settings(void)
{
    const char *e = getenv("W64_QUICK"); unsigned a = 0, b = 0;
    if (!e || sscanf(e, "%x %x", &a, &b) != 2 || !(a & SELECT && b & SELECT && a != b && a & ~SELECT && b & ~SELECT)) return 0;
    g_key[SAVE] = a & ~SELECT; g_key[LOAD] = b & ~SELECT;
    w64_log("[quick] %s", e);
    return 1;
}
static void turn(int on) { pthread_mutex_lock(&g_mu); g_on = on < 0 ? settings() : on; g_wish = NOTHING; pthread_mutex_unlock(&g_mu); }
/* 1: the game must not hear the pad. */
int w64_quick_shut(void) { return g_shut; }
/* What the pad says, before the game sees it (xinput.c): what is ours is taken out. */
void w64_quick_pad(uint16_t *buttons, uint8_t *lt, uint8_t *rt)
{
    uint32_t now = *buttons | (*lt >= 80 ? 0x10000u : 0) | (*rt >= 80 ? 0x20000u : 0);
    pthread_mutex_lock(&g_mu);
    for (int i = SAVE; g_on > 0 && i <= LOAD; i++) {
        int down = (now & g_key[i]) != 0;
        if (down && !g_down[i]) { g_down[i] = now & SELECT ? 2 : 1; if (g_down[i] == 2) g_wish = i; }
        if (!down) g_down[i] = 0;
        if (g_down[i] != 2) continue;
        *buttons &= (uint16_t)~g_key[i];
        if (g_key[i] & 0x10000u) *lt = 0;
        if (g_key[i] & 0x20000u) *rt = 0;
    }
    pthread_mutex_unlock(&g_mu);
}

/* ---- the file: "FFPRQ1", the size of the game's code, then four times a length and that many UTF-16 letters, and a sum over all of it ---- */
typedef struct { uint32_t n; uint16_t *s; } part_t;
static uint64_t sum(uint64_t h, const void *b, size_t n) { const uint8_t *p = b; while (n--) h = (h ^ *p++) * 1099511628211ull; return h; }
static uint64_t build(void) { w64_module_t *m = w64_module_find("GameAssembly.dll"); return m ? m->size : 0; }
static void path_of(char *to, size_t cap, const char *end) { snprintf(to, cap, "%s/quick.%s", w64_userdir, end); }
static int put(FILE *f, uint64_t *h, const void *b, size_t n) { *h = sum(*h, b, n); return !n || fwrite(b, n, 1, f) == 1; }
static int get(FILE *f, uint64_t *h, void *b, size_t n) { if (n && fread(b, n, 1, f) != 1) return 0; *h = sum(*h, b, n); return 1; }
static int keep(const uint64_t text[4])
{
    char to[1300], new[1300], old[1300]; uint64_t h = 1469598103934665603ull, b = build();
    path_of(to, sizeof to, "sav"); path_of(new, sizeof new, "new"); path_of(old, sizeof old, "old");
    FILE *f = fopen(new, "wb");
    if (!f) return 0;
    int ok = put(f, &h, "FFPRQ1\0", 8) && put(f, &h, &b, 8);
    for (int i = 0; i < 4; i++) { uint32_t n = text[i] ? rd32(text[i] + 16) : 0; ok = ok && n && put(f, &h, &n, 4) && put(f, &h, (void *)(uintptr_t)(text[i] + 20), 2 * (size_t)n); }
    ok = ok && fwrite(&h, 8, 1, f) == 1 && !fflush(f) && !fsync(fileno(f));
    if (fclose(f) || !ok) { unlink(new); return 0; }
    rename(to, old);                                          /* (there may be none yet) */
    return !rename(new, to);
}
static void drop(part_t p[4]) { for (int i = 0; i < 4; i++) { free(p[i].s); p[i].s = NULL; } }
/* 1 = here it is, 0 = there is none, -1 = it is of another version of the game, or not whole */
static int read_one(const char *end, part_t p[4])
{
    char from[1300], mark[8]; uint64_t h = 1469598103934665603ull, b = 0, was = 0; int ok;
    memset(p, 0, 4 * sizeof *p);
    path_of(from, sizeof from, end);
    FILE *f = fopen(from, "rb");
    if (!f) return 0;
    ok = get(f, &h, mark, 8) && !memcmp(mark, "FFPRQ1\0", 8) && get(f, &h, &b, 8) && b == build();
    for (int i = 0; i < 4 && ok; i++) ok = get(f, &h, &p[i].n, 4) && p[i].n && p[i].n < 32u << 20 && (p[i].s = malloc(2 * (size_t)p[i].n)) && get(f, &h, p[i].s, 2 * (size_t)p[i].n);
    ok = ok && fread(&was, 8, 1, f) == 1 && was == h;
    fclose(f);
    if (!ok) drop(p);
    return ok ? 1 : -1;
}
/* The last save, or the one before it: the last one may have been cut off, also between its two names. 2 = the one before. */
static int bring(part_t p[4])
{
    int a = read_one("sav", p), b = a > 0 ? 0 : read_one("old", p);
    return a > 0 ? 1 : b > 0 ? 2 : a < 0 || b < 0 ? -1 : 0;
}

/* ---- the game's side, on its main thread ---- */
static uint64_t of(CPU *c, const char *ns, const char *name) { return class_of(c, "Assembly-CSharp", ns, name); }
static uint64_t one(CPU *c, const char *ns, const char *name, const char *how) { return invoke(c, method_of(c, of(c, ns, name), how, 0), 0, NULL, NULL); }
static int yes(CPU *c, uint64_t o, const char *name, int unsure)
{
    int failed = 1; uint64_t b = o ? invoke(c, method_of(c, class_of_object(c, o), name, 0), o, NULL, &failed) : 0;
    return failed || !b ? unsure : *(uint8_t *)(uintptr_t)(b + 16) != 0;
}
static int none(CPU *c, uint64_t o, const char *name, uint64_t bits)
{
    API(class_get_field_from_name);
    return w64_call(c, f_class_get_field_from_name, 2, class_of_object(c, o), PTR(name)) && !(field(c, o, name) & bits);
}
/* All that is asked for here by name. The first that this version of the game does not have, NULL = all there. */
static const char *lacking(CPU *c)
{
    static const struct { const char *ns, *name, *what; int n; } need[] = {      /* n: how many arguments, -1 = a field */
        { "Last.Management", "SceneManager", "GetCurrentSubSceneManager", 0 }, { "", "FieldMap", "fieldController", -1 }, { "", "FieldMap", "IsGameUiOperable", 0 }, { "Last.Map", "FieldController", "player", -1 },
        { "Last.Entity.Field", "FieldPlayer", "get_IsMoving", 0 }, { "Last.Management", "TimerInstanceManager", "get_Instance", 0 }, { "Last.Management", "TimerInstanceManager", "<GrobalTimer>k__BackingField", -1 },
        { "Last.Interpreter", "Integrator", "working", -1 }, { "Last.Interpreter", "Integrator", "reservedScript", -1 }, { "Serial", "ProviderManager", "get_Instance", 0 }, { "Serial", "ProviderManager", "get_SpcialFlagProvider", 0 },
        { "Last.Management", "UserDataManager", "Instance", 0 }, { "Last.Management", "UserDataManager", "ToJSON", 1 }, { "Last.Management", "UserDataManager", "ConfigToJSON", 0 }, { "Last.Map", "SaveMapManager", "get_Instance", 0 },
        { "Last.Map", "SaveMapManager", "ToJson", 1 }, { "Last.Interpreter", "DataStorage", "get_Instance", 0 }, { "Last.Interpreter", "DataStorage", "Serialize", 0 }, { "Last.Management", "SaveSlotManager", "Instance", 0 },
        { "Last.Management", "SaveSlotManager", "GotoLoadSaveData", 1 }, { "Last.Management", "SaveSlotData", ".ctor", 0 }, { "Last.Management", "SaveSlotData", "set_UserData", 1 }, { "Last.Management", "SaveSlotData", "set_ConfigData", 1 },
        { "Last.Management", "SaveSlotData", "set_MapData", 1 }, { "Last.Management", "SaveSlotData", "set_DataStorage", 1 }, { "", "MainGame", "ChangeState", 2 }, { "System.Fade", "FadeManager", "FadeOut", 2 } };
    static char out[120];
    API(class_get_field_from_name);
    for (size_t i = 0; i < sizeof need / sizeof *need; i++) {
        uint64_t k = of(c, need[i].ns, need[i].name);
        if (k && (need[i].n < 0 ? w64_call(c, f_class_get_field_from_name, 2, k, PTR(need[i].what)) : method_of(c, k, need[i].what, need[i].n))) continue;
        snprintf(out, sizeof out, "%s.%s", need[i].name, need[i].what);
        return out;
    }
    return NULL;
}
static void off(const char *no) { w64_log("[quick] this game has no %s", no); lacks("quick"); turn(0); }
/* The game's own low sound for what cannot be. */
static void low(CPU *c)
{
    API(runtime_class_init); API(class_get_field_from_name); API(field_static_get_value);
    uint64_t k = of(c, "Last.Defaine.Audio", "SystemSeDefine"), f = k ? w64_call(c, f_class_get_field_from_name, 2, k, PTR("BeepId")) : 0, who = one(c, "Last.Management", "AudioManager", "get_Instance");
    int id = 0; float none = 0; void *a[4] = { &id, &none, &none, &none };
    if (!f || !who) return;
    w64_call(c, f_runtime_class_init, 1, k); w64_call(c, f_field_static_get_value, 2, f, PTR(&id));
    invoke(c, method_of(c, class_of_object(c, who), "PlaySe", 4), who, a, NULL);
}
/* Whether the game would open its menu here and now. Whatever cannot be asked counts as no; -1: it can never be asked. */
static int calm(CPU *c)
{
    if (game_state(c) != GS_PLAYER) return 0;
    uint64_t map = find_object(c, of(c, "", "FieldMap")), timers = one(c, "Last.Management", "TimerInstanceManager", "get_Instance"), scripts = find_object(c, of(c, "Last.Interpreter", "Integrator"));
    uint64_t all = one(c, "Serial", "ProviderManager", "get_Instance"), flags = all ? invoke(c, method_of(c, class_of_object(c, all), "get_SpcialFlagProvider", 0), all, NULL, NULL) : 0;
    uint64_t who = field(c, field(c, map, "fieldController"), "player");
    if (!map || !timers || !scripts || !flags || !who) return 0;
    if (!method_of(c, class_of_object(c, flags), "CanOpenFieldMenu", 0)) return -1;
    return none(c, timers, "<GrobalTimer>k__BackingField", ~0ull) && none(c, scripts, "working", 0xFF) && none(c, scripts, "reservedScript", ~0ull) &&
           yes(c, map, "IsGameUiOperable", 0) && yes(c, flags, "CanOpenFieldMenu", 0) && !yes(c, who, "get_IsMoving", 1);
}
static int save(CPU *c)
{
    API(gc_disable); API(gc_enable);
    uint8_t no = 0; void *a[1] = { &no }; uint64_t text[4], user, map, store; int ok;
    uint64_t t0 = w64_now_ns();
    w64_call(c, f_gc_disable, 0);                             /* (the texts are only held from here) */
    user = one(c, "Last.Management", "UserDataManager", "Instance"); map = one(c, "Last.Map", "SaveMapManager", "get_Instance"); store = one(c, "Last.Interpreter", "DataStorage", "get_Instance");
    ok = user && map && store;
    if (ok) {                                                 /* in the order of SaveSlotManager.Save */
        text[2] = invoke(c, method_of(c, class_of_object(c, map), "ToJson", 1), map, a, NULL);
        text[0] = invoke(c, method_of(c, class_of_object(c, user), "ToJSON", 1), user, a, NULL);
        text[1] = invoke(c, method_of(c, class_of_object(c, user), "ConfigToJSON", 0), user, NULL, NULL);
        text[3] = invoke(c, method_of(c, class_of_object(c, store), "Serialize", 0), store, NULL, NULL);
        ok = keep(text);                                      /* (one that could not be made is 0, and keep() wants all four) */
    }
    w64_call(c, f_gc_enable, 0);
    w64_log("[quick] %s in %.0f ms", ok ? "saved" : "NOT saved", (double)(w64_now_ns() - t0) / 1e6);
    return ok;
}
/* 1 = asked for, 0 = it could not be, and nothing has changed, -1 = it stopped on the way */
static int load(CPU *c, const part_t p[4])
{
    static const char *const set[4] = { "set_UserData", "set_ConfigData", "set_MapData", "set_DataStorage" };
    API(gc_disable); API(gc_enable); API(object_new); API(string_new_utf16);
    uint64_t k = of(c, "Last.Management", "SaveSlotData"), slots; int failed = 1, begun = 0;
    w64_call(c, f_gc_disable, 0);
    uint64_t o = k ? w64_call(c, f_object_new, 1, k) : 0;
    slots = one(c, "Last.Management", "SaveSlotManager", "Instance");
    if (o && slots) invoke(c, method_of(c, k, ".ctor", 0), o, NULL, &failed);
    for (int i = 0; i < 4 && !failed; i++) {
        void *a[1] = { (void *)(uintptr_t)w64_call(c, f_string_new_utf16, 2, PTR(p[i].s), (uint64_t)p[i].n) };
        invoke(c, method_of(c, k, set[i], 1), o, a, &failed);
    }
    void *a[1] = { (void *)(uintptr_t)o };
    if (!failed) begun = 1;
    if (begun) invoke(c, method_of(c, class_of_object(c, slots), "GotoLoadSaveData", 1), slots, a, &failed);
    w64_call(c, f_gc_enable, 0);
    w64_log("[quick] load: %s", failed ? "FAILED" : "asked");
    return !failed ? 1 : begun ? -1 : 0;
}
/* To the title, as the game's own menu does: a load that stopped half-way leaves the new save on the old map. */
static void to_title(CPU *c)
{
    int state = GS_TITLE, failed = 1; float t = 0.2f, black[5] = { 0, 0, 0, 1, 0 }; void *f[2] = { &t, black }, *a[2] = { &state, NULL };
    uint64_t fade = find_object(c, of(c, "System.Fade", "FadeManager")), game = find_object(c, of(c, "", "MainGame"));
    if (fade) invoke(c, method_of(c, class_of_object(c, fade), "FadeOut", 2), fade, f, &failed);
    if (game) invoke(c, method_of(c, class_of_object(c, game), "ChangeState", 2), game, a, &failed);
    w64_log("[quick] the load did not begin: to the title%s", failed ? ", REFUSED" : "");
}

/* Called each time the main thread looks for messages, once per frame. */
void w64_quick_poll(CPU *c)
{
    static uint64_t main_thread, asked, loading, leaving; static int inside, warm;
    if (g_on < 0) turn(-1);
    if (!g_on) return;
    if (!main_thread) main_thread = w64_thread_id();
    if (w64_thread_id() != main_thread || inside) return;
    if (warm < 300) { warm += api("il2cpp_domain_get") != 0; return; }          /* the engine has started by then */
    inside = 1;
    if (warm++ == 300) { const char *no = lacking(c); if (no) { off(no); inside = 0; return; } }
    pthread_mutex_lock(&g_mu);
    int wish = g_wish; g_wish = NOTHING;
    pthread_mutex_unlock(&g_mu);
    uint64_t t = w64_now_ns(); int said = -1, can;
    if (leaving) {
        int state = game_state(c);
        if (state == GS_TITLE || state < 0) { leaving = 0; g_shut = 0; }
        else if (t - leaving > ASK) { leaving = t; to_title(c); }
    } else if (loading) {
        if (game_state(c) != GS_PLAYER) { loading = 0; g_shut = 0; }            /* it has begun: the rest is the game's */
        else if (t - loading > STUCK) { loading = 0; leaving = t; said = QUICK_FAILED; to_title(c); }
    } else if (!wish) { }
    else if ((can = calm(c)) < 0) off("CanOpenFieldMenu");
    else if (!can) { asked = 0; said = QUICK_NOT_HERE; }
    else if (wish == SAVE) { asked = 0; said = save(c) ? QUICK_SAVED : QUICK_FAILED; }
    else {
        part_t p[4]; int is = bring(p);
        if (is <= 0) said = is ? QUICK_OTHER : QUICK_NONE;
        else if (!asked || t - asked > AGAIN) { asked = t; said = is == 2 ? QUICK_AGAIN_OLD : QUICK_AGAIN; }
        else {
            int did = load(c, p);
            asked = 0;
            if (did > 0) loading = t; else said = QUICK_FAILED;
            if (did < 0) { leaving = t; to_title(c); }
            g_shut = did != 0;
        }
        if (is > 0) drop(p);
    }
    if (said >= QUICK_NONE && said != QUICK_AGAIN_OLD) low(c);
    if (said >= 0 && w64_quick_said) w64_quick_said(said);
    inside = 0;
}
