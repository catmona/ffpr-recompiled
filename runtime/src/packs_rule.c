/*
 * packs_rule.c - what of a pack may take the place of a file of the game (packs.c), without anything of the game running.
 *
 * Packs carry whole folders: nearly all of a pack of colours is plain copies of the game's files, and some of them are copies of an older
 * version, without an instruction that sets a flag of the story, or with fewer people in a scene. So a file is only taken when what it
 * changes is seen to be harmless:
 *   map (json)       colours and nothing else: texts that begin with #
 *   script (json)    as many instructions, with the same labels, and the same ones apart from sound, fades and waits
 *   message (txt)    line by line, by its key: what only the game has stays
 *   table (csv)      the same, and only the tables of what things look like (..._asset)
 *   picture (png)    of the same size (packs.c)
 * What it is, is what the game has at that address, whatever the ending of the pack's file says. Letters are UTF-8 or the file is refused.
 */
#include "packs.h"
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

static const char *skip_mark(const char *s, size_t *n) { if (*n >= 3 && !memcmp(s, "\xEF\xBB\xBF", 3)) { *n -= 3; return s + 3; } return s; }

static int letters(const char *s, size_t n)                    /* UTF-8, and nothing that only looks like it */
{
    const uint8_t *p = (const uint8_t *)s, *e = p + n;
    while (p < e) {
        uint32_t u = *p, k = u < 0x80 ? 0 : u >> 5 == 6 ? 1 : u >> 4 == 14 ? 2 : u >> 3 == 30 ? 3 : 4;
        if (k > 3 || (size_t)(e - p) <= k) return 0;
        if (k) u &= 0x3Fu >> k;
        for (uint32_t i = 1; i <= k; i++) { if (p[i] >> 6 != 2) return 0; u = u << 6 | (p[i] & 0x3F); }
        if ((k == 1 && u < 0x80) || (k == 2 && (u < 0x800 || u >> 11 == 27)) || (k == 3 && (u < 0x10000 || u > 0x10FFFF))) return 0;
        p += k + 1;
    }
    return 1;
}

/* ---- json ---- */
typedef struct { const char *s; uint32_t n; } word_t;          /* a text with its quotes, a number, true, or one of { } [ ] : , */
static int words_of(const char *s, size_t n, word_t **to)      /* how many, -1 = not json */
{
    size_t cap = n / 3 + 16, k = 0;
    word_t *w = malloc(cap * sizeof *w);
    const char *e = s + n;
    while (w && s < e) {
        const char *a = s;
        if (*s == ' ' || *s == '\t' || *s == '\r' || *s == '\n') { s++; continue; }
        if (strchr("{}[]:,", *s)) s++;
        else if (*s == '"') {
            for (s++; s < e && *s != '"'; s++) if (*s == '\\') s++;
            if (s++ >= e) break;
        } else {
            while (s < e && !strchr("{}[]:,\" \t\r\n", *s)) s++;
            if (s == a) break;
        }
        if (k == cap) { word_t *m = realloc(w, (cap *= 2) * sizeof *w); if (!m) break; w = m; }
        w[k++] = (word_t){ a, (uint32_t)(s - a) };
    }
    if (!w || s != e || !k) { free(w); return -1; }
    *to = w;
    return (int)k;
}
static int number(word_t w, double *to)
{
    char b[40], *end;
    if (!w.n || w.n >= sizeof b || (*w.s != '-' && (*w.s < '0' || *w.s > '9'))) return 0;
    memcpy(b, w.s, w.n); b[w.n] = 0;
    *to = strtod(b, &end);
    return !*end;
}
static int same(word_t a, word_t b)
{
    double x, y;
    return (a.n == b.n && !memcmp(a.s, b.s, a.n)) || (number(a, &x) && number(b, &y) && x == y);
}
static int is(word_t w, const char *s) { return w.n == strlen(s) && !memcmp(w.s, s, w.n); }
static int colour(word_t w) { return w.n > 2 && w.s[1] == '#'; }

