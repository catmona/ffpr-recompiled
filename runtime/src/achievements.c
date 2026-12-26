/*
 * achievements.c - what a Steam client would remember: the progress and the achievements of each game.
 *
 * The games count for themselves. They ask Steam for the last numbers when they start (GetStat), send the new ones (SetStat)
 * and say what has been earned (SetAchievement). The goals are only in the game: AchievementManager.values has one entry for
 * each, with its name, its goal and how far it is, and one is earned when it gets to its goal. One name can have several
 * goals (monster_hunt: 100, 300 and 500). all_achievement has no goal: the game says when.
 *
 * <user dir>/achievements.txt, one per line (the app reads it too, Achievements.java and SteamSync.java):
 *   stat <name> <value>                       the most that the game sent; of a count that only Steam keeps, what was counted here
 *   save <name> <value>                       how much of it came with a save
 *   play <name> <from> <now>                  the same in the present run alone: at its start, and now
 *   run <when>                                when that run began
 *   born <when>                               since when there is this file; not in the ones from before that was written
 *   earned <name>                             what the game said was earned
 *   goal <name> <type> <goal> <now> <when> <how> <played>    an entry of the game; when = when it was first earned, in seconds since
 *                                             1970, 0 = not yet; played = when it was last earned by playing, 0 = never
 *   test 1                                    the orders of a test have played this game (W64_INPUT, W64_CTL). It stays for good:
 *                                             what such a game earned is not the player's, and the app never sends it to Steam
 *
 * How a goal was earned (how_t): by playing, or it came with a save. Each time a save is loaded, or a new game starts, a run begins:
 * what other saves had goes out of the game's memory (start_run), and the game is asked once to look at all its goals. What is there
 * then came with the save; what gets to its goal after that was earned by playing, also if another save had it before. When it is not
 * certain, it came with a save: the app sends those to Steam only if the player says so.
 * The list of the player is not of a run: a goal that was earned stays, and a number is the highest there ever was.
 *
 * If the player has signed in to Steam, the app leaves there the counts that only Steam keeps, in the file of W64_STEAM_COUNTS:
 * "stat <name> <what Steam has> <what was counted here by then>" (SteamSync.java). The game gets Steam's number and what was counted
 * here since, or our own if it is higher. Only our own is kept here: the other one is of the account. Nothing here waits for the
 * network: it is what is in the file.
 */
#define _GNU_SOURCE
#include "managed.h"
#include <errno.h>
#include <pthread.h>
#include <time.h>
#include <unistd.h>

#define MAX 128
#define NAME 48
#define TRIES 3
typedef enum { SAVE = 's', PLAYED = 'n', STEAM = 'c' } how_t;        /* STEAM: only because of a count of the account */
typedef struct { char name[NAME]; int value, base, seen, given, from, now; } stat_t;       /* base: the "save" line; given: a count, as the game knows it; from, now: "play" */
typedef struct { char name[NAME]; int type, goal, now; long long when, played; char how, done; } goal_t;      /* done: in this run */

void (*w64_achievement_earned)(const char *name, int goal, int count);

static pthread_mutex_t g_mu = PTHREAD_MUTEX_INITIALIZER;     /* the tables and the file */
static stat_t g_stat[MAX]; static int g_nstat;
static char g_earned[MAX][NAME]; static int g_nearned;
static goal_t g_goal[MAX]; static int g_ngoal;
static int g_based, g_tries;                 /* (main thread) the game has looked at all its goals since the last load; how often it could not */
static long long g_run, g_born;
static int g_test, g_loaded, g_unread;      /* g_unread: there is a file and it could not be read. It stays as it is */
static int g_changed;                        /* (atomic) the game has asked or said something: look at the goals */

static void path_of(char *out, size_t cap, const char *end) { snprintf(out, cap, "%s/achievements.txt%s", w64_userdir, end); }

static void save(void);
static int good(const char *s) { size_t n = s ? strlen(s) : 0; return n && n < NAME && !strpbrk(s, " \t\r\n"); }
/* The counts that are in no save: the defeated monsters, and in I to III all the gil that was ever got. */
static int counted(const char *name)
{
    uint32_t app = w64_steam_app();
    return !strcmp(name, "monster_hunt") || (!strcmp(name, "total_gil") && app >= 1173770 && app <= 1173790);
}
/* What the account has of a count: all, *here = with what was counted here since the app wrote it. 0 = nobody has signed in. The file
 * is read each time: it can get newer while the game starts, and a game asks for about thirty names, once. */
