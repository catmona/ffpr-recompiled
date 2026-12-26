/*
 * packs.c - packs made for Magicite (a mod loader for the games on a PC), those that the player has turned on.
 *
 * They lie in the game's own folder: <name>_Data/StreamingAssets/Magicite/<pack>/<group>/<address>.<ending>. The address is that of the
 * file of the game that it is for. (Their keys/ folders only repeat the game's own list, so nobody reads them.)
 *
 * ResourceManager keeps all that is loaded in completeAssetDic, and only its LoadOperationTask adds to it, which only its Update calls.
 * il2cpp_runtime_invoke reads the address of the code from the first field of the MethodInfo at every call. With a function of ours in that
 * of Update we do what Update does, and in between, before anybody has seen it, what is new gets its place taken where a pack has something
 * for it and packs_rule.c allows it. When the game drops one of ours, the original goes back the way it would have gone.
 *
 * W64_PACKS: the names of the packs, one per line. <user dir>/packs.txt tells the app what became of each file that the game has asked for:
 *   pack <number> <files> <name>        then, one per file:       <S same, T taken, R refused> <number> <why, or -> <address>
 */
#include "managed.h"
#include "packs.h"
#include <dirent.h>
#include <strings.h>
#include <sys/stat.h>

#define PACKS 32
#define PLACES (1 << 16)                                      /* of the table of addresses */
typedef struct { char *address, *path; const char *ext; int pack, next; uint8_t was; } file_t;
static struct { char *name; int files, seen; } g_pack[PACKS]; static int g_npack;
static file_t *g_file; static int g_nfile, g_cap, g_first[PLACES];                             /* 1 + the first of that address, 0 = none */
static FILE *g_out;

