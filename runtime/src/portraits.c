/*
 * portraits.c - in the dialogue, the portrait of the party member who speaks, if the player asks for it (W64_PORTRAITS=1).
 *
 * Who speaks is the name that the game writes on the plate of the box; it is looked for among the names of the player's characters. The
 * portrait is the one of the game's own menu, which keeps them all loaded from its start (ResourceManager.completeAssetDic). It stands in a
 * window of its own to the left of the box, a copy of the box's, and hangs from it: the game shows, hides and moves both at once. The box
 * and its text stay as they are, so no line can be covered or cut, in any language. Without room for it on that side, or without a
 * portrait, there is only the box.
 *
 * In I and III the party has no lines, and the player may give the heroes any name, also that of somebody who does speak: nothing is done there.
 */
#include "managed.h"
#include <math.h>

#define NAME "ffpr_portrait"
#define HIGH 200                                              /* the portrait, at most, in the 1080 lines of the game's screen */
#define RIM 24                                                /* around it, in its window */
#define GAP 12                                                /* to the box */
#define EDGE 24                                               /* to the edge of the screen */
#define PLATE 60                                              /* a plate is 42 high: a taller one already holds a picture that somebody has put there */

int w64_deck_game(void);

static CPU *C;
static struct {
    uint64_t manager, users, owned, name, status, job, config, faces, master, asset, resources;
    uint64_t clone, rename, transform, find, child, object, component, active, sprite, rect, position, local, room;
    uint64_t low, high, pivot, place, size;
} m;
static uint64_t g_image;                                      /* the type of an Image, as an object */

static uint64_t unity(const char *name) { return class_of(C, "UnityEngine.CoreModule", "UnityEngine", name); }
static uint64_t games(const char *ns, const char *name) { return class_of(C, "Assembly-CSharp", ns, name); }
static int ready(void)
{
    API(class_get_type); API(type_get_object); API(gchandle_new);
    uint64_t who = games("Last.Data.User", "OwnedCharacterData"), users = games("Last.Management", "UserDataManager"), config = games("Last.Management", "SystemConfig");
    uint64_t o = unity("Object"), t = unity("Transform"), r = unity("RectTransform"), g = unity("GameObject"), image = class_of(C, "UnityEngine.UI", "UnityEngine.UI", "Image");
    m.manager = method_of(C, games("Last.Message", "MessageWindowManager"), "get_Instance", 0);
    m.users = method_of(C, users, "Instance", 0); m.owned = method_of(C, users, "get_OwnedCharacterList", 0);
    m.name = method_of(C, who, "get_Name", 0); m.status = method_of(C, who, "get_characterStatusId", 0); m.job = method_of(C, who, "get_JobId", 0);
    m.config = method_of(C, config, "Instance", 0); m.faces = method_of(C, config, "IsFaceImage", 0);
    m.master = method_of(C, games("Last.Data.Master", "MasterManager"), "get_Instance", 0);
    m.asset = method_of(C, games("Last.Data", "CharacterAssetNameProvider"), "GetAssetName", 4);
    m.resources = method_of(C, games("Last.Management", "ResourceManager"), "get_Instance", 0);
    m.clone = method_taking(C, o, "Instantiate", 2, 0, "UnityEngine.Object"); m.rename = method_of(C, o, "set_name", 1);
    m.transform = method_of(C, g, "get_transform", 0); m.active = method_of(C, g, "SetActive", 1); m.component = method_taking(C, g, "GetComponent", 1, 0, "System.Type");
    m.object = method_of(C, unity("Component"), "get_gameObject", 0);
    m.find = method_of(C, t, "Find", 1); m.child = method_of(C, t, "GetChild", 1); m.position = method_of(C, t, "get_position", 0); m.local = method_of(C, t, "InverseTransformPoint", 1);
    m.sprite = method_of(C, image, "set_sprite", 1); m.rect = method_of(C, unity("Sprite"), "get_rect", 0); m.room = method_of(C, r, "get_rect", 0);
    m.low = method_of(C, r, "set_anchorMin", 1); m.high = method_of(C, r, "set_anchorMax", 1); m.pivot = method_of(C, r, "set_pivot", 1);
    m.place = method_of(C, r, "set_anchoredPosition", 1); m.size = method_of(C, r, "set_sizeDelta", 1);
    for (uint64_t *p = (uint64_t *)&m; p < (uint64_t *)(&m + 1); p++) if (!*p) { w64_log("[portraits] this game has not all that it takes (%d)", (int)(p - (uint64_t *)&m)); lacks("portraits"); return 0; }
    g_image = image ? w64_call(C, f_type_get_object, 1, w64_call(C, f_class_get_type, 1, image)) : 0;
    return g_image && w64_call(C, f_gchandle_new, 2, g_image, (uint64_t)0);
}

