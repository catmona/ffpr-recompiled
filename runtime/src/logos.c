/*
 * logos.c - goes past the logos at the start, if the player asks for it (W64_SKIP_LOGOS=1).
 *
 * SceneSplash shows them with a SplashController, whose states are 1 to come, 2 the logos, 3 the network and 4 the title. It is
 * asked for the last one, as at their end. The scene still waits for what it loads in the meantime: only the pictures go.
 */
#include "managed.h"

#define TITLE 4

/* Called each time the main thread looks for messages, once per frame, until the logos are over. */
void w64_logos_poll(CPU *c)
{
    static uint64_t main_thread; static int inside, on = -1, frame;
    unsigned long hp_present_count(void);
    if (on < 0) { const char *e = getenv("W64_SKIP_LOGOS"); on = e && *e == '1'; }
    if (!on) return;
    if (!main_thread) main_thread = w64_thread_id();
    if (w64_thread_id() != main_thread || inside || hp_present_count() < 2) return;       /* (an image: the engine has started) */
    if (++frame % 4 || !api("il2cpp_domain_get")) return;
    if (frame > 7200) { on = 0; w64_log("[logos] not found"); return; }                   /* two minutes */
    inside = 1;
    uint64_t splash = class_of(c, "Assembly-CSharp", "", "SceneSplash");
    if (!splash) { on = 0; inside = 0; w64_log("[logos] this game has no such thing"); lacks("logos"); return; }
    uint64_t scene = find_object(c, splash);
    uint64_t states = scene ? field(c, field(c, scene, "splashContent"), "stateMachine") : 0, k = class_of_object(c, states);
    uint64_t box = states ? invoke(c, method_of(c, k, "get_Current", 0), states, NULL, NULL) : 0;
    if (box) {
        int at = (int)rd32(box + 16), to = TITLE, failed = 0;
        void *a[1] = { &to };
        if (at < TITLE) invoke(c, method_of(c, k, "Change", 1), states, a, &failed);
        w64_log("[logos] state %d: %s", at, at >= TITLE ? "over" : failed ? "they stay" : "skipped");
        if (failed) lacks("logos");
        on = 0;
    }
    inside = 0;
}
