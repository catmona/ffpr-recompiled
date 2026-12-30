/*
 * sound.c - the game's own sounds for what is touched on the second screen, if the player asks for it (Feel.java).
 *
 * "sound choice" is played in the next image or never, one in an image. For what happens by itself, often while the game still tells of it, the
 * app asks first whether the game listens to the player (w64_sound_listens), and moves and sounds only then. AudioManager.PlaySe is what the
 * game's own menus call, so its volume counts, and a pack that changes a sound changes it here too. The numbers of the sounds are the game's own:
 * SystemSeDefine has names for some; the others are the same in all six (table se_asset, loaded from the start).
 */
#include "managed.h"
#include <pthread.h>

#define SOON 250000000ull
#define TOLD (int)(sizeof k_sound / sizeof *k_sound)
static const struct { const char *name, *field; int id; } k_sound[] = {
    { "choice", "ChoiceId", 0 }, { "cancel", "CancelId", 0 }, { "beep", "BeepId", 0 }, { "save", "SaveComplete", 0 },
    { "open", NULL, 906 }, { "close", NULL, 907 }, { "alert", NULL, 908 }, { "found", NULL, 911 } };
enum { BATTLE_FIRST = 3, BATTLE_LAST = 6 };                  /* BattleController.BattleState: InBattle to Event; after them it is won, lost or left */

static pthread_mutex_t g_mu = PTHREAD_MUTEX_INITIALIZER;
static struct { int what; uint64_t at; } g_ask;              /* what + 1, 0 = nothing */
static struct { uint64_t asked, at; int is; } g_listens;     /* when the app asked last, and the last answer */
static volatile int g_any;

/* "choice" (any thread) */
void w64_sound_ask(const char *order)
{
    char name[16] = "";
    if (sscanf(order, "%15s", name) < 1) return;
    for (int i = 0; i < TOLD; i++) if (!strcmp(name, k_sound[i].name)) {
        pthread_mutex_lock(&g_mu);
        g_ask.what = i + 1; g_ask.at = w64_now_ns();
        g_any = 1;
        pthread_mutex_unlock(&g_mu);
    }
}
/* Whether the game listens to the player now (any thread). It is looked up while somebody asks: the first answer is no. */
int w64_sound_listens(void)
{
    uint64_t t = w64_now_ns();
    pthread_mutex_lock(&g_mu);
    int is = g_listens.is && t - g_listens.at <= SOON;
    g_listens.asked = t;
    g_any = 1;
    pthread_mutex_unlock(&g_mu);
    return is;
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
    static uint64_t main_thread; static int inside, gone, frame, faults, warm;
    if (!main_thread) main_thread = w64_thread_id();
    if (w64_thread_id() != main_thread || inside) return;
    if (warm < 300) {                                         /* the engine has started by then; what is touched before is not played later */
        warm += api("il2cpp_domain_get") != 0;
        if (!g_any) return;
        pthread_mutex_lock(&g_mu);
        g_ask.what = 0; g_any = 0;
        pthread_mutex_unlock(&g_mu);
        return;
    }
    if (!g_any) return;
    uint64_t t = w64_now_ns(); int what = -1, id, failed = 0, look;
    pthread_mutex_lock(&g_mu);
    if (g_ask.what && !gone && t - g_ask.at <= SOON) what = g_ask.what - 1;
    g_ask.what = 0;
    g_any = g_listens.asked && t - g_listens.asked <= SOON;
    look = g_any && ++frame % 6 == 0;
    pthread_mutex_unlock(&g_mu);
    if (what < 0 && !look) return;
    inside = 1;
    API(gc_disable); API(gc_enable);
    w64_call(c, f_gc_disable, 0);                             /* (what is asked for here is only held from here) */
    int is = listens(c);
    pthread_mutex_lock(&g_mu);
    g_listens.is = is; g_listens.at = t;
    pthread_mutex_unlock(&g_mu);
    if (is && what >= 0) {
        uint64_t k = of(c, "Last.Management", "AudioManager"), m = method_of(c, k, "get_Instance", 0), who = m ? invoke(c, m, 0, NULL, NULL) : 0, play = method_of(c, k, "PlaySe", 4);
        float none = 0; void *a[4] = { &id, &none, &none, &none };
        id = number(c, what);
        if (!play || !m || !id) { off(!play || !m ? "AudioManager.PlaySe" : k_sound[what].field); gone = 1; }
        else if (who) invoke(c, play, who, a, &failed);
        faults = failed ? faults + 1 : 0;
        if (faults == 3) { off("such sound"); gone = 1; }
    }
    w64_call(c, f_gc_enable, 0);
    inside = 0;
}