static int steam_count(const char *name, int counted_here, int *here)
{
    const char *p = getenv("W64_STEAM_COUNTS");
    FILE *f = p && *p && counted(name) ? fopen(p, "r") : NULL;
    char l[256], n[NAME];
    int v, then, found = 0;
    while (f && !found && fgets(l, sizeof l, f)) if (sscanf(l, "stat %47s %d %d", n, &v, &then) == 3 && !strcmp(n, name)) found = 1;
    if (f) fclose(f);
    if (!found) return 0;
    *here = counted_here > then ? v + (counted_here - then) : v;
    return v;
}
/* What no load replaces: those counts, the bestiary (a file of its own that all saves share) and all_achievement. */
static int lasting(const goal_t *g) { return g->goal <= 0 || g->type == 4 || counted(g->name); }
static long long later_than(long long t) { long long now = time(NULL); return now > t ? now : t + 1; }
static stat_t *stat_of(const char *name) { for (int i = 0; i < g_nstat; i++) if (!strcmp(g_stat[i].name, name)) return &g_stat[i]; return NULL; }
/* What the player has of a count, on the account or here. */
static int count_of(const stat_t *s, const char *name) { int own = s ? s->value : 0, here; return steam_count(name, own, &here) && here > own ? here : own; }
static int ordered(const char *name) { const char *v = getenv(name); return v && *v; }
static void load(void)                       /* (with g_mu) */
{
    char p[1200], l[256];
    if (g_loaded) return;
    g_loaded = 1;
    path_of(p, sizeof p, "");
    FILE *f = fopen(p, "r");
    int orders = ordered("W64_INPUT") || ordered("W64_CTL");
    if (!f) {
        g_unread = errno != ENOENT;
        if (g_unread) w64_log("[achievements] cannot read %s: nothing will be kept", p);
        else g_born = time(NULL);
        if (!g_unread && orders) { g_test = 1; save(); }
        return;
    }
    while (fgets(l, sizeof l, f)) {
        stat_t s = { .given = -1 }, *old; goal_t g; char e[NAME];
        int v, from, now, k;
        g.how = SAVE;
        g.done = 0;
        if (!strncmp(l, "test ", 5)) g_test = 1;
        else if (g_nstat < MAX && sscanf(l, "stat %47s %d", s.name, &s.value) == 2) { s.seen = s.value; g_stat[g_nstat++] = s; }
        else if (sscanf(l, "save %47s %d", e, &v) == 2) { if ((old = stat_of(e))) old->base = v; }
        else if (sscanf(l, "play %47s %d %d", e, &from, &now) == 3) { if ((old = stat_of(e))) { old->from = from; old->now = now; } }
        else if (!strncmp(l, "run ", 4)) g_run = atoll(l + 4);
        else if (!strncmp(l, "born ", 5)) g_born = atoll(l + 5);
        else if (g_nearned < MAX && sscanf(l, "earned %47s", e) == 1) memcpy(g_earned[g_nearned++], e, NAME);
        else if (g_ngoal < MAX && (k = sscanf(l, "goal %47s %d %d %d %lld %c %lld", g.name, &g.type, &g.goal, &g.now, &g.when, &g.how, &g.played)) >= 5) {
            if (k < 7) g.played = g.how == PLAYED ? g.when : 0;
            g_goal[g_ngoal++] = g;
        }
    }
    if (ferror(f)) { g_unread = 1; w64_log("[achievements] cannot read all of %s: nothing will be kept", p); }
    fclose(f);
    for (int i = 0; i < g_ngoal; i++)            /* (the account is gone, or another one is here) */
        if (g_goal[i].how == STEAM && count_of(stat_of(g_goal[i].name), g_goal[i].name) < g_goal[i].goal) g_goal[i].when = 0;
    if (orders && !g_test) { g_test = 1; save(); }
    w64_log("[achievements] %d goals, %d numbers%s", g_ngoal, g_nstat, g_test ? ", a test" : "");
}

