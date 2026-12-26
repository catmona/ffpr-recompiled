/*
 * run.c - runs on the map of the world as on the others, if the player asks for it (W64_RUN=1).
 *
 * The games have a run button and an "always run", and leave both out on the map of the world: there the way of moving stays as it
 * was (FieldPlayerKeyController.OnTouchPadCallback). So it can be set from here with the game's own ChangeMoveState, which does
 * nothing while the party rides. The map counts its steps, not the time: as many monsters come as on foot.
 */
#include "managed.h"

enum { WALK, RUN };
#define B 0x2000                                              /* (XInput) the run button of the games */
uint16_t w64_pad_buttons(void);

/* Called each time the main thread looks for messages, once per frame. */
void w64_run_poll(CPU *c)
{
    static uint64_t main_thread, m_ui, m_world, m_shot, m_user, m_config, m_always, m_change; static uint32_t o_state;
    static int inside, on = -1, warm, frame, last = -1;
    if (on < 0) { const char *e = getenv("W64_RUN"); on = e && *e == '1'; }
    if (!on) return;
    if (!main_thread) main_thread = w64_thread_id();
    if (w64_thread_id() != main_thread || inside) return;
    if (warm < 300) { warm += api("il2cpp_domain_get") != 0; return; }          /* the engine has started by then */
    if (++frame % 4) return;
    inside = 1;
    if (!m_ui) {
        API(class_get_field_from_name); API(field_get_offset);
        uint64_t map = class_of(c, "Assembly-CSharp", "Last.Map", "MapUIManager"), user = class_of(c, "Assembly-CSharp", "Last.Management", "UserDataManager");
        uint64_t who = class_of(c, "Assembly-CSharp", "Last.Entity.Field", "FieldPlayer"), f = who ? w64_call(c, f_class_get_field_from_name, 2, who, PTR("moveState")) : 0;
        m_ui = method_of(c, map, "get_Instance", 0); m_world = method_of(c, map, "CheckCurrentWorldMap", 0);
        m_shot = method_of(c, class_of(c, "Assembly-CSharp", "Last.Map", "MapScreenShotProcedure"), "get_Instance", 0);
        m_user = method_of(c, user, "Instance", 0); m_config = method_of(c, user, "get_Config", 0);
        m_always = method_of(c, class_of(c, "Assembly-CSharp", "Last.Data.User", "Config"), "get_IsAutoDash", 0);
        m_change = method_of(c, who, "ChangeMoveState", 2);
        o_state = f ? (uint32_t)w64_call(c, f_field_get_offset, 1, f) : 0;
        if (!method_of(c, class_of(c, "Assembly-CSharp", "Last.Management", "SceneManager"), "GetCurrentSubSceneManager", 0) || !m_ui || !m_world || !m_shot || !m_user || !m_config || !m_always || !m_change || !o_state) { on = 0; inside = 0; w64_log("[run] this game has no such thing"); lacks("run"); return; }
    }
    uint64_t ui = game_state(c) == GS_PLAYER ? invoke(c, m_ui, 0, NULL, NULL) : 0;
    if (ui && (w64_call(c, rd64(m_world), 2, ui, m_world) & 0xFF)) {
        uint64_t who = field(c, field(c, invoke(c, m_shot, 0, NULL, NULL), "fieldController"), "player"), user = invoke(c, m_user, 0, NULL, NULL), config = user ? invoke(c, m_config, user, NULL, NULL) : 0;
        int now = who ? (int)rd32(who + o_state) : -1;
        int always = config && (int)w64_call(c, rd64(m_always), 2, config, m_always), want = always != ((w64_pad_buttons() & B) != 0) ? RUN : WALK; uint8_t no = 0;
        void *a[2] = { &want, &no };
        if (config && (now == WALK || now == RUN) && now != want) invoke(c, m_change, who, a, NULL);
        if (want != last && config) { last = want; w64_log("[run] %s", want == RUN ? "runs" : "walks"); }
    }
    inside = 0;
}
