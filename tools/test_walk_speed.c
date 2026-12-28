/*
 * test_walk_speed.c - test_walk.sh: fast-forward (runtime/src/speed.c) with the walking speeds of runtime/src/walk.c, without a game.
 *
 * A party walks, runs, sails and flies over tiles as FieldEntity.UpdateEntity does it with the bytes of walk.c, and begins and ends to
 * run at any moment. Every tile must be seen in one frame at least at half of it or later and before its end, at any speed and with frames
 * of 14 to 29 ms, whether the game waits for the next image before it looks for messages or after it (then speed.c only knows how long
 * the last frame was), and with single frames of up to 29 ms among those of 60 images per second. Then the speed at 60 images per second,
 * and that the second screen says it. Exit 0 only if every check passes.
 */
#define W64_MANAGED_H
#include "../runtime/src/walk.c" /* for g_sites */
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#define PTR(p) ((uint64_t)(uintptr_t)(p))
#define API(n) uint64_t f_##n = api("il2cpp_" #n)
enum { GS_MAP = 1, GS_READY = 2, GS_PLAYER = 3, GS_RIDE = 4, GS_MENU = 5, GS_MESSAGE = 8, GS_EVENT = 12, GS_BATTLE = 13, GS_TITLE = 14 };
enum { AT_TILE = 0x70, AT_TIMER = 0x74, AT_SPEED = 0xA4, AT_WAY = 0x190 };

typedef struct { uint64_t code; const char *name; } method_t;
static method_t g_m[64];
static int g_nm, g_state = GS_PLAYER, g_count;
static uint64_t g_ns = 1000000000, g_read;
static float g_clock = 1;
static _Alignas(8) uint8_t g_player[0x200];

static uint64_t method(const char *name)
{
    for (int i = 0; i < g_nm; i++) if (!strcmp(g_m[i].name, name)) return PTR(&g_m[i]);
    if (g_nm == 64) { puts("FAILED: too many methods"); exit(1); }
    g_m[g_nm].code = PTR(&g_m[g_nm]);
    g_m[g_nm].name = name;
    return PTR(&g_m[g_nm++]);
}
void w64_log(const char *f, ...) { (void)f; }
uint64_t w64_thread_id(void) { return 1; }
uint64_t w64_now_ns(void) { return g_ns; }
static uint64_t api(const char *name) { return method(name); }
static uint64_t class_of(CPU *c, const char *a, const char *ns, const char *name) { (void)c; (void)a; (void)ns; return PTR(name); }
static uint64_t method_of(CPU *c, uint64_t k, const char *name, int n) { (void)c; (void)k; (void)n; return method(name); }
static uint64_t invoke(CPU *c, uint64_t m, uint64_t o, void **a, int *f) { (void)c; (void)m; (void)o; (void)a; (void)f; return 1; }
static uint64_t field(CPU *c, uint64_t o, const char *name) { (void)c; (void)o; return strcmp(name, "player") ? 1 : PTR(g_player); }
static int game_state(CPU *c) { (void)c; return g_state; }
static void lacks(const char *what) { printf("FAILED: no %s\n", what); exit(1); }
uint64_t w64_call(CPU *c, uint64_t fn, int n, ...)
{
    const char *s = ((method_t *)(uintptr_t)fn)->name;
    uint64_t a[2] = { 0, 0 };
    va_list v;
    va_start(v, n);
    for (int i = 0; i < n && i < 2; i++) a[i] = va_arg(v, uint64_t);
    va_end(v);
    if (!strcmp(s, "get_timeScale")) c->xmm[0].f32[0] = g_clock;
    else if (!strcmp(s, "get_frameCount")) return (uint64_t)g_count;
    else if (!strcmp(s, "il2cpp_field_get_offset")) return a[0];
    else if (!strcmp(s, "il2cpp_class_get_field_from_name")) {
        const char *f = (const char *)(uintptr_t)a[1];
        return !strcmp(f, "moveTime") ? AT_TILE : !strcmp(f, "moveTimer") ? AT_TIMER : !strcmp(f, "entityMoveMagnification") ? AT_SPEED : !strcmp(f, "moveState") ? AT_WAY : 0;
    }
    return 0;
}
uint64_t w64_callv(CPU *c, uint64_t fn, int n, const uint64_t *a, unsigned mask) { (void)c; (void)fn; (void)n; (void)mask; memcpy(&g_clock, a, 4); return 0; }

#include "../runtime/src/speed.c"

enum { ON_FOOT, RUNS, FLIES, SAILS };
static float g_foot, g_run, g_tile, g_timer;
static double g_game;
static int g_after, g_option, g_saw, g_tiles, g_skipped;

