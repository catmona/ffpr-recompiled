/*
 * looks.c - another colour for the windows of the game, and other pictures for the gamepad's buttons, if the player asks for them.
 *
 * W64_LOOK: a colour, rrggbb. The pictures of the windows (UI_Common_WindowFrame02 and the like) are taken from the game that is running,
 * their blue becomes that colour, and the new ones go into every Image that shows an old one. The game keeps a copy of those pictures in each
 * of its bundles, so they are looked for by name whenever something of the interface has been loaded; what is made later is a copy of a
 * prefab that already has the new ones.
 * W64_BUTTONS: a file with our own pictures of the buttons (Looks.java). The game asks ResourceManager for a button each time it draws one,
 * so ours take the place of the loaded ones there.
 */
#include "managed.h"

typedef struct { char name[32]; int w, h; uint8_t *px; uint64_t ours, theirs; } button_t;       /* px: R, G, B, A from the lowest row */
/* light: it lies on a window and has to stay lighter than that. */
static struct { const char *name; int light, tries; uint64_t ours; } g_window[] = {
    { "WindowFrame01", 0, 0, 0 }, { "WindowFrame02", 0, 0, 0 }, { "WindowFrame03", 0, 0, 0 }, { "WindowFrame04", 0, 0, 0 }, { "WindowFrame05", 0, 0, 0 },
    { "Frame02", 1, 0, 0 }, { "Frame03", 1, 0, 0 }, { "Frame04", 1, 0, 0 }, { "PullDown01", 0, 0, 0 }, { "PullDown02", 0, 0, 0 }, { "PullDown03", 0, 0, 0 },
    { "ScrollBar02", 0, 0, 0 }, { "WhiteLine02", 1, 0, 0 }, { "gauge01", 0, 0, 0 }, { "ATBgauge01", 0, 0, 0 },
};
#define WINDOWS (int)(sizeof g_window / sizeof g_window[0])
#define BUTTONS 32
#define UI "UI_Common_"
#define SIDE 512                                              /* no picture of these is larger */
static button_t g_button[BUTTONS]; static int g_buttons, g_colour = -1;

static CPU *C;
static struct {
    uint64_t find, image, name, rename, texture, rect, pivot, unit, border, width, height, filter, set_filter, wrap, set_wrap;
    uint64_t rt, blit, drop, active, set_active, make, read, data, apply, sprite, destroy;
} m;
static uint64_t g_images, g_tex, g_sprite, g_prefab, g_manager; static uint32_t g_shown;

/* What a pixel has more of blue than of red and green takes the colour; the greys stay. The same sums as in Looks.java. */
static int mix(int v, int y, int k, int dark, int c, int t) { int x = (v * (48 - k) + y * k) / 48 * dark / 240 + (c * t + 127) / 255; return x < 255 ? x : 255; }
static void tint(uint8_t *p, int n, int colour, int light)
{
    for (; n--; p += 4) {
        int r = p[0], g = p[1], b = p[2], top = r > g ? r : g, c = b - top, k = c < 48 ? c : 48, y = (r + g) / 2, dark = light ? 240 : 240 - 2 * k;
        if (c <= 0) continue;
        p[0] = (uint8_t)mix(r, y, k, dark, c, colour >> 16 & 255); p[1] = (uint8_t)mix(g, y, k, dark, c, colour >> 8 & 255); p[2] = (uint8_t)mix(top, y, k, dark, c, colour & 255);
    }
}