/* ---- the files of the packs ---- */
static unsigned place_of(const char *s) { uint32_t h = 2166136261u; while (*s) h = (h ^ (uint8_t)*s++) * 16777619u; return (h ^ h >> 16) & (PLACES - 1); }
static int find(const char *address)
{
    for (unsigned p = place_of(address);; p = (p + 1) & (PLACES - 1)) if (!g_first[p] || !strcmp(g_file[g_first[p] - 1].address, address)) return g_first[p] - 1;
}
static void small(char *s) { for (; *s; s++) if (*s >= 'A' && *s <= 'Z') *s += 32; }
static void add(int pack, const char *path, const char *rel)
{
    static const char *const k_ext[] = { "json", "txt", "csv", "png" };
    const char *dot = strrchr(rel, '.'), *ext = NULL;
    for (int i = 0; dot && i < 4; i++) if (!strcasecmp(dot + 1, k_ext[i])) ext = k_ext[i];
    if (!ext || g_nfile > PLACES / 2) return;
    if (g_nfile == g_cap) { file_t *m = realloc(g_file, (size_t)(g_cap = g_cap * 2 + 1024) * sizeof *m); if (!m) return; g_file = m; }
    file_t f = { .address = strndup(rel, (size_t)(dot - rel)), .path = strdup(path), .ext = ext, .pack = pack, .next = -1 };
    small(f.address);
    int i = find(f.address);
    g_file[g_nfile] = f;
    if (i < 0) { unsigned p = place_of(f.address); while (g_first[p]) p = (p + 1) & (PLACES - 1); g_first[p] = g_nfile + 1; }
    else { while (g_file[i].next >= 0) i = g_file[i].next; g_file[i].next = g_nfile; }      /* the packs in the order of their names */
    g_nfile++; g_pack[pack].files++;
}
static void walk(int pack, char *path, size_t n, size_t group)       /* group: where the address begins in path, 0 = still in the pack's own folder */
{
    DIR *d = opendir(path);
    for (struct dirent *e; d && (e = readdir(d));) {
        size_t k = strlen(e->d_name); struct stat st;
        if (e->d_name[0] == '.' || n + k + 2 > 1400) continue;
        path[n] = '/'; memcpy(path + n + 1, e->d_name, k + 1);
        int folder = e->d_type == DT_DIR || (e->d_type == DT_UNKNOWN && !stat(path, &st) && S_ISDIR(st.st_mode));
        if (folder) { if (!group || path + group != path + n + 1 || strcasecmp(e->d_name, "keys")) walk(pack, path, n + k + 1, group ? group : n + k + 2); }
        else if (group) add(pack, path, path + group);
    }
    path[n] = 0;
    if (d) closedir(d);
}
static int by_name(const void *a, const void *b) { return strcasecmp(*(char *const *)a, *(char *const *)b); }
static int list(void)
{
    char path[1500], *name[PACKS], *save = NULL, *all; const char *e = getenv("W64_PACKS"); int n = 0; size_t root = 0;
    uint64_t t0 = w64_now_ns();
    DIR *d = e && *e ? opendir(w64_gamedir) : NULL;
    for (struct dirent *i; d && (i = readdir(d));) {
        size_t k = strlen(i->d_name);
        if (k > 5 && !strcmp(i->d_name + k - 5, "_Data")) root = (size_t)snprintf(path, sizeof path, "%s/%s/StreamingAssets/Magicite", w64_gamedir, i->d_name);
    }
    if (d) closedir(d);
    if (!root || root > 1200) return 0;
    all = strdup(e);
    for (char *s = strtok_r(all, "\n", &save); s && n < PACKS; s = strtok_r(NULL, "\n", &save)) if (!strchr(s, '/') && strcmp(s, "..")) name[n++] = s;
    qsort(name, (size_t)n, sizeof *name, by_name);
    for (int i = 0; i < n; i++) {
        g_pack[i].name = strdup(name[i]); g_npack = i + 1;
        path[root] = 0;
        size_t k = root + (size_t)snprintf(path + root, sizeof path - root, "/%s", name[i]);
        if (k < 1390) walk(i, path, k, 0);
        w64_log("[packs] %s: %d files", name[i], g_pack[i].files);
    }
    free(all);
    snprintf(path, sizeof path, "%s/packs.txt", w64_userdir);
    if ((g_out = fopen(path, "w"))) { for (int i = 0; i < g_npack; i++) fprintf(g_out, "pack %d %d %s\n", i, g_pack[i].files, g_pack[i].name); fflush(g_out); }
    w64_log("[packs] looked at in %.0f ms", (double)(w64_now_ns() - t0) / 1e6);
    return g_nfile > 0;
}
static char *read_file(const char *path, size_t *n)
{
    FILE *f = fopen(path, "rb"); struct stat st; char *b = NULL;
    if (f && !fstat(fileno(f), &st) && st.st_size < 64 << 20 && (b = malloc((size_t)st.st_size + 1))) {
        *n = fread(b, 1, (size_t)st.st_size, f);
        if (*n != (size_t)st.st_size) { free(b); b = NULL; } else b[*n] = 0;
    }
    if (f) fclose(f);
    return b;
}
static void became(int file, int what, const char *why)
{
    static const char k[] = "?STR";
    file_t *f = &g_file[file];
    if (f->was == what) return;
    f->was = (uint8_t)what;
    if (what == PACK_REFUSED) w64_log("[packs] not taken from %s (%s): %s", g_pack[f->pack].name, why, f->address);
    if (g_out) fprintf(g_out, "%c %d %s %s\n", k[what], f->pack, what == PACK_REFUSED ? why : "-", f->address);
}

/* ---- the game's side: everything by name, on its main thread ---- */
static CPU *C;
static uint64_t g_update, g_load, g_tasks, g_drop, g_text, g_text_new, g_bytes, g_tex, g_tex_new, g_image, g_sprite, g_sprite_new, g_name, g_rename, g_byte, g_destroy;
static struct { uint64_t w, h, filter, set_filter, wrap, set_wrap, rect, pivot, unit, border; } g_m;

