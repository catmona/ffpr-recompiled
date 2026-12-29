/*
 * show.c - while a button is held, a mark on everything that can be opened, read or talked to, if the player asks for it.
 *
 * The mark is the game's own: the one that comes up over a thing (FieldInteractiveIcon) when the party stands before it. Each frame
 * InteractiveTargetObserver.SearchInteractiveArea tells every thing on the map that the party is near (NearTarget: the mark comes, if there
 * is something to do) or that it has left (LeaveTaret, spelled like this in the game: it goes). While the button is held, a thing that is
 * told that the party has left does what it does when the party comes. Nothing else changes: what a press of the action button reaches is
 * still worked out from where the party stands and looks.
 *
 * Hidden passages have a choice of their own: the games keep the tiles of each as a HiddenPassageGroup and show it while the party walks
 * in it. The maps of I and II have none.
 *
 * W64_SHOW="<button> <passages>": XInput bits in hexadecimal, with 10000 = left trigger, 20000 = right trigger; with 20 in it, together
 * with Select, and 20 alone is Select. The second is 1 for the passages too.
 */
#include "managed.h"
#include <pthread.h>

#define SELECT 0x20u
/* WHY: Il2CppClass of metadata 24 as Unity 2019.4 lays it out; tell() wants to find the method there before it changes anything. */
#define VTABLE_COUNT 0x122
#define VTABLE 0x130
#define KINDS 16

static pthread_mutex_t g_mu = PTHREAD_MUTEX_INITIALIZER;      /* the buttons come on another thread */
static uint32_t g_key; static int g_passages, g_on = -1, g_down, g_field;
static int g_ours;                                            /* 1: held; -1: kept from the game until it is let go, and does nothing */

static int settings(void)
{
    const char *e = getenv("W64_SHOW"); unsigned key = 0, passages = 0;
    if (!e || sscanf(e, "%x %u", &key, &passages) != 2 || !key) return 0;
    g_key = key; g_passages = passages != 0;
    w64_log("[show] %s", e);
    return 1;
}
static void turn(int on) { pthread_mutex_lock(&g_mu); g_on = on < 0 ? settings() : on; g_ours = 0; pthread_mutex_unlock(&g_mu); }

/* What the pad says, before the game sees it (xinput.c): what is ours is taken out. Only a press on the map is. */
void w64_show_pad(uint16_t *buttons, uint8_t *lt, uint8_t *rt)
{
    uint32_t now = *buttons | (*lt >= 80 ? 0x10000u : 0) | (*rt >= 80 ? 0x20000u : 0);
    pthread_mutex_lock(&g_mu);
    if (g_on > 0) {
        uint32_t key = g_key == SELECT ? SELECT : g_key & ~SELECT;
        int down = (now & key) != 0;
        if (down && !g_down) g_ours = g_field && !(now & SELECT) == !(g_key & SELECT);
        g_down = down;
        if (!down) g_ours = 0;
        if (g_ours) {
            *buttons &= (uint16_t)~key;
            if (key & 0x10000u) *lt = 0;
            if (key & 0x20000u) *rt = 0;
        }
    }
    pthread_mutex_unlock(&g_mu);
}