static uint64_t get(uint64_t method, uint64_t o) { return invoke(C, method, o, NULL, NULL); }
static uint64_t with(uint64_t method, uint64_t o, uint64_t x) { void *a[1] = { (void *)(uintptr_t)x }; return invoke(C, method, o, a, NULL); }
static int number(uint64_t method, uint64_t o) { uint64_t b = get(method, o); return b ? (int)rd32(b + 16) : 0; }
static int reals(uint64_t box, float *to, int n) { if (box) memcpy(to, (void *)(uintptr_t)(box + 16), (size_t)n * 4); return box != 0; }
static void pair(uint64_t method, uint64_t o, float x, float y) { float v[2] = { x, y }; with(method, o, PTR(v)); }
static void show(uint64_t o, int on) { uint8_t yes = on != 0; with(m.active, o, PTR(&yes)); }
static uint64_t text(const char *s) { API(string_new); return w64_call(C, f_string_new, 1, PTR(s)); }

/* The texts of the game: the length at 16, UTF-16 from 20 on. */
static int length(uint64_t s) { return s ? (int)rd32(s + 16) : 0; }
static int same(uint64_t a, uint64_t b) { return length(a) == length(b) && !memcmp((void *)(uintptr_t)(a + 20), (void *)(uintptr_t)(b + 20), (size_t)length(a) * 2); }

/* The picture that is loaded under .../<group>/Default_00. */
static uint64_t picture(uint64_t group)
{
    static const char name[] = "/default_00";
    uint64_t d = field(C, get(m.resources, 0), "completeAssetDic"), e = field(C, d, "entries");
    int n = e ? (int)(uint32_t)field(C, d, "count") : 0, k = length(group), last = (int)sizeof name - 1;
#define SMALL(s, i) (rd16((s) + 20 + 2 * (uint64_t)(i)) | 32)
    for (int i = 0; i < n; i++) {                             /* { hash, next, key, value } */
        uint64_t x = e + 32 + 24 * (uint64_t)i, key = rd64(x + 8);
        int from = (int)rd32(x) < 0 ? 0 : length(key) - last - k, j = 0;
        if (from < 1 || rd16(key + 20 + 2 * (uint64_t)(from - 1)) != '/') continue;
        while (j < last && SMALL(key, from + k + j) == (name[j] | 32)) j++;
        if (j < last) continue;
        for (j = 0; j < k && SMALL(key, from + j) == SMALL(group, j); ) j++;
        if (j == k) return strcmp(class_name(C, class_of_object(C, rd64(x + 16))), "Sprite") ? 0 : rd64(x + 16);
    }
    return 0;
}
/* The portrait of the character of that name, 0 = it is none of the party's, or two who do not look the same have it. */
static uint64_t portrait(uint64_t name, uint8_t *face)
{
    uint64_t l = get(m.owned, get(m.users, 0)), it = field(C, l, "_items"), box = get(m.faces, get(m.config, 0)), found = 0;
    int n = it ? (int)(uint32_t)field(C, l, "_size") : 0;
    *face = box && *(uint8_t *)(uintptr_t)(box + 16);
    for (int i = 0; i < n; i++) {
        uint64_t who = rd64(it + 32 + 8 * (uint64_t)i);
        if (!who || !same(get(m.name, who), name)) continue;
        int status = number(m.status, who), job = number(m.job, who);
        void *a[4] = { (void *)(uintptr_t)get(m.master, 0), &status, &job, face };
        uint64_t asset = invoke(C, m.asset, 0, a, NULL);
        if (found && !same(asset, found)) return 0;
        found = asset;
    }
    return length(found) ? picture(found) : 0;
}
/* How much of the screen is free to the left of the box. */
static float room(uint64_t manager, uint64_t box)
{
    float at[3], own[4], all[4];
    uint64_t parent = field(C, field(C, manager, "fieldMessageParentControler"), "view"), screen = parent ? get(m.transform, get(m.object, parent)) : 0;
    if (!screen || !reals(get(m.position, box), at, 3) || !reals(with(m.local, screen, PTR(at)), at, 3) || !reals(get(m.room, box), own, 4) || !reals(get(m.room, screen), all, 4)) return 0;
    return at[0] + own[0] - all[0];
}

