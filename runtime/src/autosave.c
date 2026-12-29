#include "managed.h"
#include <pthread.h>
#include <time.h>
#include <unistd.h>

#define AUTO_SLOT 21
enum { NOTHING, ASKED, SAVING };
enum { NEVER, SOON, NOW };
static pthread_mutex_t g_mu = PTHREAD_MUTEX_INITIALIZER;
static pthread_cond_t g_cv = PTHREAD_COND_INITIALIZER;
static volatile int g_wish;

static int wish(int from, int to)
{
    pthread_mutex_lock(&g_mu);
    int is = g_wish == from;
    if (is) { g_wish = to; pthread_cond_broadcast(&g_cv); }
    pthread_mutex_unlock(&g_mu);
    return is;
}
void w64_autosave_ask(void) { wish(NOTHING, ASKED); }
void w64_autosave_wait(int ms)
{
    struct timespec end;
    clock_gettime(CLOCK_REALTIME, &end);
    end.tv_nsec += (long)ms * 1000000;
    end.tv_sec += end.tv_nsec / 1000000000; end.tv_nsec %= 1000000000;
    pthread_mutex_lock(&g_mu);
    while (g_wish && !pthread_cond_timedwait(&g_cv, &g_mu, &end)) {}
    if (g_wish == ASKED) g_wish = NOTHING;
    pthread_mutex_unlock(&g_mu);
}

static uint64_t of(CPU *c, const char *ns, const char *name) { return class_of(c, "Assembly-CSharp", ns, name); }
static uint64_t one(CPU *c, const char *ns, const char *name, const char *how) { return invoke(c, method_of(c, of(c, ns, name), how, 0), 0, NULL, NULL); }
static uint64_t ask(CPU *c, uint64_t o, const char *name) { return o ? invoke(c, method_of(c, class_of_object(c, o), name, 0), o, NULL, NULL) : 0; }
static int yes(CPU *c, uint64_t o, const char *name) { uint64_t b = ask(c, o, name); return b && *(uint8_t *)(uintptr_t)(b + 16); }
static int no(CPU *c, uint64_t o, const char *name) { uint64_t b = ask(c, o, name); return b && !*(uint8_t *)(uintptr_t)(b + 16); }
static int none(CPU *c, uint64_t o, const char *name, uint64_t bits)
{
    API(class_get_field_from_name);
    return o && w64_call(c, f_class_get_field_from_name, 2, class_of_object(c, o), PTR(name)) && !(field(c, o, name) & bits);
}
static int when(CPU *c)
{
    if (game_state(c) != GS_PLAYER) return NEVER;
    uint64_t map = find_object(c, of(c, "", "FieldMap")), timers = one(c, "Last.Management", "TimerInstanceManager", "get_Instance");
    uint64_t scripts = find_object(c, of(c, "Last.Interpreter", "Integrator")), flags = ask(c, one(c, "Serial", "ProviderManager", "get_Instance"), "get_SpcialFlagProvider");
    if (!none(c, timers, "<GrobalTimer>k__BackingField", ~0ull) || !none(c, scripts, "working", 0xFF) || !none(c, scripts, "reservedScript", ~0ull) || !yes(c, flags, "CanOpenFieldMenu")) return NEVER;
    uint64_t who = field(c, field(c, map, "fieldController"), "player");
    if (yes(c, who, "get_IsMoving")) return SOON;
    return no(c, who, "get_IsMoving") && yes(c, map, "IsGameUiOperable") ? NOW : NEVER;
}

