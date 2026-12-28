/*
 * speed.c - fast-forward, if the player turns it on: while a button is held, on and off with a tap, and in battle.
 *
 * It is the game's own clock (Time.timeScale). The game sets it itself: 0 in its pauses, 1, and in battle 1 or, with
 * auto-battle, 1.5, on every frame. So ours goes in once per frame, before the engine looks at the clock, and a 0 stays.
 * The play time and the sound go by the real clock.
 *
 * W64_SPEED="<held> <tapped> <battle> <auto-battle> <button to hold> <button to tap>" (Speed.java): how many times as fast,
 * and XInput bits in hexadecimal, with 10000 = left trigger, 20000 = right trigger; with 20 in it, together with Select.
 * No game uses Select. The same button can do both: 0.35 s tell a tap from a hold.
 */
#include "managed.h"
#include <math.h>
#include <pthread.h>

#define SELECT 0x20u
#define LT 0x10000u
#define RT 0x20000u
#define TAP 350000000ull
#define FRAME (1 / 60.0f)
/* WHY: the game takes 0.24 s / entityMoveMagnification for a tile, and walk.c takes out the stop at half of it that some of its code waits for. */
#define TILE 0.24f
#define LONGER 1.8f
enum { HOLD, TAPPED, BATTLE, AUTO };                          /* the speeds */
enum { NEVER, FIELD, FIGHT };                                 /* where the party is: nothing speeds up in the first */
typedef struct {
    uint32_t button; int chord, holds, taps;
    int down, ours, late;                                     /* late: in battle a tap on a button of the game's is the game's */
    uint64_t since;
} hotkey_t;

static pthread_mutex_t g_mu = PTHREAD_MUTEX_INITIALIZER;      /* the buttons come on another thread */
static float g_speed[4];
static hotkey_t g_key[2]; static int g_nkey, g_on = -1, g_mode, g_tapped, g_away;
static volatile float g_shown;
int w64_speed_tiles;
void (*w64_speed_tapped)(float times);                        /* fast-forward goes on for the first time (the game's main thread) */

static int settings(void)
{
    unsigned key[2]; float *s = g_speed;
    const char *e = getenv("W64_SPEED");
    if (!e || sscanf(e, "%f %f %f %f %x %x", &s[0], &s[1], &s[2], &s[3], &key[0], &key[1]) != 6) return 0;
    for (int i = 0; i < 4; i++) if (!(s[i] >= 1 && s[i] <= 5)) { w64_log("[speed] not understood: %s", e); return 0; }
    for (int i = 0; i < 2; i++) {
        if (!(key[i] & ~SELECT)) continue;                    /* (no button for this) */
        hotkey_t *k = i && g_nkey && key[0] == key[1] ? &g_key[0] : &g_key[g_nkey++];
        k->button = key[i] & ~SELECT; k->chord = (key[i] & SELECT) != 0;
        if (i) k->taps = 1; else k->holds = 1;
    }
    w64_log("[speed] %s", e);
    return 1;
}
static void turn(int on) { pthread_mutex_lock(&g_mu); g_on = on < 0 ? settings() : on; pthread_mutex_unlock(&g_mu); }

/* What the pad says, before the game sees it (xinput.c): what is ours is taken out. */
void w64_speed_pad(uint16_t *buttons, uint8_t *lt, uint8_t *rt)
{
    uint32_t now = *buttons | (*lt >= 80 ? LT : 0) | (*rt >= 80 ? RT : 0);
    uint64_t t = w64_now_ns();
    pthread_mutex_lock(&g_mu);
    for (int i = 0; g_on > 0 && i < g_nkey; i++) {
        hotkey_t *k = &g_key[i];
        int down = (now & k->button) != 0;
        if (down && !k->down) {
            int mine = k->chord == ((now & SELECT) != 0);
            k->late = mine && !k->chord && g_mode == FIGHT;
            k->ours = !mine ? 0 : g_mode != NEVER ? 1 : k->chord ? -1 : 0;       /* -1: kept from the game, and does nothing */
            k->since = t;
            if (k->ours > 0 && k->taps && !k->holds && !k->late) g_tapped = !g_tapped;
        } else if (!down && k->down && k->ours > 0 && k->taps && k->holds && !k->late && t - k->since < TAP) g_tapped = !g_tapped;
        k->down = down;
        if (!down) k->ours = 0;
        if (!k->ours || k->late) continue;
        *buttons &= (uint16_t)~k->button;
        if (k->button & LT) *lt = 0;
        if (k->button & RT) *rt = 0;
    }
    pthread_mutex_unlock(&g_mu);
}

