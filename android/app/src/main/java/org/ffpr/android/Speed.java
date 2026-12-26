package org.ffpr.android;

import android.content.SharedPreferences;

import java.text.NumberFormat;

/** Fast-forward and the save of its own: speeds and buttons that the player has chosen, as runtime/src/speed.c and quick.c take them. The page is ExtrasPage. */
final class Speed {
    static final String PREF_ON = "speed", PREF_QUICK = "quick";
    /** What can be chosen. In battle 1 is the game's own speed; with auto-battle that is 1.5. */
    static final float[] TIMES = { 1.5f, 2, 3, 5 }, IN_BATTLE = { 1, 1.5f, 2, 3, 5 };
    static final int HELD = 0, TAPPED = 1, BATTLE = 2, AUTO = 3, SAVE = 2, LOAD = 3;
    /** Of each: where it is kept, and what it is until the player chooses. */
    private static final String[] KEPT = { "speed_held", "speed_tapped", "speed_battle", "speed_auto" };
    private static final float[] FIRST = { 5, 3, 1.5f, 3 };
    /** The buttons that can be given to HELD, TAPPED, SAVE and LOAD, 0 = none; the last two only take one with Select. The games have no use for Select. */
    static final int[] BUTTONS = { 0, PadView.RT, PadView.LT, PadView.BACK | PadView.RT, PadView.BACK | PadView.LT, PadView.BACK | PadView.LB, PadView.BACK | PadView.RB,
            PadView.BACK | PadView.X, PadView.BACK | PadView.Y, PadView.BACK | PadView.LS, PadView.BACK | PadView.RS };
    private static final String[] KEPT_BUTTON = { "speed_held_button", "speed_tapped_button", "quick_save_button", "quick_load_button" };
    private static final int[] FIRST_BUTTON = { PadView.RT, PadView.RT, PadView.BACK | PadView.RS, PadView.BACK | PadView.LS };

    private Speed() { }

    static float[] choices(int which) { return which == BATTLE ? IN_BATTLE : TIMES; }
    static float times(SharedPreferences p, int which) {
        float f = p.getFloat(KEPT[which], FIRST[which]);
        for (float g : choices(which)) if (f == g) return f;
        return FIRST[which];
    }
    static boolean can(int which, int button) { return which < SAVE || (button & PadView.BACK) != 0; }
    static int button(SharedPreferences p, int which) {
        int b = p.getInt(KEPT_BUTTON[which], FIRST_BUTTON[which]);
        for (int o : BUTTONS) if (b == o && can(which, b)) return b;
        return FIRST_BUTTON[which];
    }
    static void choose(SharedPreferences p, int which, float times) { p.edit().putFloat(KEPT[which], times).apply(); }
    /** One button does one thing; only HELD and TAPPED can share one. Another one that had it gets the one that is free now, or the first that is. */
    static void give(SharedPreferences p, int which, int button) {
        int was = button(p, which);
        int[] has = new int[4];
        for (int i = 0; i < 4; i++) has[i] = i == which ? button : button(p, i);
        for (int i = 0; i < 4; i++) {
            if (i == which || has[i] != button || button == 0 || i < SAVE && which < SAVE) continue;
            has[i] = can(i, was) && !taken(has, i, was) ? was : 0;
            for (int k = 0; has[i] == 0 && i >= SAVE; k++) if (can(i, BUTTONS[k]) && !taken(has, i, BUTTONS[k])) has[i] = BUTTONS[k];
        }
        SharedPreferences.Editor e = p.edit();
        for (int i = 0; i < 4; i++) e.putInt(KEPT_BUTTON[i], has[i]);
        e.apply();
    }
    private static boolean taken(int[] has, int but, int button) { for (int i = 0; i < 4; i++) if (i != but && has[i] == button && button != 0) return true; return false; }

    /** W64_SPEED, null while it is off. */
    static String env(SharedPreferences p) {
        if (!p.getBoolean(PREF_ON, false)) return null;
        StringBuilder s = new StringBuilder();
        for (int i = HELD; i <= AUTO; i++) s.append(times(p, i)).append(' ');
        return s.append(Integer.toHexString(button(p, HELD))).append(' ').append(Integer.toHexString(button(p, TAPPED))).toString();
    }

    /** W64_QUICK, null while it is off. */
    static String quick(SharedPreferences p) { return p.getBoolean(PREF_QUICK, false) ? Integer.toHexString(button(p, SAVE)) + " " + Integer.toHexString(button(p, LOAD)) : null; }

    /** "3x", "1.5x" */
    static String say(float times) { return NumberFormat.getInstance().format(times) + "x"; }
    /** "RT", "Select + L3"; null for none */
    static String name(int button) {
        String b;
        switch (button & ~PadView.BACK) {
        case PadView.RT: b = "RT"; break;
        case PadView.LT: b = "LT"; break;
        case PadView.LB: b = "LB"; break;
        case PadView.RB: b = "RB"; break;
        case PadView.X: b = "X"; break;
        case PadView.Y: b = "Y"; break;
        case PadView.LS: b = "L3"; break;
        case PadView.RS: b = "R3"; break;
        default: return null;
        }
        return (button & PadView.BACK) != 0 ? "Select + " + b : b;
    }
}
