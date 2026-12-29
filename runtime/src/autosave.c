#include "may_save.h"
#include <pthread.h>
#include <time.h>
#include <unistd.h>

#define AUTO_SLOT 21
enum { NOTHING, ASKED, SAVING };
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
static void because(const char *why)
{
    char p[1300]; snprintf(p, sizeof p, "%s/left.no", w64_userdir);
    if (!why) { unlink(p); return; }
    FILE *f = fopen(p, "wb");
    if (f) { fputs(why, f); fclose(f); }
}
void w64_autosave_back(void) { wish(ASKED, NOTHING); because(NULL); }
void w64_autosave_wait(int ms)
{
    struct timespec end;
    clock_gettime(CLOCK_REALTIME, &end);
    end.tv_nsec += (long)ms * 1000000;
    end.tv_sec += end.tv_nsec / 1000000000; end.tv_nsec %= 1000000000;
    pthread_mutex_lock(&g_mu);
    while (g_wish && !pthread_cond_timedwait(&g_cv, &g_mu, &end)) {}
    int late = g_wish == ASKED;
    if (late) g_wish = NOTHING;
    pthread_mutex_unlock(&g_mu);
    if (late) because("here");
}

static uint64_t ask(CPU *c, uint64_t o, const char *name) { return o ? invoke(c, method_of(c, class_of_object(c, o), name, 0), o, NULL, NULL) : 0; }
static const char *lacking(CPU *c)
{
    static const struct { const char *in, *ns, *name, *what; int n; } need[] = {
        { "Assembly-CSharp", "Last.Management", "SaveSlotManager", "Instance", 0 }, { "Assembly-CSharp", "Last.Management", "SaveSlotManager", "CloudConvertEncryptData", 1 },
        { "Assembly-CSharp", "Last.Management", "SaveSlotData", ".ctor", 0 }, { "Assembly-CSharp", "Last.Management", "SaveSlotData", "set_Id", 1 }, { "Assembly-CSharp", "Last.Management", "SaveSlotData", "set_UserData", 1 },
        { "Assembly-CSharp", "Last.Management", "SaveSlotData", "set_ConfigData", 1 }, { "Assembly-CSharp", "Last.Management", "SaveSlotData", "set_MapData", 1 }, { "Assembly-CSharp", "Last.Management", "SaveSlotData", "set_DataStorage", 1 },
        { "Assembly-CSharp", "Last.Management", "SaveSlotData", "set_TimeStamp", 1 }, { "Assembly-CSharp", "Last.Management", "SaveSlotData", "set_IsCompleteFlag", 1 }, { "Assembly-CSharp", "Last.Management", "UserDataManager", "Instance", 0 },
        { "Assembly-CSharp", "Last.Management", "UserDataManager", "ToJSON", 1 }, { "Assembly-CSharp", "Last.Management", "UserDataManager", "ConfigToJSON", 0 }, { "Assembly-CSharp", "Last.Management", "UserDataManager", "GetCompleteFlag", 0 },
        { "Assembly-CSharp", "Last.Map", "SaveMapManager", "get_Instance", 0 }, { "Assembly-CSharp", "Last.Map", "SaveMapManager", "ToJson", 1 }, { "Assembly-CSharp", "Last.Interpreter", "DataStorage", "get_Instance", 0 },
        { "Assembly-CSharp", "Last.Interpreter", "DataStorage", "Serialize", 0 }, { "mscorlib", "System", "DateTime", "get_Now", 0 }, { "mscorlib", "System", "DateTime", "ToString", 0 },
        { "Assembly-CSharp", "", "FieldMap", "IsGameUiOperable", 0 }, { "Assembly-CSharp", "Last.Entity.Field", "FieldPlayer", "get_IsMoving", 0 }, { "Assembly-CSharp", "Last.Management", "TimerInstanceManager", "get_Instance", 0 },
        { "Assembly-CSharp", "Serial", "ProviderManager", "get_Instance", 0 }, { "Assembly-CSharp", "Serial", "ProviderManager", "get_SpcialFlagProvider", 0 } };
    for (size_t i = 0; i < sizeof need / sizeof *need; i++) if (!method_of(c, class_of(c, need[i].in, need[i].ns, need[i].name), need[i].what, need[i].n)) return need[i].what;
    return NULL;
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
// WHY: il2cpp_runtime_invoke wants the value of a DateTime, not its box: for a value type it takes 16 off, and the method adds them again.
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
    static uint64_t main_thread; static int inside; static const char *lack = "";
    if (!main_thread) main_thread = w64_thread_id();
    if (w64_thread_id() != main_thread || inside || !g_wish) return;
    inside = 1;
    int up = api("il2cpp_domain_get") != 0;
    if (up && lack && !*lack && (lack = lacking(c))) lacks("autosave");
    int is = !up || w64_quick_shut() ? MAY_NOT : lack ? MAY_LACKS : may_save(c);
    if (is == MAY_LACKS && !lack) { lack = "CanOpenFieldMenu"; lacks("autosave"); }
    int state = up ? game_state(c) : 0, open = state >= GS_MAP && state != GS_TITLE;      /* (at the title there is nothing to lose, and nothing to be told) */
    if (is <= MAY_NOT && wish(ASKED, NOTHING)) {
        w64_log("[autosave] %s%s", is == MAY_LACKS ? "this game has no " : "not here", is == MAY_LACKS ? lack : "");
        because(is == MAY_LACKS ? "lacks" : open ? "here" : NULL);
    }
    if (is == MAY_NOW && wish(ASKED, SAVING)) {
        uint64_t t = w64_now_ns(); int ok = save(c);
        w64_log("[autosave] %s in %.0f ms", ok ? "saved" : "NOT saved", (double)(w64_now_ns() - t) / 1e6);
        because(ok ? NULL : "failed");
        wish(SAVING, NOTHING);
    }
    inside = 0;
}