static int wanted(void)
{
    const char *e = getenv("W64_LOOK"); char *end; long v = e && strlen(e) == 6 ? strtol(e, &end, 16) : -1;
    if (v >= 0 && !*end) g_colour = (int)v;
    FILE *f = (e = getenv("W64_BUTTONS")) && *e ? fopen(e, "rb") : NULL;
    for (button_t *b; f && g_buttons < BUTTONS; g_buttons++) {
        int32_t size[2]; size_t n;
        b = &g_button[g_buttons];
        if (fread(b->name, 1, 32, f) != 32 || b->name[31] || fread(size, 4, 2, f) != 2 || size[0] < 1 || size[1] < 1 || size[0] > SIDE || size[1] > SIDE) break;
        b->w = size[0]; b->h = size[1]; n = (size_t)b->w * (size_t)b->h * 4;
        if (!(b->px = malloc(n)) || fread(b->px, 1, n, f) != n) { free(b->px); b->px = NULL; break; }
    }
    if (f) fclose(f);
    return g_colour >= 0 || g_buttons;
}
static uint64_t unity(const char *name) { return class_of(C, "UnityEngine.CoreModule", "UnityEngine", name); }
static uint32_t hold(uint64_t o) { API(gchandle_new); return (uint32_t)w64_call(C, f_gchandle_new, 2, o, (uint64_t)0); }
static int ready(void)
{
    API(class_get_type); API(type_get_object); API(class_get_field_from_name); API(field_get_offset);
    uint64_t o = unity("Object"), t = unity("Texture"), r = unity("RenderTexture"), i = class_of(C, "UnityEngine.UI", "UnityEngine.UI", "Image"), f;
    g_tex = unity("Texture2D"); g_sprite = unity("Sprite"); g_prefab = unity("GameObject"); g_manager = class_of(C, "Assembly-CSharp", "Last.Management", "ResourceManager");
    m.find = method_taking(C, unity("Resources"), "FindObjectsOfTypeAll", 1, 0, "System.Type"); m.image = method_of(C, i, "set_sprite", 1);
    m.name = method_of(C, o, "get_name", 0); m.rename = method_of(C, o, "set_name", 1);
    m.texture = method_of(C, g_sprite, "get_texture", 0); m.rect = method_of(C, g_sprite, "get_rect", 0); m.pivot = method_of(C, g_sprite, "get_pivot", 0);
    m.unit = method_of(C, g_sprite, "get_pixelsPerUnit", 0); m.border = method_of(C, g_sprite, "get_border", 0);
    m.width = method_of(C, t, "get_width", 0); m.height = method_of(C, t, "get_height", 0);
    m.filter = method_of(C, t, "get_filterMode", 0); m.set_filter = method_of(C, t, "set_filterMode", 1); m.wrap = method_of(C, t, "get_wrapMode", 0); m.set_wrap = method_of(C, t, "set_wrapMode", 1);
    m.rt = method_of(C, r, "GetTemporary", 2); m.drop = method_of(C, r, "ReleaseTemporary", 1); m.active = method_of(C, r, "get_active", 0); m.set_active = method_of(C, r, "set_active", 1);
    m.blit = method_taking(C, unity("Graphics"), "Blit", 2, 1, "UnityEngine.RenderTexture");
    m.make = method_taking(C, g_tex, ".ctor", 4, 2, "UnityEngine.TextureFormat"); m.read = method_of(C, g_tex, "ReadPixels", 4);
    m.data = method_of(C, g_tex, "GetWritableImageData", 1); m.apply = method_of(C, g_tex, "Apply", 1); m.sprite = method_of(C, g_sprite, "Create", 7); m.destroy = method_of(C, o, "Destroy", 1);
    for (uint64_t *p = (uint64_t *)&m; p < (uint64_t *)(&m + 1); p++) if (!*p) { w64_log("[looks] this game has not all that it takes (%d)", (int)(p - (uint64_t *)&m)); lacks("looks"); return 0; }
    g_images = w64_call(C, f_type_get_object, 1, w64_call(C, f_class_get_type, 1, i));
    f = w64_call(C, f_class_get_field_from_name, 2, i, PTR("m_Sprite"));
    g_shown = f ? (uint32_t)w64_call(C, f_field_get_offset, 1, f) : 0;
    return g_images && g_shown && g_manager && hold(g_images);
}

static uint64_t get(uint64_t method, uint64_t o) { return invoke(C, method, o, NULL, NULL); }
static uint64_t with(uint64_t method, uint64_t o, const void *x) { void *a[1] = { (void *)(uintptr_t)x }; return invoke(C, method, o, a, NULL); }
static void value(uint64_t method, uint64_t o, void *to, size_t n) { uint64_t b = get(method, o); if (b) memcpy(to, (void *)(uintptr_t)(b + 16), n); }
/* Unity has destroyed it: the object is still there, what it stands for is not. */
static int gone(uint64_t o) { return !o || !field(C, o, "m_CachedPtr"); }
/* The end of a name, as text; "" if it is longer than that. */
static const char *plain(uint64_t s, char *to, int cap)
{
    int n = s ? (int)rd32(s + 16) : 0;
    if (n >= cap) n = 0;
    for (int i = 0; i < n; i++) { unsigned u = rd16(s + 20 + 2 * (uint64_t)i); to[i] = u < 128 ? (char)u : '?'; }
    to[n] = 0;
    return to;
}

