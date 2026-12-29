/*
 * wait.c - Final Fantasy IV, V and VI: the time of a battle stands still for as long as the player chooses, if the player asks for it (W64_WAIT=1).
 *
 * All of it is in one method, BattleProgressATB.Update: the gauges of both sides, the time until a spell is cast, the time of the conditions.
 * The games' own Wait mode returns from it at once while the list of spells or things or their target is open (BattleInfomationController.IsWaiting:
 * states 2 to 5), but not while the commands themselves, a plain target or the equipment are. Here it is so for every state but none, in the
 * Active mode too: the entry of Update in the table of its class holds NotActProgressTurn meanwhile, an empty method of the same class.
 * What has begun goes on, as in the Wait mode: BattlePlayController carries out acts without this method.
 *
 * The time goes on:
 * - while the player holds the buttons to run away (the party only gets away with time), and with auto-battle;
 * - with a time limit (TimerInstanceManager.GrobalTimer): such a battle is as the game wants it, as for speed.c;
 * - for one frame of the engine when an act is over, so that who has fallen in it leaves the line of those who choose;
 * - and whatever has happened: while there is nobody in that line (BattleATBOrderUiStack), or somebody who has fallen. Only Update takes them out.
 *
 * This is asked at every message, also several times in one frame: a frame is over when the engine has counted it.
 */
#include "managed.h"

/* WHY: Il2CppClass of metadata 24 as Unity 2019.4 lays it out; hold() wants to find the method there before it changes anything. */
#define VTABLE_COUNT 0x122
#define VTABLE 0x130

static uint64_t g_at, g_code, g_method;                       /* the entry that is changed now, and what belongs there */
static int hold(CPU *c, uint64_t k, int on)
{
    if (g_at && !on) { wr64(g_at, g_code); wr64(g_at + 8, g_method); g_at = 0; }
    if (g_at || !on) return 1;
    uint64_t goes = method_of(c, k, "Update", 0), stands = method_of(c, k, "NotActProgressTurn", 0), at = k + VTABLE;
    int n = rd16(k + VTABLE_COUNT), i = 0;
    if (!goes || !stands) return 0;
    while (i < n && i < 1024 && (rd64(at + 16 * (uint64_t)i + 8) != goes || rd64(at + 16 * (uint64_t)i) != rd64(goes))) i++;
    if (i == n || i == 1024) return 0;
    g_at = at + 16 * (uint64_t)i; g_code = rd64(g_at); g_method = goes;
    wr64(g_at, rd64(stands)); wr64(g_at + 8, stands);
    return 1;
}
static uint64_t one(CPU *c, const char *ns, const char *name, const char *how) { return invoke(c, method_of(c, class_of(c, "Assembly-CSharp", ns, name), how, 0), 0, NULL, NULL); }
static uint64_t ask(CPU *c, uint64_t o, const char *name) { return o ? invoke(c, method_of(c, class_of_object(c, o), name, 0), o, NULL, NULL) : 0; }
/* Whether everybody in the line can choose; no answer is a no. */
static int can(CPU *c, uint64_t time)
{
    static uint64_t m_fallen;
    if (!m_fallen) m_fallen = method_of(c, class_of(c, "Assembly-CSharp", "Last.Systems", "ConditionUtility"), "IsGameOverByUnit", 1);
    uint64_t line = field(c, field(c, time, "battleATBOrderUiStack"), "orderUiStack"), it = field(c, line, "_items");
    int n = it ? (int)(uint32_t)field(c, line, "_size") : 0;
    for (int i = 0; i < n; i++) {
        void *a[1] = { (void *)(uintptr_t)ask(c, ask(c, rd64(it + 32 + 8 * (uint64_t)i), "get_BattleUnitDataInfo"), "get_Parameter") };
        uint64_t box = a[0] ? invoke(c, m_fallen, 0, a, NULL) : 0;
        if (!box || *(uint8_t *)(uintptr_t)(box + 16)) return 0;
    }
    return n > 0;
}
static int yes(CPU *c, uint64_t o, const char *name) { return (field(c, o, name) & 0xFF) != 0; }