/* The method whose parameter number <at> is of that type: the count does not tell them apart. */
static uint64_t method_with(uint64_t klass, const char *name, int n, int at, const char *type)
{
    API(class_get_methods); API(method_get_name); API(method_get_param_count); API(method_get_param); API(type_get_name); API(free);
    uint64_t it = 0, m;
    while (klass && (m = w64_call(C, f_class_get_methods, 2, klass, PTR(&it)))) {
        if ((int)w64_call(C, f_method_get_param_count, 1, m) != n || strcmp((const char *)(uintptr_t)w64_call(C, f_method_get_name, 1, m), name)) continue;
        uint64_t t = w64_call(C, f_type_get_name, 1, w64_call(C, f_method_get_param, 2, m, (uint64_t)at));
        int same = t && !strcmp((const char *)(uintptr_t)t, type);
        if (t) w64_call(C, f_free, 1, t);
        if (same) return m;
    }
    return 0;
}
static int ready(void)
{
    uint64_t rm = class_of(C, "Assembly-CSharp", "Last.Management", "ResourceManager"), o = class_of(C, "UnityEngine.CoreModule", "UnityEngine", "Object");
    uint64_t t = class_of(C, "UnityEngine.CoreModule", "UnityEngine", "Texture"), i = class_of(C, "UnityEngine.ImageConversionModule", "UnityEngine", "ImageConversion");
    g_text = class_of(C, "UnityEngine.CoreModule", "UnityEngine", "TextAsset"); g_tex = class_of(C, "UnityEngine.CoreModule", "UnityEngine", "Texture2D"); g_sprite = class_of(C, "UnityEngine.CoreModule", "UnityEngine", "Sprite");
    g_byte = class_of(C, "mscorlib", "System", "Byte");
    g_load = method_of(C, rm, "LoadOperationTask", 0); g_tasks = method_of(C, rm, "UpdateLoaderTask", 0); g_update = method_of(C, rm, "Update", 0);
    g_drop = method_with(rm, "DestroyAssetData", 1, 0, "System.Object");
    g_text_new = method_of(C, g_text, ".ctor", 1); g_bytes = method_of(C, g_text, "get_bytes", 0);
    g_tex_new = method_with(g_tex, ".ctor", 4, 2, "UnityEngine.TextureFormat"); g_image = method_of(C, i, "LoadImage", 3);
    g_sprite_new = method_of(C, g_sprite, "Create", 7);
    g_name = method_of(C, o, "get_name", 0); g_rename = method_of(C, o, "set_name", 1); g_destroy = method_of(C, o, "Destroy", 1);
    g_m.w = method_of(C, t, "get_width", 0); g_m.h = method_of(C, t, "get_height", 0);
    g_m.filter = method_of(C, t, "get_filterMode", 0); g_m.set_filter = method_of(C, t, "set_filterMode", 1);
    g_m.wrap = method_of(C, t, "get_wrapMode", 0); g_m.set_wrap = method_of(C, t, "set_wrapMode", 1);
    g_m.rect = method_of(C, g_sprite, "get_rect", 0); g_m.pivot = method_of(C, g_sprite, "get_pivot", 0);
    g_m.unit = method_of(C, g_sprite, "get_pixelsPerUnit", 0); g_m.border = method_of(C, g_sprite, "get_border", 0);
    return g_load && g_tasks && g_update && g_drop && g_text_new && g_bytes && g_tex_new && g_image && g_sprite_new && g_name && g_rename && g_destroy && g_byte
        && g_m.w && g_m.h && g_m.filter && g_m.set_filter && g_m.wrap && g_m.set_wrap && g_m.rect && g_m.pivot && g_m.unit && g_m.border;
}
static void value(uint64_t m, uint64_t o, void *to, size_t n) { uint64_t b = invoke(C, m, o, NULL, NULL); if (b) memcpy(to, (void *)(uintptr_t)(b + 16), n); }
static void rename_as(uint64_t o, uint64_t like) { void *a[1] = { (void *)(uintptr_t)invoke(C, g_name, like, NULL, NULL) }; invoke(C, g_rename, o, a, NULL); }

static void drop(uint64_t o) { void *a[1] = { (void *)(uintptr_t)o }; if (o) invoke(C, g_destroy, 0, a, NULL); }

static uint64_t text_of(const char *s, size_t n, uint64_t like)
{
    API(object_new); API(string_new_len);
    int failed; uint64_t o = w64_call(C, f_object_new, 1, g_text);
    void *a[1] = { (void *)(uintptr_t)w64_call(C, f_string_new_len, 2, PTR(s), (uint64_t)(uint32_t)n) };
    if (!o || !a[0]) return 0;
    invoke(C, g_text_new, o, a, &failed);
    if (failed) return 0;
    rename_as(o, like);
    return o;
}
/* like: the texture that it is for, 0 = of a sprite */
static uint64_t picture_of(const char *b, size_t n, int w, int h, uint64_t like)
{
    API(object_new); API(array_new);
    int rgba = 4, point = 0, clamp = 1, failed; uint8_t no = 0, yes = 1;
    uint64_t t = w64_call(C, f_object_new, 1, g_tex), bytes = w64_call(C, f_array_new, 2, g_byte, (uint64_t)n);
    if (!t || !bytes) return 0;
    memcpy((void *)(uintptr_t)(bytes + 32), b, n);
    void *make[4] = { &w, &h, &rgba, &no }, *load[3] = { (void *)(uintptr_t)t, (void *)(uintptr_t)bytes, &yes }, *f[1] = { &point }, *r[1] = { &clamp };
    invoke(C, g_tex_new, t, make, &failed);
    if (failed) return 0;
    uint64_t did = invoke(C, g_image, 0, load, &failed);       /* (the last one: it need not be read again, so it is kept once) */
    if (failed || !did || !*(uint8_t *)(uintptr_t)(did + 16)) { drop(t); return 0; }
    if (like) { value(g_m.filter, like, &point, 4); value(g_m.wrap, like, &clamp, 4); rename_as(t, like); }
    invoke(C, g_m.set_filter, t, f, NULL); invoke(C, g_m.set_wrap, t, r, NULL);
    return t;
}
static uint64_t sprite_of(uint64_t tex, uint64_t like)
{
    float r[4] = { 0 }, p[2] = { 0 }, unit = 100, border[4] = { 0 }; uint32_t extrude = 0; int whole = 0;
    value(g_m.rect, like, r, 16); value(g_m.pivot, like, p, 8); value(g_m.unit, like, &unit, 4); value(g_m.border, like, border, 16);
    float part[4] = { 0, 0, r[2], r[3] }, at[2] = { p[0] / r[2], p[1] / r[3] };
    void *a[7] = { (void *)(uintptr_t)tex, part, at, &unit, &extrude, &whole, border };
    uint64_t s = invoke(C, g_sprite_new, 0, a, NULL);
    if (s) rename_as(s, like);
    return s;
}

