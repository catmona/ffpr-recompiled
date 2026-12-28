#!/bin/sh
# Which drawing of a world the second screen gets (world() and map() of runtime/src/deck.c), without a game: tools/test_deck_world.c.
# env: GCC, OUT (build folder), DECK (another deck.c, to see the test fail)
set -eu
HERE=$(cd "$(dirname "$0")" && pwd)
ROOT=$(cd "$HERE/.." && pwd -W 2>/dev/null || pwd)
GCC=${GCC:-C:/msys64/ucrt64/bin/gcc}
OUT=${OUT:-$ROOT/build/test-deck}
PATH="/c/msys64/ucrt64/bin:$PATH"
export PATH
mkdir -p "$OUT"
tr -d '\r' < "${DECK:-$ROOT/runtime/src/deck.c}" | sed -n '/^static uint64_t world(uint64_t ui) {.*}$/p; /^static uint64_t world(uint64_t ui)$/,/^}/p; /^static void map(uint64_t ud, int state)$/,/^}/p' > "$OUT/deck_part.h"
"$GCC" -O1 -g -Wall -Wextra -Wno-unused-function -I"$OUT" -o "$OUT/test_deck_world.exe" "$ROOT/tools/test_deck_world.c" -lm
"$OUT/test_deck_world.exe"