static uint64_t without(uint64_t t) { with(m.destroy, 0, (void *)(uintptr_t)t); return 0; }
/* A sprite like that one, of the same size: its own pixels in the colour, or those of a button. */
static uint64_t another(uint64_t like, const button_t *button, int light)
{
    API(object_new);
    float r[4] = { 0 }, p[2] = { 0 }, unit = 100, border[4] = { 0 }; int tw = 0, th = 0, filter = 0, wrap = 1, rgba = 4, zero = 0, failed, seen = 0; uint8_t no = 0; uint32_t extrude = 0;
    uint64_t from = get(m.texture, like), t, box, s = 0;
    value(m.rect, like, r, 16); value(m.pivot, like, p, 8); value(m.unit, like, &unit, 4); value(m.border, like, border, 16);
    if (!from) return 0;
    value(m.width, from, &tw, 4); value(m.height, from, &th, 4); value(m.filter, from, &filter, 4); value(m.wrap, from, &wrap, 4);
    if (tw < 1 || th < 1 || tw > SIDE || th > SIDE || r[0] != 0 || r[1] != 0 || r[2] != (float)tw || r[3] != (float)th) return 0;        /* (one of several in a picture) */
    if (button && (button->w != tw || button->h != th)) return 0;
    if (!(t = w64_call(C, f_object_new, 1, g_tex))) return 0;
    void *make[4] = { &tw, &th, &rgba, &no };
    invoke(C, m.make, t, make, &failed);
    if (failed) return 0;
    if (!button) {                                            /* the pixels of the game's are only in the graphics memory: drawn where they can be read */
        void *size[2] = { &tw, &th }; uint64_t rt = invoke(C, m.rt, 0, size, NULL), was = get(m.active, 0);
        if (!rt) return without(t);
        void *blit[2] = { (void *)(uintptr_t)from, (void *)(uintptr_t)rt }, *read[4] = { r, &zero, &zero, &no };
        invoke(C, m.blit, 0, blit, NULL);
        with(m.set_active, 0, (void *)(uintptr_t)rt); invoke(C, m.read, t, read, NULL); with(m.set_active, 0, (void *)(uintptr_t)was);
        with(m.drop, 0, (void *)(uintptr_t)rt);
    }
    box = with(m.data, t, &zero);
    uint8_t *px = box ? (uint8_t *)(uintptr_t)rd64(box + 16) : NULL;
    if (!px) return without(t);
    if (button) memcpy(px, button->px, (size_t)tw * (size_t)th * 4); else tint(px, tw * th, g_colour, light);
    for (int i = 0; i < tw * th && !seen; i++) seen = px[4 * i + 3];
    if (!seen) return without(t);                                    /* the drawing has not reached the graphics memory yet */
    with(m.apply, t, &no); with(m.set_filter, t, &filter); with(m.set_wrap, t, &wrap);
    float at[2] = { p[0] / r[2], p[1] / r[3] };
    void *a[7] = { (void *)(uintptr_t)t, r, at, &unit, &extrude, &zero, border };
    if (!(s = invoke(C, m.sprite, 0, a, NULL))) return without(t);
    with(m.rename, s, (void *)(uintptr_t)get(m.name, like));
    hold(t); hold(s);
    return s;
}
/* What takes the place of a sprite of the game, 0 = nothing. *late: it could not be read yet. */
static uint64_t instead_of(uint64_t sprite, int *late)
{
    char b[64]; const char *n;
    for (int i = 0; i < g_buttons; i++) if (g_button[i].theirs == sprite) return g_button[i].ours;
    if (g_colour < 0 || strncmp(n = plain(get(m.name, sprite), b, sizeof b), UI, sizeof UI - 1)) return 0;
    for (int i = 0; i < WINDOWS; i++) {
        if (strcmp(n + sizeof UI - 1, g_window[i].name)) continue;
        if (g_window[i].ours && sprite != g_window[i].ours && !gone(g_window[i].ours)) return g_window[i].ours;
        if (sprite == g_window[i].ours || g_window[i].tries >= 20) return 0;
        g_window[i].ours = another(sprite, NULL, g_window[i].light);
        if (!g_window[i].ours) { g_window[i].tries++; *late = 1; }
        return g_window[i].ours;
    }
    return 0;
}
/* All the Images that there are, those of the prefabs too. 1 = something could not be read yet. */
static int dress(void)
{
    static struct { uint64_t sprite, ours; } seen[4096];
    uint64_t t0 = w64_now_ns(), all = with(m.find, 0, (void *)(uintptr_t)g_images); int n = all ? (int)rd32(all + 24) : 0, late = 0, did = 0, kinds = 0;
    memset(seen, 0, sizeof seen);
    for (int i = 0; i < n; i++) {
        uint64_t image = rd64(all + 32 + 8 * (uint64_t)i), s = image ? rd64(image + g_shown) : 0;
        if (!s) continue;
        unsigned h = (unsigned)(s >> 4) * 2654435761u >> 20;
        while (seen[h].sprite && seen[h].sprite != s) h = (h + 1) & 4095;
        if (!seen[h].sprite) { if (++kinds > 4000) break; seen[h].sprite = s; seen[h].ours = gone(s) ? 0 : instead_of(s, &late); }
        if (seen[h].ours) { with(m.image, image, (void *)(uintptr_t)seen[h].ours); did++; }
    }
    if (did) w64_log("[looks] %d of %d images in %.1f ms", did, n, (double)(w64_now_ns() - t0) / 1e6);
    return late;
}
/* What has been loaded since the last time. 1 = something of the interface. */
static int loaded(uint64_t d)
{
    static uint64_t *known, m_set; static int places, last = -1;
    uint64_t e = field(C, d, "entries"); int n = e ? (int)(uint32_t)field(C, d, "count") : 0, version = (int)(uint32_t)field(C, d, "version"), fresh = 0;
    if (!e || version == last) return 0;
    if (n > places) { void *k = realloc(known, (size_t)(n + 4096) * 8); if (!k) return 0; known = k; memset(known + places, 0, (size_t)(n + 4096 - places) * 8); places = n + 4096; }
    if (!m_set) m_set = method_of(C, class_of_object(C, d), "set_Item", 2);
    for (int i = 0; i < n; i++) {                             /* { hash, next, key, value } */
        uint64_t x = e + 32 + 24 * (uint64_t)i, o = (int)rd32(x) < 0 ? 0 : rd64(x + 16), k, ours; char b[300]; const char *a, *tail;
        if (o == known[i]) continue;
        known[i] = o;
        if (!o) continue;
        if (strstr(a = plain(rd64(x + 8), b, sizeof b), "/UnityScene/")) fresh = 1;
        if (!strstr(a, "/UI/") || ((k = class_of_object(C, o)) != g_sprite && k != g_prefab)) continue;
        fresh = 1;
        if (k != g_sprite || !(tail = strstr(a, "/xinput/" UI))) continue;
        for (int j = 0; j < g_buttons && m_set; j++) {
            if (g_button[j].theirs || strcmp(tail + sizeof "/xinput/" UI - 1, g_button[j].name)) continue;      /* (once: what somebody else puts there later stays) */
            if (!(ours = another(o, &g_button[j], 0))) { w64_log("[looks] %s is not as expected", g_button[j].name); g_button[j].theirs = 1; break; }
            void *set[2] = { (void *)(uintptr_t)rd64(x + 8), (void *)(uintptr_t)ours }; int failed;
            invoke(C, m_set, d, set, &failed);
            if (failed) { m_set = 0; break; }
            hold(o);
            g_button[j].theirs = o; g_button[j].ours = known[i] = ours;
            break;
        }
    }
    last = (int)(uint32_t)field(C, d, "version");
    return fresh;
}

