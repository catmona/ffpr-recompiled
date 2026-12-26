package org.ffpr.android;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

/** The page of fast-forward: how many times as fast, and which button does it. Each choice is kept at once. */
final class SpeedOptions {
    private interface Choice { void take(int at); }

    private final Context c;
    private final SharedPreferences prefs;
    private final LinearLayout col;

    private SpeedOptions(Context c, SharedPreferences prefs) {
        this.c = c;
        this.prefs = prefs;
        col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        int side = dp(24);
        col.setPadding(side, dp(8), side, 0);
        text(c.getString(R.string.speed_help));
        row(R.string.speed_held, times(Speed.HELD), buttons(Speed.HELD));
        row(R.string.speed_tapped, times(Speed.TAPPED), buttons(Speed.TAPPED));
        row(R.string.speed_battle, times(Speed.BATTLE));
        row(R.string.speed_auto, times(Speed.AUTO));
        text(c.getString(R.string.speed_help_battle));
    }

    static void show(Context c, SharedPreferences prefs) {
        AlertDialog.Builder b = new AlertDialog.Builder(c, android.R.style.Theme_DeviceDefault_Dialog_Alert);
        ScrollView sv = new ScrollView(b.getContext());
        sv.addView(new SpeedOptions(b.getContext(), prefs).col);
        b.setTitle(R.string.opt_speed).setView(sv).setPositiveButton(R.string.btn_close, null).show();
    }

    private int dp(int v) { return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()); }
    private TextView label(String s) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        return t;
    }
    private void text(String s) {
        TextView t = label(s);
        t.setPadding(0, dp(4), 0, dp(8));
        col.addView(t);
    }
    private void row(int name, View... choices) {
        LinearLayout r = new LinearLayout(c);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(label(c.getString(name)), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.6f));
        for (int i = 0; i < 2; i++)
            r.addView(i < choices.length ? choices[i] : new View(c), new LinearLayout.LayoutParams(0, i < choices.length ? dp(48) : 0, 1f));
        col.addView(r);
    }

    private Spinner times(int which) {
        float[] f = Speed.choices(which);
        String[] s = new String[f.length];
        int at = 0;
        for (int i = 0; i < f.length; i++) {
            s[i] = Speed.say(f[i]);
            if (f[i] == Speed.times(prefs, which)) at = i;
        }
        return list(s, at, i -> Speed.choose(prefs, which, f[i]));
    }
    private Spinner buttons(int which) {
        String[] s = new String[Speed.BUTTONS.length];
        int at = 0;
        for (int i = 0; i < s.length; i++) {
            s[i] = Speed.BUTTONS[i] == 0 ? c.getString(R.string.speed_no_button) : Speed.name(Speed.BUTTONS[i]);
            if (Speed.BUTTONS[i] == Speed.button(prefs, which)) at = i;
        }
        return list(s, at, i -> Speed.give(prefs, which, Speed.BUTTONS[i]));
    }
    private Spinner list(String[] names, int at, Choice choice) {
        Spinner s = new Spinner(c);
        ArrayAdapter<String> a = new ArrayAdapter<>(c, android.R.layout.simple_spinner_item, names);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        s.setAdapter(a);
        s.setSelection(at, false);
        s.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int i, long id) { choice.take(i); }
            @Override public void onNothingSelected(AdapterView<?> p) { }
        });
        return s;
    }
}
