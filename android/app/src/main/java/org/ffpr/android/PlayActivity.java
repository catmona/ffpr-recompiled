package org.ffpr.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.os.Process;
import android.widget.Toast;

/**
 * Opens one game without showing the list: this is what a shortcut starts, or a frontend with the name of the game or of a file
 * that is called like it ("…/FINAL FANTASY IV.ffpr"). Leaving the game goes back to where it was opened.
 * A process runs only one game, so when another one is open the player decides.
 */
public class PlayActivity extends Activity {
    private static final int NEW_TASK = Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK;

    static Intent intent(android.content.Context c, String game) {
        return new Intent(Intent.ACTION_VIEW, null, c, PlayActivity.class).putExtra(Launcher.EXTRA_PLAY, game).addFlags(NEW_TASK);
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        String said = String.valueOf(getIntent().getStringExtra(Launcher.EXTRA_PLAY)), key = said.substring(said.lastIndexOf('/') + 1), open = GameActivity.running;
        if (key.endsWith(".ffpr")) key = key.substring(0, key.length() - 5);
        Games.Game g = Games.find(this, key);
        if (g == null) {
            Toast.makeText(getApplicationContext(), getString(R.string.err_not_installed, key), Toast.LENGTH_LONG).show();
            startActivity(new Intent(this, Launcher.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            finish();
        } else if (!g.complete) {
            // An unfinished copy cannot be opened: the list says so and offers to continue it.
            startActivity(new Intent(this, Launcher.class).addFlags(NEW_TASK).putExtra(Launcher.EXTRA_UNFINISHED, g.name));
            finish();
        } else if (open == null && Failure.waiting(this, g.name)) {
            // It failed the last time and the player has not been told (the process died with no list to go back to): first that.
            getSharedPreferences(Launcher.PREFS, MODE_PRIVATE).edit().putString(Launcher.PREF_LAST, g.name).apply();
            startActivity(new Intent(this, Launcher.class).addFlags(NEW_TASK));
            finish();
        } else if (open == null || open.equals(g.name)) {
            // (a game that is open comes back as it was; without one, whatever was left of an old task goes away)
            startActivity(GameActivity.intent(this, g).addFlags(open == null ? NEW_TASK : Intent.FLAG_ACTIVITY_NEW_TASK));
            finish();
        } else {
            Question.on(this).setTitle(getString(R.string.page_running, open))
                    .setMessage(getString(R.string.page_running_help, g.name))
                    .setPositiveButton(R.string.page_running_switch, (d, w) -> {
                        startActivity(new Intent(this, RestartActivity.class).putExtra(Launcher.EXTRA_PLAY, g.name)
                                .putExtra(RestartActivity.EXTRA_PID, Process.myPid()).addFlags(NEW_TASK));
                        finish();
                    })
                    .setNegativeButton(R.string.page_running_back, (d, w) -> {
                        startActivity(new Intent(this, GameActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                        finish();
                    })
                    .setOnCancelListener(d -> finish())
                    .show().getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
        }
    }
}