static float of_site(uint32_t rva)
{
    float f = 0;
    for (size_t i = 0; i < sizeof g_sites / sizeof *g_sites; i++)
        if (g_sites[i].rva == rva) memcpy(&f, (g_option == 60 ? g_sites[i].opt60 : g_option == 80 ? g_sites[i].opt80 : g_sites[i].opt120) + 6, 4);
    if (!(f > 0)) { printf("FAILED: no speed at %#x\n", (unsigned)rva); exit(1); }
    return f;
}
static void go(int way)
{
    float f = way == ON_FOOT ? g_foot : way == FLIES ? 4 : g_run;
    memcpy(g_player + AT_WAY, &way, 4);
    memcpy(g_player + AT_SPEED, &f, 4);
}
static void step(float dt)
{
    if (g_tile == 0) {
        float f;
        memcpy(&f, g_player + AT_SPEED, 4);
        g_tile = 0.24f / f;
        g_timer = 0;
        g_saw = 0;
    }
    g_timer += g_option == 80 ? rintf(dt * 120) / 120 : dt;
    if (g_timer >= g_tile) {
        g_tiles++;
        g_skipped += !g_saw;
        g_tile = 0;
    } else if (g_timer >= g_tile / 2) g_saw = 1;
    if (g_tile == 0) g_timer = 0;
    memcpy(g_player + AT_TILE, &g_tile, 4);
    memcpy(g_player + AT_TIMER, &g_timer, 4);
}
/* The game looks for messages twice, reads the clock, and only then the player's hand changes the way of moving. */
static void frame(CPU *c, uint64_t ns, int way)
{
    uint64_t wait = g_after ? ns - 3000000 : 0;
    g_ns += ns - wait - 200000;
    w64_speed_poll(c);
    g_ns += 200000;
    w64_speed_poll(c);
    g_ns += wait;
    float dt = (float)(g_ns - g_read) / 1e9f * g_clock;
    g_read = g_ns;
    g_game += dt;
    g_count++;
    go(way);
    step(dt);
}

int main(void)
{
    static CPU c;
    static const int options[] = { 60, 80, 120 };
    static const float times[] = { 1.5f, 2, 3, 5 }, goes[3][4] = { { 4.64f, 4.37f, 2, 4.37f }, { 4.26f, 3.39f, 1.89f, 3.39f }, { 2.79f, 2.15f, 2, 2.15f } };
    static char set[] = "W64_SPEED=5 3 5 5 20000 20000";
    int bad = 0;
    putenv(set);
    g_read = g_ns;
    for (int o = 0; o < 3; o++) {
        w64_speed_tiles = g_option = options[o];
        g_foot = of_site(0xE91C71u);
        g_run = of_site(0xE91C5Bu);
        go(ON_FOOT);
        for (int i = 0; i < 400; i++) frame(&c, 16666667, ON_FOOT);
        g_tapped = 1;
        for (g_after = 0; g_after < 2; g_after++) for (int t = 0; t < 4; t++) for (int way = 0; way < 4; way++) for (int ms = 13; ms <= 29; ms++) {
            int alone = ms == 13;                              /* single long frames */
            g_speed[TAPPED] = times[t];
            for (int i = 0; i < 30; i++) frame(&c, 16666667, way);
            g_tiles = g_skipped = 0;
            for (int i = 0; i < 1500; i++) {
                uint64_t ns = alone ? (rand() % 8 ? 16666667 : (uint64_t)(17 + rand() % 13) * 1000000) : (uint64_t)(ms * 1000000 + rand() % 2000 * 1000 - 1000000);
                int now = alone ? way : way == RUNS && rand() % 5 == 0 ? ON_FOOT : way == ON_FOOT && rand() % 5 == 0 ? RUNS : way;
                frame(&c, ns, now);
            }
            if (g_tiles < 50 || g_skipped) { bad++; printf("FAILED: option %d, %gx, way %d, %d ms, waits %s: %d of %d tiles skipped\n", g_option, (double)times[t], way, ms, g_after ? "after" : "before", g_skipped, g_tiles); }
        }
        g_after = 0;
        g_speed[TAPPED] = 5;
        for (int way = 0; way < 4; way++) {
            for (int i = 0; i < 300; i++) frame(&c, 16666667, way);
            double from = g_game;
            uint64_t since = g_ns;
            g_tiles = 0;
            for (int i = 0; i < 600; i++) frame(&c, 16666667, way);
            float real = (float)((g_game - from) / ((double)(g_ns - since) / 1e9));
            printf("option %d, way %d: %.2fx, %d tiles in 10 s; the screen says %g\n", g_option, way, (double)real, g_tiles, (double)w64_speed_shown());
            if (fabsf(real - goes[o][way]) > 0.06f || fabsf(real - w64_speed_shown()) > 0.16f) { bad++; printf("FAILED: not %g\n", (double)goes[o][way]); }
        }
        g_state = GS_BATTLE;
        for (int i = 0; i < 10; i++) frame(&c, 16666667, ON_FOOT);
        if (g_clock != 5 || w64_speed_shown() != 5) { bad++; printf("FAILED: option %d: %g in battle, not 5\n", g_option, (double)g_clock); }
        g_state = GS_PLAYER;
        g_tapped = 0;
    }
    puts(bad ? "FAILED" : "fast-forward skips no tile: OK");
    return bad != 0;
}
