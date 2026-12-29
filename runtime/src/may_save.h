#ifndef W64_MAY_SAVE_H
#define W64_MAY_SAVE_H
#include "managed.h"
#define MS static __attribute__((unused))
MS uint64_t of(CPU *c, const char *ns, const char *name) { return class_of(c, "Assembly-CSharp", ns, name); }
MS uint64_t one(CPU *c, const char *ns, const char *name, const char *how) { return invoke(c, method_of(c, of(c, ns, name), how, 0), 0, NULL, NULL); }
MS int yes(CPU *c, uint64_t o, const char *name, int unsure)
{
    int failed = 1; uint64_t b = o ? invoke(c, method_of(c, class_of_object(c, o), name, 0), o, NULL, &failed) : 0;
    return failed || !b ? unsure : *(uint8_t *)(uintptr_t)(b + 16) != 0;
}
MS int none(CPU *c, uint64_t o, const char *name, uint64_t bits)
{
    API(class_get_field_from_name);
    return w64_call(c, f_class_get_field_from_name, 2, class_of_object(c, o), PTR(name)) && !(field(c, o, name) & bits);
}
enum { MAY_LACKS = -1, MAY_NOT, MAY_SOON, MAY_NOW };
MS int may_save(CPU *c)
{
    if (game_state(c) != GS_PLAYER) return MAY_NOT;
    uint64_t map = find_object(c, of(c, "", "FieldMap")), timers = one(c, "Last.Management", "TimerInstanceManager", "get_Instance"), scripts = find_object(c, of(c, "Last.Interpreter", "Integrator"));
    uint64_t all = one(c, "Serial", "ProviderManager", "get_Instance"), flags = all ? invoke(c, method_of(c, class_of_object(c, all), "get_SpcialFlagProvider", 0), all, NULL, NULL) : 0;
    uint64_t who = field(c, field(c, map, "fieldController"), "player");
    if (!map || !timers || !scripts || !flags || !who) return MAY_NOT;
    if (!method_of(c, class_of_object(c, flags), "CanOpenFieldMenu", 0)) return MAY_LACKS;
    if (!none(c, timers, "<GrobalTimer>k__BackingField", ~0ull) || !none(c, scripts, "working", 0xFF) || !none(c, scripts, "reservedScript", ~0ull) || !yes(c, flags, "CanOpenFieldMenu", 0)) return MAY_NOT;
    if (yes(c, who, "get_IsMoving", 0)) return MAY_SOON;
    return !yes(c, who, "get_IsMoving", 1) && yes(c, map, "IsGameUiOperable", 0) ? MAY_NOW : MAY_NOT;
}
#endif