static void save(void)                       /* (with g_mu) */
{
    char p[1200], tmp[1200];
    if (g_unread) return;
    path_of(p, sizeof p, "");
    path_of(tmp, sizeof tmp, ".new");
    FILE *f = fopen(tmp, "w");
    if (!f) { w64_log("[achievements] cannot write %s", tmp); return; }
    if (g_test) fputs("test 1\n", f);
    for (int i = 0; i < g_nstat; i++) {
        fprintf(f, "stat %s %d\n", g_stat[i].name, g_stat[i].value);
        if (g_stat[i].base) fprintf(f, "save %s %d\n", g_stat[i].name, g_stat[i].base);
        if (g_stat[i].now) fprintf(f, "play %s %d %d\n", g_stat[i].name, g_stat[i].from, g_stat[i].now);
    }
    if (g_run) fprintf(f, "run %lld\n", g_run);
    if (g_born) fprintf(f, "born %lld\n", g_born);
    for (int i = 0; i < g_nearned; i++) fprintf(f, "earned %s\n", g_earned[i]);
    for (int i = 0; i < g_ngoal; i++) {
        const goal_t *g = &g_goal[i];
        fprintf(f, "goal %s %d %d %d %lld %c %lld\n", g->name, g->type, g->goal, g->now, g->when, g->how, g->played);
    }
    int bad = fflush(f) || ferror(f) || fsync(fileno(f));
    if (fclose(f) || bad || rename(tmp, p)) { w64_log("[achievements] cannot write %s", p); unlink(tmp); }
}

static int has_earned(const char *s) { for (int i = 0; i < g_nearned; i++) if (!strcmp(g_earned[i], s)) return 1; return 0; }
static void changed(void) { __atomic_store_n(&g_changed, 1, __ATOMIC_RELEASE); }

/* ---- what steam.c asks and says ---- */
int w64_stat_get(const char *name, int *value)               /* 0 = it was never set */
{
    if (!good(name)) return 0;
    pthread_mutex_lock(&g_mu);
    load();
    stat_t *s = stat_of(name);
    int found = s != NULL, here;
    if (counted(name) && steam_count(name, s ? s->value : 0, &here) && !s && g_nstat < MAX) {        /* (to know what the game has been told) */
        s = &g_stat[g_nstat++];
        *s = (stat_t){ .given = -1 };
        strcpy(s->name, name);
    }
    if (s) { *value = counted(name) ? (s->given = count_of(s, name)) : s->value; found |= *value != 0; }
    pthread_mutex_unlock(&g_mu);
    changed();
    return found;
}
void w64_stat_set(const char *name, int value)
{
    if (!good(name)) return;
    pthread_mutex_lock(&g_mu);
    load();
    stat_t *s = stat_of(name);
    if (!s && g_nstat < MAX) { s = &g_stat[g_nstat++]; *s = (stat_t){ .given = -1 }; strcpy(s->name, name); changed(); }
    if (s && counted(name)) {                                /* the game counts on from what it was told: only what it adds is ours */
        int from = s->given >= 0 ? s->given : s->value;
        if (value > from) { s->value += value - from; changed(); }
        s->given = value;
    } else if (s && value > s->value) { s->value = value; changed(); }
    else if (s && value != s->now) changed();                /* (a new run has less than there ever was) */
    pthread_mutex_unlock(&g_mu);
}
int w64_achievement_get(const char *name)
{
    pthread_mutex_lock(&g_mu);
    load();
    int r = name && has_earned(name);
    pthread_mutex_unlock(&g_mu);
    return r;
}
void w64_achievement_set(const char *name)
{
    if (!good(name)) return;
    pthread_mutex_lock(&g_mu);
    load();
    if (!has_earned(name) && g_nearned < MAX) { strcpy(g_earned[g_nearned++], name); changed(); }
    pthread_mutex_unlock(&g_mu);
}

