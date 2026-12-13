package io.github.dennisoleary.digitalrain;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The tile and the card: the rain runs live behind a panel of choices, so each change shows at once. Left and
 * Right (or OK) step through a row's values. "Start after" is the TV's own screensaver delay, which needs
 * WRITE_SETTINGS granted over ADB (appops), since TV settings apps have no screen to grant it.
 */
public class SettingsActivity extends Activity {

    private static final int[] START_AFTER_MIN = {1, 2, 5, 10, 15, 30};

    private RainView rain;
    private float density;

    private interface Choice {
        String value();

        void step(int delta);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        density = getResources().getDisplayMetrics().density;
        rain = new RainView(this);
        FrameLayout root = new FrameLayout(this);
        root.addView(rain);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(28);
        panel.setPadding(pad, pad, pad, pad);
        GradientDrawable panelBg = new GradientDrawable();
        panelBg.setColor(0xD9101014);
        panelBg.setCornerRadius(dp(24));
        panel.setBackground(panelBg);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(dp(460), ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_VERTICAL | Gravity.START);
        plp.leftMargin = dp(64);
        root.addView(panel, plp);

        TextView title = new TextView(this);
        title.setText(R.string.app_name);
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(26);
        title.setPadding(dp(14), 0, 0, dp(16));
        panel.addView(title);

        SharedPreferences prefs = Look.prefs(this);
        panel.addView(row("Theme", prefChoice(prefs, "palette", 0, names())));
        panel.addView(row("Speed", prefChoice(prefs, "speed", 1, Look.SPEEDS)));
        panel.addView(row("Density", prefChoice(prefs, "density", 1, Look.DENSITIES)));
        panel.addView(row("Size", prefChoice(prefs, "size", 1, Look.SIZES)));
        panel.addView(row("Start after", startAfterChoice()));
        TextView preview = button("Preview full screen");
        preview.setOnClickListener(v -> startActivity(new Intent(this, RainActivity.class)));
        panel.addView(preview);

        setContentView(root);
        panel.getChildAt(1).requestFocus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        rain.start();
    }

    @Override
    protected void onPause() {
        rain.stop();
        super.onPause();
    }

    private static String[] names() {
        String[] names = new String[Look.PALETTES.length];
        for (int i = 0; i < names.length; i++) names[i] = Look.PALETTES[i].name;
        return names;
    }

    private Choice prefChoice(SharedPreferences prefs, String key, int fallback, String[] values) {
        return new Choice() {
            int index = Look.clamp(prefs.getInt(key, fallback), values.length);

            @Override
            public String value() {
                return values[index];
            }

            @Override
            public void step(int delta) {
                index = (index + delta + values.length) % values.length;
                prefs.edit().putInt(key, index).apply();
                rain.setLook(Look.read(SettingsActivity.this));
            }
        };
    }

    private Choice startAfterChoice() {
        return new Choice() {
            @Override
            public String value() {
                if (!Settings.System.canWrite(SettingsActivity.this)) return "Locked";
                return current() / 60000 + " min";
            }

            @Override
            public void step(int delta) {
                if (!Settings.System.canWrite(SettingsActivity.this)) return;
                int now = current();
                int i = 0;
                while (i < START_AFTER_MIN.length - 1 && START_AFTER_MIN[i] * 60000 < now) i++;
                i = (i + delta + START_AFTER_MIN.length) % START_AFTER_MIN.length;
                Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT,
                        START_AFTER_MIN[i] * 60000);
            }

            private int current() {
                return Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, 600000);
            }
        };
    }

    private TextView row(String label, Choice choice) {
        TextView view = button("");
        Runnable render = () -> view.setText(label + "      ‹  " + choice.value() + "  ›");
        render.run();
        view.setOnClickListener(v -> {
            choice.step(1);
            render.run();
        });
        view.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (keyCode != KeyEvent.KEYCODE_DPAD_LEFT && keyCode != KeyEvent.KEYCODE_DPAD_RIGHT) return false;
            choice.step(keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1);
            render.run();
            return true;
        });
        return view;
    }

    private TextView button(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(18);
        view.setTextColor(0xFFFFFFFF);
        view.setFocusable(true);
        view.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable focused = new GradientDrawable();
        focused.setColor(0x33FFFFFF);
        focused.setCornerRadius(dp(12));
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_focused}, focused);
        bg.addState(new int[]{}, new ColorDrawable(0));
        view.setBackground(bg);
        return view;
    }

    private int dp(int value) {
        return Math.round(value * density);
    }
}