/* 1: the player or Android put the game away; 0: it is in front again, at its own speed. */
void w64_speed_away(int away)
{
    pthread_mutex_lock(&g_mu);
    g_away = away;
    g_tapped = 0;
    for (int i = 0; i < g_nkey; i++) if (g_key[i].ours > 0) g_key[i].ours = -1;
    pthread_mutex_unlock(&g_mu);
}
float w64_speed_shown(void) { return g_shown; }

/* How many times as fast; 0 = as the game wants it. */
static float wanted(int automatic, int *tapped)
{
    float s = 0; int held = 0;
    uint64_t t = w64_now_ns();
    pthread_mutex_lock(&g_mu);
    for (int i = 0; i < g_nkey; i++) {
        const hotkey_t *k = &g_key[i];
        held |= k->holds && k->ours > 0 && ((!k->taps && !k->late) || t - k->since >= TAP);
    }
    if (g_away || g_mode == NEVER) s = 0;
    else if (held) s = g_speed[HOLD];
    else if (g_tapped) { s = g_speed[TAPPED]; *tapped = 1; }
    else if (g_mode == FIGHT) s = g_speed[automatic ? AUTO : BATTLE] > (automatic ? 1.5f : 1.0f) ? g_speed[automatic ? AUTO : BATTLE] : 0;
    pthread_mutex_unlock(&g_mu);
    return s;
}

static float g_frame = FRAME;                                 /* seconds since the engine last looked at the clock */
static void frames(CPU *c)
{
    static uint64_t m_count, start, before; static int count = -1;
    if (!m_count && !(m_count = method_of(c, class_of(c, "UnityEngine.CoreModule", "UnityEngine", "Time"), "get_frameCount", 0))) return;
    int now = (int)w64_call(c, rd64(m_count), 1, m_count);
    uint64_t t = w64_now_ns();
    if (now != count) { start = before ? before : t; count = now; }
    before = t;
    g_frame = fmaxf(FRAME, (float)(t - start) / 1e9f);
}
static float real_at(uint64_t a) { uint32_t b = rd32(a); float f; memcpy(&f, &b, 4); return f; }
/* How long the coming frame may be for the game (seconds), so that the party is seen on the second half of each tile. The frame may turn out
 * LONGER times as long as the last one: from 60 images per second that is 30 ms, where the airship begins to skip without fast-forward too. */
static float longest(CPU *c)
{
    enum { SPEED, TILE_TIME, TIMER, WAY };
    static uint64_t m_shot; static uint32_t at[4]; static int looked;
    if (!looked) {
        static const char *const name[] = { "entityMoveMagnification", "moveTime", "moveTimer", "moveState" };
        looked = 1;
        API(class_get_field_from_name); API(field_get_offset);
        int all = 1;
        for (int i = 0; i < 4; i++) {
            uint64_t k = class_of(c, "Assembly-CSharp", "Last.Entity.Field", i == WAY ? "FieldPlayer" : "FieldEntity"), f = k ? w64_call(c, f_class_get_field_from_name, 2, k, PTR(name[i])) : 0;
            at[i] = f ? (uint32_t)w64_call(c, f_field_get_offset, 1, f) : 0;
            all &= at[i] != 0;
        }
        if (all) m_shot = method_of(c, class_of(c, "Assembly-CSharp", "Last.Map", "MapScreenShotProcedure"), "get_Instance", 0);
        if (!m_shot) w64_log("[speed] the party's steps are not found: as fast as the airship may go");
    }
    float rounded = w64_speed_tiles == 80 ? 1 / 240.0f : 0;   /* (walk.c rounds the frame to 1/120 s) */
    uint64_t who = m_shot ? field(c, field(c, invoke(c, m_shot, 0, NULL, NULL), "fieldController"), "player") : 0;
    float speed = who ? real_at(who + at[SPEED]) : 0, tile = who ? real_at(who + at[TILE_TIME]) : 0, timer = who ? real_at(who + at[TIMER]) : 0;
    if (tile > 0 && timer < tile / 2) return (tile - timer - rounded) / LONGER;
    if (!(speed > 0)) speed = 4;                              /* (the airship: nothing is faster) */
    float next = TILE / speed;
    if (who && !rd32(who + at[WAY])) next *= 0.49f;           /* (on foot a run may begin in this very frame: its tiles are half as long, and at 150% a little less) */
    next = (next - rounded) / LONGER;
    return tile > 0 ? fmaxf(next, (tile - timer) * 1.2f) : next;                 /* (it was seen: to its end, also if the frame is a little shorter) */
}

static float now_of(CPU *c, uint64_t m) { w64_call(c, rd64(m), 1, m); return c->xmm[0].f32[0]; }
static void set_to(CPU *c, uint64_t m, float s)
{
    uint64_t a[2] = { 0, m };
    memcpy(&a[0], &s, 4);
    w64_callv(c, rd64(m), 2, a, 1);
}

