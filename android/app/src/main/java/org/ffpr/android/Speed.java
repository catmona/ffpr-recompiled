package org.ffpr.android;

import android.content.SharedPreferences;

import java.text.NumberFormat;

/** Fast-forward: what the player has chosen, as runtime/src/speed.c takes it. The page is SpeedOptions. */
final class Speed {
    static final String PREF_ON = "speed";
    /** What can be chosen. In battle 1 is the game's own speed; with auto-battle that is 1.5. */
    static final float[] TIMES = { 1.5f, 2, 3, 5 }, IN_BATTLE = { 1, 1.5f, 2, 3, 5 };
    static final int HELD = 0, TAPPED = 1, BATTLE = 2, AUTO = 3;
    /** Of each: where it is kept, and what it is until the player chooses. */
    private static final String[] KEPT = { "speed_held", "speed_tapped", "speed_battle", "speed_auto" };
    private static final float[] FIRST = { 5, 3, 1.5f, 3 };
    /** The buttons that can be given to HELD and TAPPED, 0 = none. The games have no use for Select. */
    static final int[] BUTTONS = { 0, PadView.RT, PadView.LT, PadView.BACK | PadView.RT, PadView.BACK | PadView.LT, PadView.BACK | PadView.LB, PadView.BACK | PadView.RB,
            PadView.BACK | PadView.X, PadView.BACK | PadView.Y, PadView.BACK | PadView.LS, PadView.BACK | PadView.RS };
    private static final String[] KEPT_BUTTON = { "speed_held_button", "speed_tapped_button" };

    private Speed() { }

    static float[] choices(int which) { return which == BATTLE ? IN_BATTLE : TIMES; }
    static float times(SharedPreferences p, int which) {
        float f = p.getFloat(KEPT[which], FIRST[which]);
        for (float g : choices(which)) if (f == g) return f;
        return FIRST[which];
    }
    static int button(SharedPreferences p, int which) {
        int b = p.getInt(KEPT_BUTTON[which], PadView.RT);
        for (int o : BUTTONS) if (b == o) return b;
        return PadView.RT;
    }
    static void choose(SharedPreferences p, int which, float times) { p.edit().putFloat(KEPT[which], times).apply(); }
    static void give(SharedPreferences p, int which, int button) { p.edit().putInt(KEPT_BUTTON[which], button).apply(); }

    /** W64_SPEED, null while it is off. */
    static String env(SharedPreferences p) {
        if (!p.getBoolean(PREF_ON, false)) return null;
        StringBuilder s = new StringBuilder();
        for (int i = HELD; i <= AUTO; i++) s.append(times(p, i)).append(' ');
        return s.append(Integer.toHexString(button(p, HELD))).append(' ').append(Integer.toHexString(button(p, TAPPED))).toString();
    }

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
