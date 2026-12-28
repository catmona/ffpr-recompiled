/*
 * test_deck_world.c - test_deck_world.sh: which drawing of a world runtime/src/deck.c takes, and when. world() and map() are cut out of
 * it as they are (deck_part.h); the game around them is made up here, ten times a second: a map change asks for the drawing of the new
 * world before GS_READY and forgets the last one, the image of the corner keeps the last one until the new one is loaded. Exit 0 only
 * if every case comes out right.
 */
#include <math.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>

typedef struct { int none; } CPU;
#define PTR(p) ((uint64_t)(uintptr_t)(p))
#define API(n) uint64_t f_##n = PTR("il2cpp_" #n)
enum { GS_MAP = 1, GS_READY = 2, GS_PLAYER = 3, GS_EVENT = 12, GS_TITLE = 14 };
enum { SPRITE = 1, EARLY = 2, AGAIN = 4 };

typedef struct { int drawing, blank; } sprite_t;              /* blank: so many looks until it is in the graphics memory */
static struct { uint64_t names[8], group, name, sprite; } g_overlay;       /* GpsOverlayController: overlayAsset at 0x40 */
static CPU g_cpu, *C __attribute__((unused)) = &g_cpu;
static sprite_t g_s[64], *g_image;
static struct { uint64_t head[2]; uint8_t yes; } g_box;
static int g_ns, g_id, g_world, g_load, g_pics, g_drawn[256], g_last, g_looks, g_shots, g_bad, g_now, g_said, g_pic, g_said_map;
static uint64_t g_wanted;

static uint64_t rd64(uint64_t a) { return *(uint64_t *)(uintptr_t)a; }
static uint64_t class_of_object(CPU *c, uint64_t o) { (void)c; return o; }
static uint64_t w64_call(CPU *c, uint64_t f, int n, ...) { (void)c; (void)n; return strstr((const char *)(uintptr_t)f, "offset") ? 0x40 : 1; }
static uint64_t w64_now_ns(void) { return 0; }
static void w64_log(const char *f, ...) { (void)f; }
static uint64_t ask(const char *ns, const char *k, const char *m, int n, void *a) { (void)ns; (void)k; (void)m; (void)n; (void)a; return 1; }
static uint64_t fld(uint64_t o, const char *name) { return !o ? 0 : !strcmp(name, "gpsOverlay") ? PTR(&g_overlay) : 1; }
static uint64_t get(uint64_t o, const char *name)
{
    if (!strcmp(name, "CheckCurrentWorldMap")) { g_box.yes = (uint8_t)g_world; return PTR(&g_box); }
    return !o ? 0 : !strcmp(name, "get_sprite") ? PTR(g_image) : !strcmp(name, "GetNormalizedDirectionVector") ? 0 : 1;
}
static uint64_t quick(uint64_t o, const char *name) { return get(o, name); }
static int num(uint64_t o, const char *name) { (void)o; return !strcmp(name, "get_CurrentMapId") ? g_id : 0; }
static int open_num(uint64_t b) { return b ? 100 : 0; }
static int flag(uint64_t o, const char *name) { (void)o; (void)name; return 0; }
static int list(uint64_t l, uint64_t *it) { (void)l; *it = 0; return 0; }
static uint64_t at(uint64_t it, int i) { (void)it; (void)i; return 0; }
static int place(uint64_t o, float p[3]) { p[0] = p[1] = p[2] = 0; return o != 0; }
static void towns(uint64_t ui, int w, int h) { (void)ui; (void)w; (void)h; }
static int keep(int drawing, int how) { if (how & AGAIN && g_last == drawing) return g_pics; g_drawn[++g_pics] = g_last = drawing; return g_pics; }
static int shoot(uint64_t fc, int w, int h, int how) { (void)fc; (void)w; (void)h; g_shots++; return keep(-g_id, how); }
static int keep_sprite(uint64_t s, int *w, int *h, int how)
{
    sprite_t *p = (sprite_t *)(uintptr_t)s;
    g_looks++;
    if (!p || p->blank-- > 0) return 0;
    *w = *h = 512;
    return keep(p->drawing, how);
}
#include <stdarg.h>
static void put(const char *f, ...)
{
    va_list a;
    if (strncmp(f, ",\"map\"", 6)) return;
    va_start(a, f);
    g_said_map = va_arg(a, int);
    g_pic = va_arg(a, int);
    va_end(a);
    g_said = 1;
}
#include "deck_part.h"