/* Called each time the main thread looks for messages, once per frame: after the game's turn and before the engine's clock. */
void w64_speed_poll(CPU *c)
{
    static uint64_t main_thread, m_get, m_set, m_time, m_ui, m_auto, m_timers, m_timer, m_state; static int inside, warm, frame, automatic, ours, told, state = -1, loud = -1;
    static float last, t0_game, usual, wish; static uint64_t t0;
    if (g_on < 0) turn(-1);
    if (!g_on) return;
    if (!main_thread) main_thread = w64_thread_id();
    if (w64_thread_id() != main_thread || inside) return;
    if (warm < 300) { warm += api("il2cpp_domain_get") != 0; return; }          /* the engine has started by then */
    inside = 1;
    if (!m_get) {
        static const struct { uint64_t *to; const char *assembly, *ns, *name, *method; int n; } need[] = {
            { &m_get, "UnityEngine.CoreModule", "UnityEngine", "Time", "get_timeScale", 0 }, { &m_set, "UnityEngine.CoreModule", "UnityEngine", "Time", "set_timeScale", 1 },
            { &m_time, "UnityEngine.CoreModule", "UnityEngine", "Time", "get_time", 0 }, { &m_ui, "Assembly-CSharp", "Last.UI", "BattleUIManager", "get_Instance", 0 },
            { &m_auto, "Assembly-CSharp", "Last.UI", "BattleUIManager", "IsAuto", 0 }, { &m_timers, "Assembly-CSharp", "Last.Management", "TimerInstanceManager", "get_Instance", 0 },
            { &m_timer, "Assembly-CSharp", "Last.Management", "TimerInstanceManager", "get_GrobalTimer", 0 },     /* (the game's spelling) */
            { &m_state, "Assembly-CSharp", "Last.Management", "SceneManager", "GetCurrentSubSceneManager", 0 } };
        for (size_t i = 0; i < sizeof need / sizeof *need; i++) {
            *need[i].to = method_of(c, class_of(c, need[i].assembly, need[i].ns, need[i].name), need[i].method, need[i].n);
            if (!*need[i].to) { w64_log("[speed] no %s.%s", need[i].name, need[i].method); lacks("speed"); turn(0); inside = 0; return; }
        }
        loud = getenv("W64_SPEED_LOG") != NULL;
    }
    if (frame++ % 3 == 0) {
        state = game_state(c);
        int mode = state == GS_BATTLE ? FIGHT : state == GS_MAP || state == GS_READY || state == GS_PLAYER || state == GS_RIDE || state == GS_MESSAGE || state == GS_EVENT ? FIELD : NEVER;
        uint64_t o = mode != NEVER ? invoke(c, m_timers, 0, NULL, NULL) : 0;
        if (o && w64_call(c, rd64(m_timer), 2, o, m_timer)) mode = NEVER;       /* a time limit is running */
        o = mode == FIGHT ? invoke(c, m_ui, 0, NULL, NULL) : 0;
        automatic = o && (w64_call(c, rd64(m_auto), 2, o, m_auto) & 0xFF);
        pthread_mutex_lock(&g_mu);
        g_mode = mode;
        pthread_mutex_unlock(&g_mu);
    }
    int tapped = 0;
    float now = now_of(c, m_get), want = wanted(automatic, &tapped), shown = want;
    if (w64_speed_tiles) frames(c);
    if (w64_speed_tiles && want > 0 && g_mode == FIELD) {
        float most = fmaxf(1, fminf(want, longest(c) / g_frame));
        usual = wish == want ? usual + (most - usual) / 32 : most;
        wish = want;
        want = most;
        if (usual < shown - 0.05f) shown = fabsf(usual - g_shown) < 0.1f ? g_shown : roundf(usual * 10) / 10;
    } else wish = 0;
    if (now > 0) {                                            /* (0 = the game has stopped its clock) */
        if (want > 0) { if (now != want) set_to(c, m_set, want); last = want; ours = 1; }
        else if (ours) { if (now == last) set_to(c, m_set, automatic ? 1.5f : 1.0f); ours = 0; }
    }
    g_shown = shown;
    if (tapped && !told) { told = 1; if (w64_speed_tapped) w64_speed_tapped(shown); }
    if (loud > 0 && w64_now_ns() - t0 >= 5000000000ull) {
        uint64_t t = w64_now_ns(); float g = now_of(c, m_time);
        if (t0) w64_log("[speed] state %d, asked %.3g, clock at %.3g: %.2f seconds of the game per second", state, (double)want, (double)now, (double)(g - t0_game) / ((double)(t - t0) / 1e9));
        t0 = t; t0_game = g;
    }
    inside = 0;
}