/* What takes the place of an asset of the game, 0 = nothing. *tex: the texture of a sprite, to be dropped with it. */
static uint64_t instead_of(uint64_t o, int file, uint64_t *tex)
{
    uint64_t k = class_of_object(C, o), made = 0;
    char *now = NULL; size_t n = 0; const char *bytes = NULL;
    for (int i = file; i >= 0; i = g_file[i].next) {
        file_t *f = &g_file[i];
        int text = strcmp(f->ext, "png") != 0, last = !text || !strcmp(f->ext, "json"), r = PACK_REFUSED; const char *why = "kind"; size_t m = 0;
        if (made) break;
        if (text ? k != g_text : k != g_tex && k != g_sprite) { became(i, PACK_REFUSED, why); continue; }
        char *b = read_file(f->path, &m), *out = NULL; size_t out_n = 0;
        if (!b) { became(i, PACK_REFUSED, "broken"); continue; }
        if (text) {
            if (!bytes) { uint64_t a = invoke(C, g_bytes, o, NULL, NULL); if (!a) { free(b); break; } bytes = (const char *)(uintptr_t)(a + 32); n = (uint32_t)rd64(a + 24); }
            if (now && last) { free(b); break; }              /* (one file for the whole: the first pack has it) */
            r = w64_packs_judge(f->address, f->ext, bytes, n, b, m, &out, &out_n, &why);
            if (r == PACK_TAKEN) { free(now); bytes = now = out; n = out_n; }
        } else {
            int w = 0, h = 0, gw = 0, gh = 0; float q[4] = { 0 };
            if (k == g_tex) { value(g_m.w, o, &gw, 4); value(g_m.h, o, &gh, 4); } else { value(g_m.rect, o, q, 16); gw = (int)(q[2] + 0.5f); gh = (int)(q[3] + 0.5f); }
            if (!w64_packs_png((unsigned char *)b, m, &w, &h)) why = "broken";
            else if (w != gw || h != gh) why = "size";
            else if ((made = picture_of(b, m, w, h, k == g_tex ? o : 0))) {
                r = PACK_TAKEN;
                if (k == g_sprite) { *tex = made; made = sprite_of(made, o); if (!made) { r = PACK_REFUSED; why = "kind"; drop(*tex); *tex = 0; } }
            } else why = "broken";
        }
        became(i, r, why);
        free(b);
    }
    if (now) made = text_of(now, n, o);
    free(now);
    return made;
}

/* ours in place of theirs; the texture of a sprite of ours. The collector does not see this list, so each has a handle. */
static struct { uint64_t ours, theirs, tex; uint32_t held[3]; } *g_swap; static int g_nswap, g_swaps;
static uint32_t hold(uint64_t o) { API(gchandle_new); return o ? (uint32_t)w64_call(C, f_gchandle_new, 2, o, (uint64_t)0) : 0; }
static void let_go(uint32_t h) { API(gchandle_free); if (h) w64_call(C, f_gchandle_free, 1, (uint64_t)h); }