/* The game goes to a map: which: the drawing of its world, 0 = it is no world; load: tenths of a second from GS_READY until it is there. */
static void go(int id, int which, int load, int blank)
{
    g_id = id;
    g_world = which != 0;
    g_wanted = 0;
    if (!which) return;
    if (g_overlay.name != (uint64_t)which) {
        sprite_t *s = &g_s[g_ns++ % 64];
        s->drawing = which;
        s->blank = blank;
        g_overlay.sprite = 0;
        g_overlay.name = 0;
        g_wanted = PTR(s);
        g_load = load;
    }
}
/* tenths of a second in a state; the first tenth in which the panel has this drawing, -1 = never. Another drawing is a fault at any time. */
static int stay(int state, int tenths, int want)
{
    int first = -1;
    for (int i = 0; i < tenths; i++, g_now++) {
        if (g_wanted && state != GS_MAP && g_load-- <= 0) {
            g_overlay.sprite = g_wanted;
            g_overlay.name = (uint64_t)((sprite_t *)(uintptr_t)g_wanted)->drawing;
            g_image = (sprite_t *)(uintptr_t)g_wanted;
            g_wanted = 0;
        }
        g_said = 0;
        if (state != GS_MAP && state != GS_TITLE) map(1, state);
        if (!g_said) continue;
        if (g_said_map != g_id || g_drawn[g_pic] != want) { printf("    at %d: map %d has the drawing %d, not %d\n", g_now, g_said_map, g_drawn[g_pic], want); g_bad++; return -2; }
        if (first < 0) first = i;
    }
    return first;
}
static void is(const char *what, int right, int got) { printf("%s %s (%d)\n", right ? "ok    " : "FAILED", what, got); if (!right) g_bad++; }

int main(void)
{
    int n;
    go(1, 101, 9, 2);
    n = stay(GS_READY, 80, 101);
    is("a save on the world map is opened: its map as soon as it is loaded, 7 s before the party may move", n >= 9 && n <= 12, n);
    n = g_looks;
    is("and it is there all the time after it", stay(GS_PLAYER, 20, 101) == 0 && g_looks == n + 1, g_looks - n);
    go(12, 112, 4, 0); stay(GS_MAP, 5, 112);
    n = stay(GS_READY, 10, 112);
    is("another world: never the last one's, the new one as soon as it is loaded", n >= 4 && n <= 5, n);
    is("and when the party may move", stay(GS_PLAYER, 20, 112) == 0, 0);
    go(18, 118, 25, 0); stay(GS_MAP, 5, 118);
    n = stay(GS_READY, 10, 118);
    is("a third one that takes long: nothing until it is there", n == -1, n);
    n = stay(GS_PLAYER, 40, 118);
    is("and then at once", n >= 15 && n <= 16, n);
    n = g_shots;
    go(40, 0, 0, 0);
    is("a place that is no world: at once in the dark", stay(GS_READY, 10, -40) == 0, g_shots - n);
    is("and once more when the party may move", stay(GS_PLAYER, 20, -40) == 0 && g_shots == n + 2, g_shots - n);
    go(18, 118, 0, 0);
    is("out to the same world again: at once", stay(GS_READY, 10, 118) == 0, 0);
    is("and when the party may move", stay(GS_PLAYER, 10, 118) == 0, 0);
    stay(GS_TITLE, 20, 0);
    memset(&g_overlay, 0, sizeof g_overlay); g_image = NULL;
    go(1, 101, 6, 0);
    n = stay(GS_READY, 30, 101);
    is("from the title into a save in another world", n >= 6 && n <= 7, n);
    go(12, 112, 3, 0);
    n = stay(GS_EVENT, 30, 112);
    is("a world that begins with a scene, without a word before: only when the party may move", n == -1, n);
    n = stay(GS_PLAYER, 10, 112);
    is("then soon", n >= 0 && n <= 3, n);
    go(1, 101, 30, 0);
    stay(GS_READY, 5, 101);
    n = stay(GS_EVENT, 40, 101);
    is("one that is loaded during a scene", n >= 25 && n <= 26, n);
    puts(g_bad ? "FAILED" : "the drawing is of this world: OK");
    return g_bad != 0;
}