/* The first that this version of the game does not have, NULL = all there. */
static const char *lacking(CPU *c)
{
    static const struct { const char *ns, *name, *what; int n; } need[] = {      /* n: how many arguments, -1 = a field */
        { "Last.Management", "SceneManager", "GetCurrentSubSceneManager", 0 }, { "Last.UI", "BattleUIManager", "get_Instance", 0 }, { "Last.UI", "BattleUIManager", "controller", -1 },
        { "Last.UI.KeyInput", "BattleMenuController", "infomationController", -1 }, { "Last.UI.KeyInput", "BattleMenuController", "<IsEscape>k__BackingField", -1 }, { "Last.UI.KeyInput", "BattleMenuController", "<IsAuto>k__BackingField", -1 },
        { "Last.UI.KeyInput", "BattleInfomationController", "stateMachine", -1 }, { "Last.Management", "TimerInstanceManager", "get_Instance", 0 }, { "Last.Management", "TimerInstanceManager", "<GrobalTimer>k__BackingField", -1 },
        { "Last.Battle", "BattlePlugManager", "Instance", 0 }, { "Last.Battle", "BattlePlugManager", "<BattleProgress>k__BackingField", -1 }, { "Last.Battle", "BattlePlugManager", "<BattleActExection>k__BackingField", -1 },
        { "Last.Battle", "BattleActExection", "GetStatingAct", 0 }, { "Last.Battle", "BattleUtility", "IsStagingEnd", 0 }, { "Last.Battle", "BattleProgressATB", "battleATBOrderUiStack", -1 },
        { "Last.Battle", "BattleATBOrderUiStack", "orderUiStack", -1 }, { "Last.Systems", "ConditionUtility", "IsGameOverByUnit", 1 }, { "Last.Battle", "BattleUnitData", "get_BattleUnitDataInfo", 0 }, { "Last.Battle", "BattleProgressATB", "Update", 0 }, { "Last.Battle", "BattleProgressATB", "NotActProgressTurn", 0 } };
    API(class_get_field_from_name);
    for (size_t i = 0; i < sizeof need / sizeof *need; i++) {
        uint64_t k = class_of(c, "Assembly-CSharp", need[i].ns, need[i].name);
        if (!k || !(need[i].n < 0 ? w64_call(c, f_class_get_field_from_name, 2, k, PTR(need[i].what)) : method_of(c, k, need[i].what, need[i].n))) return need[i].what;
    }
    return NULL;
}

/* Called each time the main thread looks for messages, once per frame. */
void w64_wait_poll(CPU *c)
{
    int w64_deck_game(void);
    static uint64_t main_thread, m_count; static int inside, on = -1, warm, frame, acting, fights, through = -1, able = 1;
    if (on < 0) { const char *e = getenv("W64_WAIT"); on = e && *e == '1' && w64_deck_game() >= 4; }
    if (!on) return;
    if (!main_thread) main_thread = w64_thread_id();
    if (w64_thread_id() != main_thread || inside) return;
    if (warm < 300) { warm += api("il2cpp_domain_get") != 0; return; }          /* the engine has started by then */
    if (!fights && ++frame % 4) return;
    inside = 1;
    const char *no = warm++ == 300 ? lacking(c) : NULL;
    if (!no && !m_count && !(m_count = method_of(c, class_of(c, "UnityEngine.CoreModule", "UnityEngine", "Time"), "get_frameCount", 0))) no = "get_frameCount";
    if (warm > 1000) warm = 301;
    int now = !no && game_state(c) == GS_BATTLE;
    if (now != fights) { hold(c, 0, 0); acting = 0; through = -1; if (now) w64_log("[wait] a battle"); }
    fights = now;
    if (now) {
        uint64_t menu = field(c, one(c, "Last.UI", "BattleUIManager", "get_Instance"), "controller"), box = ask(c, field(c, field(c, menu, "infomationController"), "stateMachine"), "get_Current");
        int chooses = box && (int)rd32(box + 16) > 0, limit = field(c, one(c, "Last.Management", "TimerInstanceManager", "get_Instance"), "<GrobalTimer>k__BackingField") != 0;
        uint64_t plug = one(c, "Last.Battle", "BattlePlugManager", "Instance"), time = field(c, plug, "<BattleProgress>k__BackingField"), k = class_of_object(c, time);
        box = ask(c, field(c, plug, "<BattleActExection>k__BackingField"), "GetStatingAct");
        int acts = box && *(uint8_t *)(uintptr_t)(box + 16);
        box = one(c, "Last.Battle", "BattleUtility", "IsStagingEnd");
        if (!box || !*(uint8_t *)(uintptr_t)(box + 16)) acts = 1;               /* (in IV and V Update does nothing until then) */
        int count = (int)w64_call(c, rd64(m_count), 1, m_count);
        if (acting && !acts) through = count;
        else if (count != through) through = -1;
        acting = acts;
        int was = able; able = !chooses || can(c, time);
        if (was && !able) w64_log("[wait] nobody in the line, or somebody who has fallen: the time goes on");
        if (k && !strncmp(class_name(c, k), "BattleProgressATB", 17) && !hold(c, k, chooses && !limit && through < 0 && able && !yes(c, menu, "<IsEscape>k__BackingField") && !yes(c, menu, "<IsAuto>k__BackingField"))) no = "table of BattleProgressATB";
    }
    if (no) { on = 0; w64_log("[wait] this game has no %s", no); lacks("wait"); }
    inside = 0;
}