/* ---- the things: which class answers LeaveTaret in which way (the game's main thread) ---- */
static struct { uint64_t klass, at, code, method; } g_kind[KINDS]; static int g_kinds;
static void tell(CPU *c, uint64_t k)
{
    for (int i = 0; i < g_kinds; i++) if (g_kind[i].klass == k) return;
    uint64_t near = method_of(c, k, "NearTarget", 1), leave = method_of(c, k, "LeaveTaret", 0), at = k + VTABLE;
    if (!near || !leave || g_kinds == KINDS) return;
    int n = rd16(k + VTABLE_COUNT), i = 0;
    while (i < n && i < 1024 && (rd64(at + 16 * (uint64_t)i + 8) != leave || rd64(at + 16 * (uint64_t)i) != rd64(leave))) i++;
    if (i == n || i == 1024) { w64_log("[show] %s is laid out in another way", class_name(c, k)); return; }
    at += 16 * (uint64_t)i;
    g_kind[g_kinds].klass = k; g_kind[g_kinds].at = at; g_kind[g_kinds].code = rd64(at); g_kind[g_kinds++].method = leave;
    wr64(at, rd64(near)); wr64(at + 8, near);
}
static void as_before(void)
{
    for (int i = 0; i < g_kinds; i++) { wr64(g_kind[i].at, g_kind[i].code); wr64(g_kind[i].at + 8, g_kind[i].method); }
    g_kinds = 0;
}
static uint64_t field_map(CPU *c)
{
    static uint64_t m;
    if (!m) m = method_of(c, class_of(c, "Assembly-CSharp", "Last.Map", "MapScreenShotProcedure"), "get_Instance", 0);
    return field(c, invoke(c, m, 0, NULL, NULL), "fieldController");
}
/* The marks of all that is on the map: from now on, or no longer. */
static void things(CPU *c, uint64_t map, int on)
{
    uint64_t seeker = field(c, map, "interactiveTargetObserver"), list = field(c, seeker, "interactiveEntityList"), it = field(c, list, "_items"), before = field(c, seeker, "interactiveTargetEntity");
    int n = it ? (int)(uint32_t)field(c, list, "_size") : 0;
    if (!on) as_before();
    for (int i = 0; i < n && i < (int)rd32(it + 24); i++) {
        uint64_t o = rd64(it + 32 + 8 * (uint64_t)i);
        if (!o) continue;
        if (on) tell(c, class_of_object(c, o));
        else if (o != before) invoke(c, method_of(c, class_of_object(c, o), "LeaveTaret", 0), o, NULL, NULL);
    }
}

/* ---- the hidden passages ---- */
/* Whether the game itself shows this one: the party is in it. V counts in bits, as one of its abilities shows them too. */
static int its_own(CPU *c, uint64_t passages, int group)
{
    API(class_get_field_from_name);
    static int bits = -1;
    if (bits < 0) bits = w64_call(c, f_class_get_field_from_name, 2, class_of_object(c, passages), PTR("currentGroupEnable")) != 0;
    int now = (int)(uint32_t)field(c, passages, bits ? "currentGroupEnable" : "currentGroupIndex");
    return bits ? now > 0 && group > 0 && group < 31 && now >> (group - 1) & 1 : now == group;
}
static void passages(CPU *c, uint64_t map, int on)
{
    uint64_t all = field(c, map, "hiddenPassageController"), d = field(c, all, "currentHiddenPassageGroupList"), e = field(c, d, "entries");
    int n = e ? (int)(uint32_t)field(c, d, "count") : 0;
    for (int i = 0; i < n && i < (int)rd32(e + 24); i++) {    /* { hash, next, key, value } */
        uint64_t x = e + 32 + 24 * (uint64_t)i, group = rd64(x + 16), tiles = (int)rd32(x) >= 0 ? field(c, group, "mapTileUVDatas") : 0;
        uint64_t tile = tiles && rd32(tiles + 24) ? rd64(tiles + 32) : 0;
        if (!tile) continue;
        int seen = (field(c, tile, "canAnimation") & 0xFF) != 0;
        if (on ? !seen : seen && !its_own(c, all, (int)rd32(x + 8))) invoke(c, method_of(c, class_of_object(c, group), on ? "Show" : "Hide", 0), group, NULL, NULL);
    }
}
/* The game hides the others when a step into a passage is over, and until then does not say which one it is. */
static int walking(CPU *c, uint64_t map)
{
    uint64_t who = field(c, map, "player"), box = who ? invoke(c, method_of(c, class_of_object(c, who), "get_IsMoving", 0), who, NULL, NULL) : 0;
    return box && *(uint8_t *)(uintptr_t)(box + 16);
}