static int set(CPU *c, uint64_t slot, const char *name, uint64_t value)
{
    void *a[1] = { (void *)(uintptr_t)value }; int failed = 1;
    if (slot && value) invoke(c, method_of(c, class_of_object(c, slot), name, 1), slot, a, &failed);
    return !failed;
}
static int text(CPU *c, uint64_t slot, const char *name, uint64_t s) { return s && rd32(s + 16) && set(c, slot, name, s); }
static int write_out(uint64_t bytes)
{
    char to[1300], new[1300];
    snprintf(to, sizeof to, "%s/left.sav", w64_userdir); snprintf(new, sizeof new, "%s/left.new", w64_userdir);
    uint32_t n = bytes ? rd32(bytes + 24) : 0;
    FILE *f = n ? fopen(new, "wb") : NULL;
    if (!f) return 0;
    int ok = fwrite("\xEF\xBB\xBF", 3, 1, f) == 1 && fwrite((void *)(uintptr_t)(bytes + 32), n, 1, f) == 1 && !fflush(f) && !fsync(fileno(f));
    if (fclose(f) || !ok) { unlink(new); return 0; }
    return !rename(new, to);
}
static int save(CPU *c)
{
    API(gc_disable); API(gc_enable); API(object_new);
    int id = AUTO_SLOT, failed = 1, ok; uint8_t off = 0; void *a[2] = { &off, NULL }, *shot[2] = { NULL, &off };
    w64_call(c, f_gc_disable, 0);
    uint64_t k = of(c, "Last.Management", "SaveSlotData"), slot = k ? w64_call(c, f_object_new, 1, k) : 0, slots = one(c, "Last.Management", "SaveSlotManager", "Instance");
    uint64_t user = one(c, "Last.Management", "UserDataManager", "Instance"), map = one(c, "Last.Map", "SaveMapManager", "get_Instance");
    uint64_t date = class_of(c, "mscorlib", "System", "DateTime"), today = invoke(c, method_of(c, date, "get_Now", 0), 0, NULL, NULL);
    if (slot && slots && user && map && today) invoke(c, method_of(c, k, ".ctor", 0), slot, NULL, &failed);
    ok = !failed && text(c, slot, "set_MapData", invoke(c, method_of(c, class_of_object(c, map), "ToJson", 1), map, a, NULL)) &&
         text(c, slot, "set_UserData", invoke(c, method_of(c, class_of_object(c, user), "ToJSON", 1), user, a, NULL)) && text(c, slot, "set_ConfigData", ask(c, user, "ConfigToJSON")) &&
         text(c, slot, "set_DataStorage", ask(c, one(c, "Last.Interpreter", "DataStorage", "get_Instance"), "Serialize")) && set(c, slot, "set_Id", PTR(&id)) &&
         text(c, slot, "set_TimeStamp", invoke(c, method_of(c, date, "ToString", 0), today + 16, NULL, NULL));
    uint64_t done = ok ? ask(c, user, "GetCompleteFlag") : 0;
    ok = done && set(c, slot, "set_IsCompleteFlag", done + 16);
    shot[0] = (void *)(uintptr_t)slot;
    if (ok) invoke(c, method_of(c, class_of_object(c, slots), "SetTexturePath", 2), slots, shot, NULL);
    a[0] = shot[0];
    ok = ok && write_out(invoke(c, method_of(c, class_of_object(c, slots), "CloudConvertEncryptData", 1), 0, a, NULL));
    w64_call(c, f_gc_enable, 0);
    return ok;
}

void w64_autosave_poll(CPU *c)
{
    static uint64_t main_thread; static int inside;
    if (!main_thread) main_thread = w64_thread_id();
    if (w64_thread_id() != main_thread || inside || !g_wish) return;
    inside = 1;
    int is = api("il2cpp_domain_get") && !w64_quick_shut() ? when(c) : NEVER;
    if (is == NEVER && wish(ASKED, NOTHING)) w64_log("[autosave] not here");
    if (is == NOW && wish(ASKED, SAVING)) {
        uint64_t t = w64_now_ns(); int ok = save(c);
        w64_log("[autosave] %s in %.0f ms", ok ? "saved" : "NOT saved", (double)(w64_now_ns() - t) / 1e6);
        wish(SAVING, NOTHING);
    }
    inside = 0;
}