/* ---- the goals of the game (its main thread) ---- */
static uint32_t offset(CPU *c, uint64_t klass, const char *name)
{
    API(class_get_field_from_name); API(field_get_offset);
    uint64_t f = klass ? w64_call(c, f_class_get_field_from_name, 2, klass, PTR(name)) : 0;
    if (!f) w64_log("[achievements] no field %s", name);
    return f ? (uint32_t)w64_call(c, f_field_get_offset, 1, f) : 0;
}
static int ascii(uint64_t s, char *to)       /* a text of the game that is a name: 0 = it is not */
{
    int n = s ? (int)rd32(s + 16) : 0;
    if (n <= 0 || n >= NAME) return 0;
    for (int i = 0; i < n; i++) {
        uint32_t u = rd16(s + 20 + 2 * (uint64_t)i);
        if (u <= ' ' || u > '~') return 0;
        to[i] = (char)u;
    }
    to[n] = 0;
    return 1;
}
/* Reads the goals into to[]: how many, 0 = the game does not have them yet, -1 = this game has no such thing.
 * clear: and sets to 0, in the game, how far it is with each one that a save decides. */
static int read_goals(CPU *c, goal_t *to, int clear)
{
    static uint64_t manager, elem; static uint32_t o_name, o_type, o_now, o_goal;
    if (!manager) manager = method_of(c, class_of(c, "Assembly-CSharp", "Last.Management", "AchievementManager"), "get_Instance", 0);
    if (!manager) return -1;
    uint64_t v = field(c, invoke(c, manager, 0, NULL, NULL), "values"), items = field(c, v, "_items");
    int n = items ? (int)(uint32_t)field(c, v, "_size") : 0, k = 0;
    for (int i = 0; i < n && k < MAX; i++) {
        uint64_t o = rd64(items + 32 + 8 * (uint64_t)i);
        if (!o) continue;
        if (!elem) {
            elem = class_of_object(c, o);
            o_name = offset(c, elem, "achievmentId"); o_type = offset(c, elem, "type");      /* (spelled like this in the game) */
            o_now = offset(c, elem, "progressCurrentValue"); o_goal = offset(c, elem, "progressMaxValue");
        }
        if (!o_name || !o_type || !o_now || !o_goal) return -1;
        goal_t g = { .type = (int)rd32(o + o_type), .goal = (int)rd32(o + o_goal), .now = (int)rd32(o + o_now) };
        if (!ascii(rd64(o + o_name), g.name)) continue;
        if (clear && !lasting(&g)) wr32(o + o_now, 0);
        to[k++] = g;
    }
    return k;
}

/* Whether the player stands on the map, with a save that is all there. A load, from the title or not, brings new objects, and that ends
 * what was known (g_based): saveData, that only UserDataManager.FromJson replaces, and the flags, that only DataStorage.Deserialize
 * does. Saving leaves both. A new game empties the old ones, but it only starts from the title. */
static int on_the_map(CPU *c)
{
    static uint64_t m_user, m_flags, user, flags; static int calm;
    if (!m_user) m_user = method_of(c, class_of(c, "Assembly-CSharp", "Last.Management", "UserDataManager"), "Instance", 0);
    if (!m_flags) m_flags = method_of(c, class_of(c, "Assembly-CSharp", "Last.Interpreter", "DataStorage"), "get_Instance", 0);
    int state = game_state(c), in = state >= 0 && state != GS_TITLE;
    uint64_t u = in ? field(c, invoke(c, m_user, 0, NULL, NULL), "saveData") : 0, f = in ? field(c, invoke(c, m_flags, 0, NULL, NULL), "global") : 0;
    if (!u || !f || u != user || f != flags) { g_based = g_tries = calm = 0; user = u; flags = f; return 0; }
    calm = state == GS_PLAYER || state == GS_RIDE ? calm + 1 : 0;
    return calm > 1;
}
/* A run begins. The game fills its memory of the goals when it starts, that memory only goes up, and no load empties it: what another
 * save had would hide what is earned now. So it is emptied (was[], *n: what it had), and the game looks at all its goals, as it does
 * after each scene: that brings back what this save has. 0 = it could not. After some tries it is left alone until the next load, and
 * nothing that comes before that counts as earned by playing. */
static int start_run(CPU *c, goal_t *was, int *n)
{
    static uint64_t instance, update; static int said;
    uint64_t k = instance ? 0 : class_of(c, "Assembly-CSharp", "Last.Management", "AchievementManager");
    if (!instance) { instance = method_of(c, k, "get_Instance", 0); update = method_of(c, k, "UpdateUserStatus", 0); }
    uint64_t o = invoke(c, instance, 0, NULL, NULL);
    int failed = 1;
    if (o && (*n = read_goals(c, was, 1)) > 0) invoke(c, update, o, NULL, &failed);
    if (failed && ++g_tries == TRIES) w64_log("[achievements] the game cannot look at its goals: what it earns now counts as come with the save");
    if (!failed && !said++) w64_log("[achievements] a save is loaded: what it has is known");
    return !failed;
}