/* The first that this version of the game does not have, NULL = all there. */
static const char *lacking(CPU *c)
{
    static const struct { const char *ns, *name, *what; int n, passages; } need[] = {        /* n: how many arguments, -1 = a field */
        { "Last.Management", "SceneManager", "GetCurrentSubSceneManager", 0, 0 }, { "Last.Map", "MapScreenShotProcedure", "get_Instance", 0, 0 }, { "Last.Map", "MapScreenShotProcedure", "fieldController", -1, 0 },
        { "Last.Map", "FieldController", "interactiveTargetObserver", -1, 0 }, { "Last.Map", "InteractiveTargetObserver", "interactiveEntityList", -1, 0 }, { "Last.Map", "InteractiveTargetObserver", "interactiveTargetEntity", -1, 0 },
        { "Last.Entity.Field", "FieldNonPlayer", "NearTarget", 1, 0 }, { "Last.Entity.Field", "FieldNonPlayer", "LeaveTaret", 0, 0 }, { "Last.Entity.Field", "FieldTresureBox", "NearTarget", 1, 0 }, { "Last.Entity.Field", "FieldTresureBox", "LeaveTaret", 0, 0 },
        { "Last.Map", "FieldController", "hiddenPassageController", -1, 1 }, { "Last.Map", "HiddenPassageController", "currentHiddenPassageGroupList", -1, 1 }, { "Last.Map", "HiddenPassageGroup", "mapTileUVDatas", -1, 1 }, { "", "MapTileUVData", "canAnimation", -1, 1 },
        { "Last.Map", "HiddenPassageGroup", "Show", 0, 1 }, { "Last.Map", "HiddenPassageGroup", "Hide", 0, 1 }, { "Last.Entity.Field", "FieldPlayer", "get_IsMoving", 0, 1 } };
    API(class_get_field_from_name);
    for (size_t i = 0; i < sizeof need / sizeof *need; i++) {
        uint64_t k = class_of(c, "Assembly-CSharp", need[i].ns, need[i].name);
        if (k && (need[i].n < 0 ? w64_call(c, f_class_get_field_from_name, 2, k, PTR(need[i].what)) : method_of(c, k, need[i].what, need[i].n))) continue;
        if (!need[i].passages) return need[i].what;
        if (g_passages) w64_log("[show] no %s.%s: without the passages", need[i].name, need[i].what);
        g_passages = 0;
    }
    return NULL;
}

/* Called each time the main thread looks for messages, once per frame. */
void w64_show_poll(CPU *c)
{
    static uint64_t main_thread; static int inside, warm, frame, shown, opened;
    if (g_on < 0) turn(-1);
    if (!g_on) return;
    if (!main_thread) main_thread = w64_thread_id();
    if (w64_thread_id() != main_thread || inside) return;
    if (warm < 300) { warm += api("il2cpp_domain_get") != 0; return; }          /* the engine has started by then */
    inside = 1;
    if (warm++ == 300) { const char *no = lacking(c); if (no) { w64_log("[show] this game has no %s", no); lacks("show"); turn(0); inside = 0; return; } }
    if (warm > 1000) warm = 301;
    pthread_mutex_lock(&g_mu);
    int held = g_ours > 0;
    pthread_mutex_unlock(&g_mu);
    if (!shown && !held && !opened && ++frame % 4) { inside = 0; return; }
    int state = game_state(c), field_now = state == GS_PLAYER;
    pthread_mutex_lock(&g_mu);
    g_field = field_now;
    if (!field_now && g_ours && state != GS_MAP && state != GS_READY) g_ours = -1;      /* (through a door it goes on) */
    pthread_mutex_unlock(&g_mu);
    if (state == GS_MAP || state < 0 || state == GS_TITLE) {  /* the things of this map are gone; not always its passages: after a battle it is the same one */
        as_before(); shown = 0;
        if (state != GS_MAP) opened = 0;
    }
    else if (!field_now) { if (shown) things(c, field_map(c), shown = 0); }
    else if (held) {
        uint64_t map = field_map(c);
        if (!shown || ++frame % 30 == 0) things(c, map, shown = 1);             /* (somebody may have come) */
        if (g_passages) { passages(c, map, 1); opened = 1; }
    } else if (shown || opened) {
        uint64_t map = field_map(c);
        if (shown) things(c, map, shown = 0);
        if (opened && !walking(c, map)) { passages(c, map, 0); opened = 0; }
    }
    inside = 0;
}
