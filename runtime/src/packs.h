/* What packs.c asks of packs_rule.c. */
#ifndef W64_PACKS_H
#define W64_PACKS_H
#include <stddef.h>
enum { PACK_NEW, PACK_SAME, PACK_TAKEN, PACK_REFUSED };        /* PACK_NEW: not seen yet */
int w64_packs_judge(const char *address, const char *ext, const char *game, size_t n, const char *pack, size_t m, char **out, size_t *out_n, const char **why);
int w64_packs_png(const unsigned char *b, size_t n, int *w, int *h);
#endif