/* Called each time the main thread looks for messages, once per frame. */
void w64_looks_poll(CPU *c)
{
    static uint64_t main_thread; static int on = -1, inside, asked, frame, due, last = -1000; static uint32_t manager;
    unsigned long hp_present_count(void);
    if (!on) return;
    if (!main_thread) main_thread = w64_thread_id();
    if (w64_thread_id() != main_thread || inside) return;
    if (on < 0) on = wanted();
    if (!on || hp_present_count() < 2 || !api("il2cpp_domain_get")) return;       /* (an image: the engine has started) */
    inside = 1; C = c; frame++;
    API(gc_disable); API(gc_enable); API(gchandle_get_target); API(gchandle_free);
    if (!asked) { asked = 1; if (!ready()) { on = 0; inside = 0; return; } }
    w64_call(c, f_gc_disable, 0);                             /* what is made here is only held from here */
    uint64_t rm = manager ? w64_call(c, f_gchandle_get_target, 1, (uint64_t)manager) : 0;
    if (gone(rm)) {
        if (manager) w64_call(c, f_gchandle_free, 1, (uint64_t)manager);
        manager = 0;
        rm = frame % 10 == 1 ? find_object(c, g_manager) : 0;
        if (rm) manager = hold(rm);
    }
    if (rm) {
        if (loaded(field(c, rm, "completeAssetDic"))) due = 1;
        if (due && frame - last >= 30) { last = frame; due = dress(); }
    }
    w64_call(c, f_gc_enable, 0);
    inside = 0;
}