/* Looks at what has changed in completeAssetDic since the last time. */
static void look(uint64_t self)
{
    static struct { uint64_t value, key; } *known; static uint64_t spent; static int places, last_version = -1, set, taken;
    API(gc_disable); API(gc_enable);
    uint64_t d = field(C, self, "completeAssetDic"), e = field(C, d, "entries");
    int n = e ? (int)(uint32_t)field(C, d, "count") : 0, version = d ? (int)(uint32_t)field(C, d, "version") : 0, did = 0;
    static uint64_t m_set;
    if (!e || version == last_version) return;
    uint64_t t0 = w64_now_ns();
    if (!set) { set = 1; m_set = method_of(C, class_of_object(C, d), "set_Item", 2); if (!m_set) w64_log("[packs] nothing can be put in its place"); }
    if (n > places) { void *m = realloc(known, (size_t)(n + 4096) * sizeof *known); if (!m) return; known = m; memset(known + places, 0, (size_t)(n + 4096 - places) * sizeof *known); places = n + 4096; }
    w64_call(C, f_gc_disable, 0);                             /* what is made here is only held from here */
    for (int i = 0; i < n && m_set; i++) {                    /* { hash, next, key, value } */
        uint64_t x = field(C, d, "entries") + 32 + 24 * (uint64_t)i, o = (int)rd32(x) < 0 ? 0 : rd64(x + 16), key = rd64(x + 8);
        if (o == known[i].value && key == known[i].key) continue;          /* (one may lie where another one lay) */
        for (int j = 0; known[i].value && j < g_nswap; j++) if (g_swap[j].ours == known[i].value) {        /* the game has dropped one of ours */
            void *a[1] = { (void *)(uintptr_t)g_swap[j].theirs };
            invoke(C, g_drop, self, a, NULL); drop(g_swap[j].ours); drop(g_swap[j].tex);
            for (int k = 0; k < 3; k++) let_go(g_swap[j].held[k]);
            g_swap[j] = g_swap[--g_nswap];
            break;
        }
        known[i].value = o; known[i].key = key;
        int len = o && key ? (int)rd32(key + 16) : 0; char name[400];
        if (len <= 0 || len >= (int)sizeof name) continue;
        for (int j = 0; j < len; j++) { unsigned u = rd16(key + 20 + 2 * (uint64_t)j); name[j] = u < 128 ? (char)u : '?'; }
        name[len] = 0; small(name);
        int file = find(name);
        if (file < 0) continue;
        uint64_t tex = 0, ours = instead_of(o, file, &tex);
        if (!ours) continue;
        if (g_nswap == g_swaps) { void *m = realloc(g_swap, (size_t)(g_swaps = g_swaps * 2 + 256) * sizeof *g_swap); if (!m) break; g_swap = m; }
        void *a[2] = { (void *)(uintptr_t)key, (void *)(uintptr_t)ours }; int failed;
        invoke(C, m_set, d, a, &failed);
        if (failed) { drop(ours); drop(tex); continue; }
        g_swap[g_nswap].ours = known[i].value = ours; g_swap[g_nswap].theirs = o; g_swap[g_nswap].tex = tex;
        g_swap[g_nswap].held[0] = hold(ours); g_swap[g_nswap].held[1] = hold(o); g_swap[g_nswap++].held[2] = hold(tex);
        did++;
    }
    w64_call(C, f_gc_enable, 0);
    last_version = (int)(uint32_t)field(C, d, "version");
    if (g_out) fflush(g_out);
    spent = w64_now_ns() - t0; taken += did;
    if (did) w64_log("[packs] %d taken in %.1f ms (%d so far, %d in place)", did, (double)spent / 1e6, taken, g_nswap);
}

static void update(CPU *c)                                    /* Update(this, method), in place of the game's */
{
    uint64_t self = c->rcx;
    C = c;
    invoke(c, g_load, self, NULL, NULL);
    look(self);
    invoke(c, g_tasks, self, NULL, NULL);
    RETV();
}

/* Called each time the main thread looks for messages, once per frame, until the game's assets come through us. */
void w64_packs_poll(CPU *c)
{
    static uint64_t main_thread; static int on = -1, inside;
    unsigned long hp_present_count(void);
    if (!on) return;
    if (!main_thread) main_thread = w64_thread_id();
    if (w64_thread_id() != main_thread || inside) return;
    if (on < 0) on = list();
    if (!on || hp_present_count() < 2 || !api("il2cpp_domain_get")) return;       /* (an image: the engine has started) */
    inside = 1; on = 0; C = c;
    if (!ready()) { w64_log("[packs] this game has not all that it takes"); lacks("packs"); }
    else { wr64(g_update, w64_hostfn("packs_update", update)); w64_log("[packs] on, %d files", g_nfile); }
    inside = 0;
}