static int close_of(const word_t *w, int n, int open)          /* the place of the bracket that ends this one */
{
    int deep = 0;
    for (int i = open; i < n; i++) {
        if (w[i].n != 1) continue;
        if (*w[i].s == '{' || *w[i].s == '[') deep++;
        else if ((*w[i].s == '}' || *w[i].s == ']') && --deep == 0) return i;
    }
    return -1;
}
static int list_of(const word_t *w, int n, int *end)           /* "Mnemonics": [ ... ], the instructions of a script; -1 = none */
{
    for (int i = 0; i + 2 < n; i++) if (is(w[i], "\"Mnemonics\"") && is(w[i + 1], ":") && is(w[i + 2], "[")) return (*end = close_of(w, n, i + 2)) < 0 ? -1 : i + 2;
    return -1;
}
static uint64_t mix(uint64_t h, const char *s, size_t n) { while (n--) h = (h ^ (uint8_t)*s++) * 1099511628211ull; return h; }

typedef struct { word_t label; uint64_t all; int harmless; } order_t;
/* One instruction: { "label": , "mnemonic": , "operands": { "iValues": [], "rValues": [], "sValues": [] }, ... }. What is 0 or empty does not count. */
static int order_of(const word_t *w, int from, int to, order_t *o)
{
    static const char *const quiet[] = { "\"Nop\"", "\"Wait\"", "\"PlayBGM\"", "\"StopBGM\"", "\"PauseBGM\"", "\"FadeOut\"", "\"FadeIn\"", "\"PlaySE\"" };
    word_t what = { 0 }, first = { 0 };
    memset(o, 0, sizeof *o);
    o->all = 1469598103934665603ull;
    for (int i = from + 1; i + 2 < to; i++) {
        if (!is(w[i + 1], ":")) continue;
        if (is(w[i], "\"label\"")) o->label = w[i + 2];
        else if (is(w[i], "\"mnemonic\"")) { what = w[i + 2]; o->all = mix(o->all, what.s, what.n); }
        else if ((is(w[i], "\"iValues\"") || is(w[i], "\"rValues\"") || is(w[i], "\"sValues\"")) && is(w[i + 2], "[")) {
            int end = close_of(w, to + 1, i + 2), k = 0, texts = w[i].s[1] == 's';
            if (end < 0) return 0;
            for (int j = i + 3; j < end; j++) {
                double v = 0; char at[8];
                if (is(w[j], ",")) { k++; continue; }
                if (number(w[j], &v) ? v == 0 : w[j].n <= 2) continue;
                if (texts && !k) first = w[j];
                snprintf(at, sizeof at, "%c%d=", w[i].s[1], k);
                o->all = mix(o->all, at, strlen(at));
                if (number(w[j], &v)) o->all = mix(o->all, (const char *)&v, sizeof v); else o->all = mix(o->all, w[j].s, w[j].n);
            }
            i = end;
        }
    }
    for (size_t i = 0; i < sizeof quiet / sizeof *quiet; i++) o->harmless |= is(what, quiet[i]);
    o->harmless |= is(what, "\"SysCall\"") && is(first, "\"\xE3\x82\xAD\xE3\x83\xBC\xE5\x85\xA5\xE5\x8A\x9B\xE5\xBE\x85\xE3\x81\xA1\"");       /* (waits for a button) */
    return what.n != 0;
}
static int orders(const word_t *w, int from, int to, order_t **out)
{
    int n = 0, cap = 0; order_t *o = NULL;
    for (int i = from + 1; i < to; i++) {
        if (is(w[i], ",")) continue;
        int end = is(w[i], "{") ? close_of(w, to + 1, i) : -1;
        if (n == cap) { order_t *m = realloc(o, (size_t)(cap = cap * 2 + 256) * sizeof *o); if (!m) { free(o); return -1; } o = m; }
        if (end < 0 || !order_of(w, i, end, &o[n++])) { free(o); return -1; }
        i = end;
    }
    *out = o;
    return n;
}
static int by_number(const void *a, const void *b) { uint64_t x = *(const uint64_t *)a, y = *(const uint64_t *)b; return x < y ? -1 : x > y; }
static int scripts_alike(const word_t *a, int na, const word_t *b, int nb)
{
    int ea, eb, la = list_of(a, na, &ea), lb = list_of(b, nb, &eb), ok = 0, n, m, x = 0, y = 0;
    order_t *p = NULL, *q = NULL; uint64_t *h = NULL, *g = NULL;
    if (la < 0 || lb != la || na - ea != nb - eb) return 0;
    for (int i = 0; i < la; i++) if (!same(a[i], b[i])) return 0;
    for (int i = 0; i < na - ea; i++) if (!same(a[ea + i], b[eb + i])) return 0;
    n = orders(a, la, ea, &p); m = n < 0 ? -1 : orders(b, lb, eb, &q);
    if (n > 0 && n == m && (h = malloc((size_t)n * 8)) && (g = malloc((size_t)n * 8))) {
        ok = 1;
        for (int i = 0; i < n; i++) {
            ok &= same(p[i].label, q[i].label);
            if (!p[i].harmless) h[x++] = p[i].all;
            if (!q[i].harmless) g[y++] = q[i].all;
        }
        qsort(h, (size_t)x, 8, by_number); qsort(g, (size_t)y, 8, by_number);
        ok &= x == y && !memcmp(h, g, (size_t)x * 8);
    }
    free(p); free(q); free(h); free(g);
    return ok;
}
static int json(const char *game, size_t n, const char *pack, size_t m, const char **why)
{
    word_t *a = NULL, *b = NULL; int na = words_of(game, n, &a), nb = words_of(pack, m, &b), r = PACK_REFUSED, only = na == nb, other = 0, e;
    if (nb < 0) *why = "broken";
    else if (na < 0) *why = "kind";
    else {
        for (int i = 0; only && i < na; i++) if (!same(a[i], b[i])) { other = 1; only = a[i].s[0] == '"' && b[i].s[0] == '"' && colour(a[i]) && colour(b[i]); }
        if (only) r = other ? PACK_TAKEN : PACK_SAME;
        else if (list_of(a, na, &e) >= 0) { if (scripts_alike(a, na, b, nb)) r = PACK_TAKEN; else *why = "script"; }
        else *why = "map";
    }
    free(a); free(b);
    return r;
}

