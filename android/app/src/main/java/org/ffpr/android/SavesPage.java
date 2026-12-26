package org.ffpr.android;

import android.graphics.Color;

/** The saves: bringing them from the PC and taking them there. What came of it is said in the half that did it. */
final class SavesPage extends Page {
    private final Launcher app;
    /** What was done last, and what came of it. */
    private int done;
    private String result;
    private boolean ok;

    SavesPage(Launcher app) { super(app); this.app = app; first = "in"; }

    @Override boolean told(int what, String result, boolean ok) {
        if (what != Launcher.IN && what != Launcher.OUT) return false;
        done = what;
        this.result = result;
        this.ok = ok;
        redo();
        return true;
    }

    private String say(int id) { return getContext().getString(id); }

    @Override void build() {
        draw(c -> c.drawColor(Color.BLACK));
        header(say(R.string.page_saves), Launcher.busy != 0 ? GuideArt.GLASS : null, 3, Launcher.busy != 0 ? say(R.string.page_saves_busy) : null, false);
        float wide = (w - 64) / 2;
        half("in", 24, wide, PageArt.PC, GuideArt.CHEST, R.string.page_saves_in, R.string.page_saves_in_help, R.string.page_saves_in_go, true, Launcher.IN);
        half("out", 40 + wide, wide, GuideArt.CHEST, PageArt.FOLDER, R.string.page_saves_out, R.string.page_saves_out_help, R.string.page_saves_out_go, false, Launcher.OUT);
        way("in", FOCUS_RIGHT, "out");
        way("out", FOCUS_LEFT, "in");
        way("in", FOCUS_UP, "back");
        way("out", FOCUS_UP, "back");
    }
    private void half(String key, float x, float wide, String a, String b, int title, int help, int go, boolean gold, int what) {
        boolean said = done == what && Launcher.busy != what, busy = Launcher.busy == what;
        float high = h - 164, foot = 140 + high - 168;
        Words t = word(say(!said ? title : ok ? R.string.page_saves_done : R.string.page_saves_failed), XL, true, wide - 152);
        String text = said ? result : say(busy ? R.string.page_saves_wait : help);
        float room = foot - 40 - t.high() - 20;
        Words beside = words(text, M, false, wide - 148, room - 430);
        boolean art = !beside.cut;
        Words more = art ? beside : words(text, M, false, wide - 148, room - 188);
        float y = Math.min(508, foot - 40 - more.high() - 20 - t.high());
        draw(c -> {
            window(c, x, 140, wide, high, PLAIN);
            float all = 11 * PageArt.width(a) + 44 + 7 * PageArt.width(PageArt.GO) + 44 + 11 * PageArt.width(b), at = x + (wide - all) / 2, mid = 309;
            if (art) PageArt.draw(c, a, 11, at, mid - 5.5f * PageArt.height(a));
            at += 11 * PageArt.width(a) + 44;
            if (art) PageArt.draw(c, PageArt.GO, 7, at, mid - 3.5f * PageArt.height(PageArt.GO));
            at += 7 * PageArt.width(PageArt.GO) + 44;
            if (art) PageArt.draw(c, b, 11, at, mid - 5.5f * PageArt.height(b));
            t.draw(c, x + 76, y, said ? GOLD : INK);
            more.draw(c, x + 76, y + t.high() + 20, INK);
        });
        button(key, say(go), gold, x + 76, foot, wide - 152, 104, () -> app.folder(what)).setEnabled(Launcher.busy == 0);
    }
}
