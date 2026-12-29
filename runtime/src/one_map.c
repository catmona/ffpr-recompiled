/*
 * one_map.c - the game's small map is not seen while the second screen shows its own map, if the player asks for it.
 *
 * There are two: UiMiniMap in a place and GpsOverlayController in the world, both held by MapUIManager. They are shrunk to nothing and get their
 * size back. The game's own way to put the first one away (SwitchActiveMiniMapImage) is not used for this: it writes into the save. For
 * the game both are where they always are, so nothing else changes, also not the picture and the marks that deck.c takes.
 *
 * The game's button for them wins: a press while they are away brings them back, until the second screen is closed. In a place the press has
 * put the map away for the game too, and in the save; it is undone with the same call. In the world it goes to the next size, as always.
 */
#include "managed.h"

static volatile int g_want;
/* As nativeWant (Deck.java): 0 = no panel; with 8 = it shows its map, and the player wants only that one. */
void w64_one_map_want(int want) { g_want = want; }

static uint64_t ask(CPU *c, uint64_t o, const char *name) { return o ? invoke(c, method_of(c, class_of_object(c, o), name, 0), o, NULL, NULL) : 0; }
static uint64_t one(CPU *c, const char *ns, const char *name) { return invoke(c, method_of(c, class_of(c, "Assembly-CSharp", ns, name), "get_Instance", 0), 0, NULL, NULL); }

static struct { float was[3]; int away; } g_map[2];
static void see(CPU *c, int i, uint64_t map, int hide)
{
    if (!map || (!hide && !g_map[i].away)) return;
    uint64_t t = ask(c, map, "get_transform"), box = ask(c, t, "get_localScale"); float now[3], none[3] = { 0, 0, 0 };
    if (!box) return;
    memcpy(now, (void *)(uintptr_t)(box + 16), sizeof now);
    int gone = now[0] == 0 && now[1] == 0;                    /* (after a load it is another one, in its own size) */
    if (hide && !gone) memcpy(g_map[i].was, now, sizeof now);
    void *a[1] = { hide ? none : g_map[i].was };
    if (hide != gone) invoke(c, method_of(c, class_of_object(c, t), "set_localScale", 1), t, a, NULL);
    if (hide != g_map[i].away) w64_log("[one map] %s: %s", i ? "world" : "place", hide ? "away" : "back");
    g_map[i].away = hide;
}

/* Called each time the main thread looks for messages, once per frame. */
void w64_one_map_poll(CPU *c)
{
    static uint64_t main_thread; static int inside, warm, frame, pressed, played, on, size, looked, none;
    int want = g_want;
    if (!(want & 8) && !g_map[0].away && !g_map[1].away) { played = 0; if (!want) pressed = 0; return; }
    if (!main_thread) main_thread = w64_thread_id();
    if (w64_thread_id() != main_thread || inside) return;
    if (warm < 300) { warm += api("il2cpp_domain_get") != 0; return; }          /* the engine has started by then */
    if (none || ++frame % 4) return;
    inside = 1;
    if (!looked) {
        looked = 1;
        none = !method_of(c, class_of(c, "Assembly-CSharp", "Last.Map", "MapUIManager"), "get_Instance", 0);
        if (none) { w64_log("[one map] this game has no MapUIManager"); lacks("map"); inside = 0; return; }
    }
    int state = game_state(c), plays = state == GS_PLAYER || state == GS_RIDE;
    uint64_t ui = state >= GS_MAP && state != GS_TITLE ? one(c, "Last.Map", "MapUIManager") : 0, world = field(c, ui, "gpsOverlay");
    uint64_t save = field(c, ui ? one(c, "Last.Map", "SaveMapManager") : 0, "<SaveData>k__BackingField");
    if (!want) pressed = 0;
    if (ui && save) {
        int on_now = (field(c, save, "minimapEnable") & 0xFF) != 0, size_now = (int)(uint32_t)field(c, world, "switchSizeIndex");
        if (want & 8 && !pressed && plays && played && (on_now != on || size_now != size)) {
            pressed = 1;
            if (on && !on_now) { ask(c, ui, "SwitchActiveMiniMapImage"); on_now = (field(c, save, "minimapEnable") & 0xFF) != 0; }
            w64_log("[one map] the game's button: it is seen again");
        }
        on = on_now; size = size_now; played = plays;
        int hide = want & 8 && !pressed;
        see(c, 0, field(c, ui, "minimap"), hide);
        see(c, 1, world, hide);
    } else played = 0;
    inside = 0;
}