/* ---- lines with a key ---- */
typedef struct { const char *key, *s; uint32_t k, n, at; } line_t;
static int key_of(const char *s, size_t n, int csv, line_t *l)
{
    size_t k = 0;
    while (n && (s[n - 1] == '\r' || s[n - 1] == '\n')) n--;
    if (csv) while (k < n && s[k] >= '0' && s[k] <= '9') k++;
    else for (size_t i = 0; i < n; i++) if (s[i] == '\t') k = i;                /* (the last one) */
    if (!k || k >= n || (csv && s[k] != ',')) return 0;
    *l = (line_t){ .key = s, .s = s, .k = (uint32_t)k, .n = (uint32_t)n };
    return 1;
}
static int by_key(const void *a, const void *b)
{
    const line_t *x = a, *y = b; uint32_t n = x->k < y->k ? x->k : y->k; int c = memcmp(x->key, y->key, n);
    return c ? c : x->k != y->k ? (x->k < y->k ? -1 : 1) : 0;
}
static int by_key_then_place(const void *a, const void *b) { int c = by_key(a, b); return c ? c : ((const line_t *)a)->at < ((const line_t *)b)->at ? -1 : 1; }
static int lines_of(const char *s, size_t n, int csv, line_t **to)
{
    int k = 0, cap = 0, j = 0; line_t *l = NULL;
    for (const char *e = s + n; s < e; ) {
        const char *end = memchr(s, '\n', (size_t)(e - s)); end = end ? end + 1 : e;
        if (k == cap) { line_t *m = realloc(l, (size_t)(cap = cap * 2 + 256) * sizeof *l); if (!m) { free(l); return -1; } l = m; }
        if (key_of(s, (size_t)(end - s), csv, &l[k])) { l[k].at = (uint32_t)k; k++; }
        s = end;
    }
    if (k) qsort(l, (size_t)k, sizeof *l, by_key_then_place);
    for (int i = 0; i < k; i++) if (i + 1 == k || by_key(&l[i], &l[i + 1])) l[j++] = l[i];       /* of the same key the last one counts */
    *to = l;
    return j;
}
static size_t first_line(const char *s, size_t n) { const char *e = memchr(s, '\n', n); n = e ? (size_t)(e - s) : n; while (n && s[n - 1] == '\r') n--; return n; }
static int merge(const char *game, size_t n, const char *pack, size_t m, int csv, char **out, size_t *out_n, const char **why)
{
    line_t *l = NULL, now; int k = lines_of(pack, m, csv, &l), changed = 0; size_t o = 0;
    char *used = k > 0 ? calloc((size_t)k, 1) : NULL, *b = malloc(n + m + 2 * (size_t)(k > 0 ? k : 0) + 8);
    if (k <= 0 || !used || !b) { free(l); free(used); free(b); *why = k ? "kind" : "broken"; return PACK_REFUSED; }
    for (const char *s = game, *e = game + n; s < e; ) {
        const char *end = memchr(s, '\n', (size_t)(e - s)); end = end ? end + 1 : e;
        line_t *p = key_of(s, (size_t)(end - s), csv, &now) ? bsearch(&now, l, (size_t)k, sizeof *l, by_key) : NULL;
        if (p) used[p - l] = 1;
        if (p && (p->n != now.n || memcmp(p->s, now.s, now.n))) {
            memcpy(b + o, p->s, p->n); o += p->n;
            memcpy(b + o, s + now.n, (size_t)(end - s) - now.n); o += (size_t)(end - s) - now.n;         /* (the end of the line as it was) */
            changed++;
        } else { memcpy(b + o, s, (size_t)(end - s)); o += (size_t)(end - s); }
        s = end;
    }
    for (int i = 0; i < k; i++) if (!used[i]) {
        if (o && b[o - 1] != '\n') { memcpy(b + o, "\r\n", 2); o += 2; }
        memcpy(b + o, l[i].s, l[i].n); o += l[i].n;
        memcpy(b + o, "\r\n", 2); o += 2;
        changed++;
    }
    free(l); free(used);
    if (!changed) { free(b); return PACK_SAME; }
    b[o] = 0;
    *out = b; *out_n = o;
    return PACK_TAKEN;
}