/* Called each time the main thread looks for messages, once per frame. The goals are only read some frames after the game
 * has said something, all at once: the end of a scene sends all its numbers together. */
void w64_achievements_poll(CPU *c)
{
    static uint64_t main_thread; static int inside, frame, off, awake;
    static goal_t now[MAX], was[MAX];
    if (!main_thread) main_thread = w64_thread_id();
    if (inside || off || w64_thread_id() != main_thread) return;
    if (!awake && !(awake = __atomic_load_n(&g_changed, __ATOMIC_ACQUIRE))) return;        /* (its classes are not there before) */
    if (++frame % 30) return;
    int said = __atomic_exchange_n(&g_changed, 0, __ATOMIC_ACQ_REL);
    inside = 1;
    int before = 0, all = on_the_map(c) && !g_based && g_tries < TRIES && start_run(c, was, &before), played = g_based;
    int n = said || all ? read_goals(c, now, 0) : 0, fresh = 0, again = 0, first = 0, whole = 1;
    inside = 0;
    if (all) { g_based = 1; g_run = later_than(g_run); }
    if (n < 0) { off = 1; w64_log("[achievements] this game does not say its goals"); }
    if (!said && !all) return;
    pthread_mutex_lock(&g_mu);
    for (int i = 0; i < g_nstat; i++) {
        stat_t *s = &g_stat[i];
        if (s->value != s->seen && !played && !counted(s->name)) s->base = s->value;
        s->seen = s->value;
    }
    for (int i = 0; i < n; i++) {
        int k = 0;
        while (k < g_ngoal && (strcmp(g_goal[k].name, now[i].name) || g_goal[k].goal != now[i].goal)) k++;
        if (k == MAX) break;
        if (k == g_ngoal) { g_goal[g_ngoal++] = now[i]; g_goal[k].how = SAVE; }
        goal_t *g = &g_goal[k];
        stat_t *s = stat_of(g->name);
        int full = g->goal > 0 && now[i].now >= g->goal, mine = played && full && !g->done, here = 0, own = s ? s->value : 0;
        int most = i < before && was[i].now > now[i].now ? was[i].now : now[i].now;
        g->type = now[i].type;
        if (lasting(g) || most > g->now) g->now = most;
        g->done = (char)full;
        if (s && (played || all) && !counted(g->name)) { s->now = now[i].now; if (all) s->from = s->now; }
        if (g->when ? !mine : g->goal <= 0 || most < g->goal) continue;
        how_t how = mine ? PLAYED : SAVE;
        if (!g->when && counted(g->name) && own < g->goal && (steam_count(g->name, own, &here) >= g->goal || here < g->goal)) how = STEAM;
        if (how == PLAYED) g->played = later_than(g->played);
        g->how = (char)how;
        w64_log("[achievements] earned %s %d (%c)%s", g->name, g->goal, g->how, g->when ? " again" : "");
        if (g->when) { if (!again++ && !fresh) first = k; continue; }
        g->when = (long long)time(NULL);
        if (how != STEAM && !fresh++) first = k;              /* (the account had it: nothing to say) */
    }
    /* all_achievement has no goal: the game says when, and it only knows of this run. The list knows of all of them. */
    for (int i = 0; i < g_ngoal; i++) whole &= g_goal[i].goal <= 0 || g_goal[i].when;
    for (int i = 0; i < g_ngoal && n > 0; i++) {
        goal_t *g = &g_goal[i];
        if (g->goal > 0 || g->when || !(whole || has_earned(g->name))) continue;
        g->when = (long long)time(NULL);
        g->how = played ? PLAYED : SAVE;
        if (!has_earned(g->name) && g_nearned < MAX) strcpy(g_earned[g_nearned++], g->name);
        w64_log("[achievements] earned %s (%c)", g->name, g->how);
        if (!fresh++) first = i;
    }
    save();
    goal_t g = g_goal[first];
    pthread_mutex_unlock(&g_mu);
    if ((fresh || again) && w64_achievement_earned) w64_achievement_earned(g.name, g.goal, fresh);
}
