/*
 * sound.c - the game's own sounds for what is touched on the second screen, if the player asks for it (Feel.java).
 *
 * "sound choice" is played in the next image or never; "sound found late" is for something that happens by itself, often while the game still
 * tells of it: it waits until the game listens to the player again, for LONGEST at most. One sound in an image. AudioManager.PlaySe is what the
 * game's own menus call, so its volume counts, and a pack that changes a sound changes it here too. The numbers of the sounds are the game's own:
 * SystemSeDefine has names for some; the others are the same in all six (table se_asset, loaded from the start).
 */
#include "managed.h"
#include <pthread.h>

#define LONGEST 15000000000ull
#define SOON 250000000ull
#define TOLD (int)(sizeof k_sound / sizeof *k_sound)
static const struct { const char *name, *field; int id; } k_sound[] = {
    { "choice", "ChoiceId", 0 }, { "cancel", "CancelId", 0 }, { "beep", "BeepId", 0 }, { "save", "SaveComplete", 0 },
    { "open", NULL, 906 }, { "close", NULL, 907 }, { "alert", NULL, 908 }, { "found", NULL, 911 } };
enum { BATTLE_FIRST = 3, BATTLE_LAST = 6 };                  /* BattleController.BattleState: InBattle to Event; after them it is won, lost or left */

static pthread_mutex_t g_mu = PTHREAD_MUTEX_INITIALIZER;
static struct { int what; uint64_t at; } g_ask[2];           /* what + 1, 0 = nothing; 1: the one that waits */
static volatile int g_any;

/* "choice", "found late" (any thread) */
void w64_sound_ask(const char *order)
{
    char name[16] = "", when[8] = "";
    if (sscanf(order, "%15s %7s", name, when) < 1) return;
    for (int i = 0; i < TOLD; i++) if (!strcmp(name, k_sound[i].name)) {
        int late = !strcmp(when, "late");
        pthread_mutex_lock(&g_mu);
        g_ask[late].what = i + 1; g_ask[late].at = w64_now_ns();
        g_any = 1;
        pthread_mutex_unlock(&g_mu);
    }
}
static uint64_t of(CPU *c, const char *ns, const char *name)
{
    uint64_t k = class_of(c, "Assembly-CSharp", ns, name);
    return k ? k : class_of(c, "Assembly-CSharp-firstpass", ns, name);
}
static int number(CPU *c, int what)
{
    API(runtime_class_init); API(class_get_field_from_name); API(field_static_get_value);
    if (!k_sound[what].field) return k_sound[what].id;
    uint64_t k = of(c, "Last.Defaine.Audio", "SystemSeDefine"), f = k ? w64_call(c, f_class_get_field_from_name, 2, k, PTR(k_sound[what].field)) : 0;
    int id = 0;
    if (!f) return 0;
    w64_call(c, f_runtime_class_init, 1, k); w64_call(c, f_field_static_get_value, 2, f, PTR(&id));
    return id;
}
/* The player walks, is in a menu or fights. Not: a place that opens, a scene, somebody who talks, the game's pause, the end of a battle. */
static int listens(CPU *c)
{
    static uint64_t clock;
    int state = game_state(c);
    if (state == GS_MENU) return 1;
    if (state != GS_PLAYER && state != GS_RIDE && state != GS_BATTLE) return 0;
    if (!clock) clock = method_of(c, class_of(c, "UnityEngine.CoreModule", "UnityEngine", "Time"), "get_timeScale", 0);
    if (!clock) return 0;
    c->xmm[0].u64[0] = 0;
    w64_call(c, rd64(clock), 1, clock);
    if (c->xmm[0].f32[0] <= 0) return 0;
    if (state != GS_BATTLE) return 1;
    uint64_t machine = field(c, find_object(c, of(c, "Last.Battle", "BattleController")), "stateMachine");
    uint64_t box = machine ? invoke(c, method_of(c, class_of_object(c, machine), "get_Current", 0), machine, NULL, NULL) : 0;
    int now = box ? (int)rd32(box + 16) : -1;
    return now >= BATTLE_FIRST && now <= BATTLE_LAST;
}
static void off(const char *no) { w64_log("[sound] this game has no %s", no); lacks("feel"); }

/* Called each time the main thread looks for messages: once per frame. */
void w64_sound_poll(CPU *c)
{
    static uint64_t main_thread, played; static int inside, gone, frame, faults;
    if (!main_thread) main_thread = w64_thread_id();
    if (!g_any || gone || w64_thread_id() != main_thread || inside) return;
    uint64_t t = w64_now_ns(); int what = -1, id, failed = 0, late;
    pthread_mutex_lock(&g_mu);
    if (g_ask[0].what && t - g_ask[0].at > SOON) g_ask[0].what = 0;
    if (g_ask[1].what && t - g_ask[1].at > LONGEST) g_ask[1].what = 0;
    late = !g_ask[0].what;
    if (g_ask[late].what && !(late && (t - played < SOON || ++frame % 6))) what = g_ask[late].what - 1;
    if (!late) g_ask[0].what = 0;
    g_any = g_ask[0].what || g_ask[1].what;
    pthread_mutex_unlock(&g_mu);
    if (what < 0) return;
    inside = 1;
    API(gc_disable); API(gc_enable);
    w64_call(c, f_gc_disable, 0);                             /* (what is asked for here is only held from here) */
    if (listens(c)) {
        uint64_t k = of(c, "Last.Management", "AudioManager"), m = method_of(c, k, "get_Instance", 0), who = m ? invoke(c, m, 0, NULL, NULL) : 0, play = method_of(c, k, "PlaySe", 4);
        float none = 0; void *a[4] = { &id, &none, &none, &none };
        id = number(c, what);
        if (!play || !m || !id) { off(!play || !m ? "AudioManager.PlaySe" : k_sound[what].field); gone = 1; }
        else if (who) { invoke(c, play, who, a, &failed); played = t; }
        if (failed && ++faults == 3) { off("such sound"); gone = 1; }
        if (late) { pthread_mutex_lock(&g_mu); if (g_ask[1].what == what + 1) g_ask[1].what = 0; pthread_mutex_unlock(&g_mu); }
    }
    w64_call(c, f_gc_enable, 0);
    inside = 0;
}