/* What the game has at the address: the ending that a file of a pack for it has. */
static const char *kind_of(const char *s, size_t n)
{
    size_t i = 0, end;
    while (i < n && (s[i] == ' ' || s[i] == '\t' || s[i] == '\r' || s[i] == '\n')) i++;
    if (i < n && (s[i] == '{' || s[i] == '[')) return "json";
    if (n > 3 && !memcmp(s, "id,", 3)) return "csv";
    for (i = 0; i < n; i = end + 1) {
        const char *e = memchr(s + i, '\n', n - i); end = e ? (size_t)(e - s) : n;
        if (memchr(s + i, '\t', end - i)) return "txt";
    }
    return "";
}
static int ends(const char *s, const char *end) { size_t a = strlen(s), b = strlen(end); return a >= b && !strcmp(s + a - b, end); }

/* address: without the ending, in small letters. PACK_TAKEN: *out has the bytes, to be freed. PACK_REFUSED: *why says it in one word. */
int w64_packs_judge(const char *address, const char *ext, const char *game, size_t n, const char *pack, size_t m, char **out, size_t *out_n, const char **why)
{
    int r = PACK_REFUSED;
    *out = NULL; *out_n = 0; *why = "kind";
    game = skip_mark(game, &n); pack = skip_mark(pack, &m);
    if (n == m && !memcmp(game, pack, n)) return PACK_SAME;
    if (!letters(pack, m)) { *why = "broken"; return PACK_REFUSED; }
    if (strcmp(kind_of(game, n), ext)) { if (!strcmp(ext, "csv")) *why = "table"; return PACK_REFUSED; }
    if (!strcmp(ext, "txt")) return merge(game, n, pack, m, 0, out, out_n, why);
    if (!strcmp(ext, "csv")) {
        size_t a = first_line(game, n), b = first_line(pack, m);
        *why = "table";
        if (!ends(address, "_asset") || a != b || memcmp(game, pack, a)) return PACK_REFUSED;
        return merge(game, n, pack, m, 1, out, out_n, why);
    }
    if (!strcmp(ext, "json")) r = json(game, n, pack, m, why);
    if (r == PACK_TAKEN) {
        if (!(*out = malloc(m + 1))) return PACK_REFUSED;
        memcpy(*out, pack, m); (*out)[m] = 0; *out_n = m;
    }
    return r;
}
/* The size of a picture, 0 = it is not a png. */
int w64_packs_png(const unsigned char *b, size_t n, int *w, int *h)
{
    if (n < 33 || memcmp(b, "\x89PNG\r\n\x1a\n", 8) || memcmp(b + 12, "IHDR", 4)) return 0;
    *w = b[16] << 24 | b[17] << 16 | b[18] << 8 | b[19]; *h = b[20] << 24 | b[21] << 16 | b[22] << 8 | b[23];
    return *w > 0 && *h > 0 && *w <= 8192 && *h <= 8192;
}