/* window: the window of the box (its picture, its frame). name: who speaks. */
static void stand(uint64_t manager, uint64_t window, uint64_t name)
{
    uint64_t box = get(m.transform, window), mine = with(m.find, box, text(NAME)), object = mine ? get(m.object, mine) : 0;
    uint8_t face = 0; float r[4]; int first = 0;
    uint64_t sprite = length(name) ? portrait(name, &face) : 0;
    if (!sprite || !reals(get(m.rect, sprite), r, 4) || !(r[2] >= 1) || !(r[3] >= 1)) { if (object) show(object, 0); return; }
    /* A game without portraits shows the figure of the fight in its menu: 32x32, of which it fills the part from (2, 2) to (20, 28). */
    float w = face ? r[2] : 18, h = face ? r[3] : 26, x = face ? 0 : 5, y = face ? 0 : -1, k = floorf(HIGH / fmaxf(w, h));
    if (k < 1) k = HIGH / fmaxf(w, h);
    float wide = w * k + 2 * RIM, high = h * k + 2 * RIM;
    if (room(manager, box) < GAP + wide + EDGE) { if (object) show(object, 0); return; }
    if (!object) {
        void *copy[2] = { (void *)(uintptr_t)window, (void *)(uintptr_t)box }, *part[2];
        int failed;
        object = invoke(C, m.clone, 0, copy, &failed);
        if (failed || !object) return;
        with(m.rename, object, text(NAME));
        mine = get(m.transform, object);
        uint64_t back = with(m.child, mine, PTR(&first));
        part[0] = (void *)(uintptr_t)(back ? get(m.object, back) : 0); part[1] = (void *)(uintptr_t)mine;
        if (!back || !invoke(C, m.clone, 0, part, NULL)) { show(object, 0); return; }
    }
    int last = 2;                                             /* (the window has two pictures; the third one is ours) */
    uint64_t inner = with(m.child, mine, PTR(&last)), image = inner ? with(m.component, get(m.object, inner), g_image) : 0;
    if (!image) { show(object, 0); return; }
    with(m.sprite, image, sprite);
    pair(m.low, inner, .5f, .5f); pair(m.high, inner, .5f, .5f); pair(m.pivot, inner, .5f, .5f);
    pair(m.place, inner, x * k, y * k); pair(m.size, inner, r[2] * k, r[3] * k);
    pair(m.low, mine, 0, 0); pair(m.high, mine, 0, 0); pair(m.pivot, mine, 1, 0);
    pair(m.place, mine, -GAP, 0); pair(m.size, mine, wide, high);
    show(object, 1);
}

/* Called each time the main thread looks for messages, once per frame. */
void w64_portraits_poll(CPU *c)
{
    static uint64_t main_thread; static int on = -1, inside, warm, frame, in, playing, said; static uint16_t last[64];
    if (on < 0) { const char *e = getenv("W64_PORTRAITS"); on = e && *e == '1' && w64_deck_game() != 1 && w64_deck_game() != 3; }
    if (!on) return;
    if (!main_thread) main_thread = w64_thread_id();
    if (w64_thread_id() != main_thread || inside) return;
    if (warm < 300) { warm += api("il2cpp_domain_get") != 0; return; }          /* the engine has started by then */
    inside = 1; C = c;
    API(gc_disable); API(gc_enable);
    if (warm == 300) { warm++; if (!ready()) { on = 0; inside = 0; return; } }
    if (frame++ % 30 == 0) in = game_state(c) >= GS_READY;
    uint64_t manager = in ? get(m.manager, 0) : 0, window = manager ? field(c, manager, "fieldWindowController") : 0;
    if (window && window == field(c, manager, "currentWindowController")) {
        uint64_t view = field(c, window, "view"), name = field(c, field(c, view, "spekerText"), "m_Text"), pane = field(c, view, "windowObject");
        int n = length(name) < 64 ? length(name) : 63, now = (uint8_t)field(c, manager, "isPlaying");
        if (pane && ((now && !playing) || last[0] != n || (n && memcmp(last + 1, (void *)(uintptr_t)(name + 20), (size_t)n * 2)))) {
            float plate[4] = { 0 };
            last[0] = (uint16_t)n;
            if (n) memcpy(last + 1, (void *)(uintptr_t)(name + 20), (size_t)n * 2);
            w64_call(c, f_gc_disable, 0);                     /* the objects that the answers bring are only held from here */
            uint64_t sprite = field(c, field(c, view, "speakerBaseImage"), "m_Sprite");
            if (sprite) reals(get(m.rect, sprite), plate, 4);
            stand(manager, pane, plate[3] > PLATE ? 0 : name);
            w64_call(c, f_gc_enable, 0);
            if (!said) { said = 1; w64_log("[portraits] on, plate of %.0fx%.0f", (double)plate[2], (double)plate[3]); }
        }
        playing = now;
    } else playing = 0;
    inside = 0;
}
