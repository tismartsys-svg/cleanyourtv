package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.TextView;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Remote-friendly settings owned by the launcher; system settings stay one row away. */
public final class LauncherSettingsActivity extends Activity {
    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));   // locale
    }

    static final String EXTRA_REORDER = "com.gathin.tvhome.extra.REORDER_FROM_SETTINGS";
    private SharedPreferences choices;
    private final TextView[] columnChoices = new TextView[4];
    private final TextView[] rowChoices = new TextView[4];
    private static final int[] DOCK_OPACITIES = {100, 70, 50, 30};
    private final TextView[] dockChoices = new TextView[DOCK_OPACITIES.length];
    private static final String[] CLOCK_FORMATS = {"system", "12", "24"};
    private final TextView[] clockChoices = new TextView[CLOCK_FORMATS.length];
    private TextView themeChoice;
    private TextView screensaverChoice;
    private TextView fontChoice;
    private TextView screensaverDelayChoice;
    private static final String EXTRA_FOCUS_FONT = "com.gathin.tvhome.extra.FOCUS_FONT";
    private TextView wallpaperChoice;
    private TextView animationsChoice;
    private TextView advancedChoice;
    private TextView followThemeChoice;
    private TextView openOnStartChoice;
    private int columns;
    private int rowsBelowDock;
    private int dockOpacity;
    private String clockFormat;
    private boolean animations;
    private boolean advancedEffects;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        FontChoice.install(this);
        setContentView(R.layout.activity_launcher_settings);
        choices = getSharedPreferences(Config.SETTINGS_NAME, MODE_PRIVATE);
        Config config = Config.load(this);
        View reorderChoice = findViewById(R.id.reorderChoice);
        reorderChoice.setVisibility(config.launcherSettingsButton ? View.VISIBLE : View.GONE);
        reorderChoice.setOnClickListener(v -> {
            setResult(RESULT_OK, new Intent().putExtra(EXTRA_REORDER, true));
            finish();
        });
        columns = config.columns;
        rowsBelowDock = config.rowsBelowDock;
        dockOpacity = config.dockOpacity;
        clockFormat = config.clockFormat;
        animations = config.animations;
        advancedEffects = config.animations && config.advancedEffects;

        int[] ids = {R.id.columns4, R.id.columns5, R.id.columns6, R.id.columns7};
        for (int i = 0; i < ids.length; i++) {
            final int value = i + 4;
            columnChoices[i] = findViewById(ids[i]);
            columnChoices[i].setOnClickListener(v -> {
                if (columns == value) return;
                columns = value;
                choices.edit().putInt("columns", value).apply();
                changed();
                refresh();
            });
        }
        int[] rowIds = {R.id.rows0, R.id.rows1, R.id.rows2, R.id.rows3};
        for (int i = 0; i < rowIds.length; i++) {
            final int value = i;
            rowChoices[i] = findViewById(rowIds[i]);
            rowChoices[i].setOnClickListener(v -> {
                if (rowsBelowDock == value) return;
                rowsBelowDock = value;
                choices.edit().putInt(Config.ROWS_BELOW_DOCK_KEY, value).apply();
                changed();
                refresh();
            });
        }
        int[] dockIds = {R.id.dock100, R.id.dock70, R.id.dock50, R.id.dock30};
        for (int i = 0; i < dockIds.length; i++) {
            final int value = DOCK_OPACITIES[i];
            dockChoices[i] = findViewById(dockIds[i]);
            dockChoices[i].setOnClickListener(v -> {
                if (dockOpacity == value) return;
                dockOpacity = value;
                choices.edit().putInt(Config.DOCK_OPACITY_KEY, value).apply();
                changed();
                refresh();
            });
        }
        int[] clockIds = {R.id.clockSystem, R.id.clock12, R.id.clock24};
        for (int i = 0; i < clockIds.length; i++) {
            final String value = CLOCK_FORMATS[i];
            clockChoices[i] = findViewById(clockIds[i]);
            clockChoices[i].setOnClickListener(v -> {
                if (value.equals(clockFormat)) return;
                clockFormat = value;
                choices.edit().putString(Config.CLOCK_FORMAT_KEY, value).apply();
                changed();
                refresh();
            });
        }
        // Mirror text alignment without globally opting the launcher into RTL. Numeric rows
        // still need explicit ordering in Android's no-supportsRtl compatibility mode.
        if (getResources().getBoolean(R.bool.rtl_menu_bar))
            findViewById(android.R.id.content).setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        if (getResources().getBoolean(R.bool.rtl_app_grid)) {
            reverseRow(columnChoices);
            reverseRow(rowChoices);
            reverseRow(dockChoices);
            reverseRow(clockChoices);
        }
        wallpaperChoice = findViewById(R.id.wallpaperChoice);
        wallpaperChoice.setOnClickListener(v -> showWallpaperPicker());
        animationsChoice = findViewById(R.id.animationsChoice);
        animationsChoice.setOnClickListener(v -> {
            animations = !animations;
            if (!animations) advancedEffects = false;
            choices.edit().putBoolean("animations", animations)
                    .putBoolean("advanced_effects", advancedEffects).apply();
            changed();
            refresh();
        });
        advancedChoice = findViewById(R.id.advancedChoice);
        advancedChoice.setOnClickListener(v -> {
            if (advancedEffects) {
                setAdvanced(false);
            } else {
                new AlertDialog.Builder(this)
                        .setTitle(R.string.advanced_effects)
                        .setMessage(R.string.advanced_effects_warning)
                        .setPositiveButton(R.string.enable, (dialog, which) -> setAdvanced(true))
                        .setNegativeButton(android.R.string.cancel, null)
                        .show();
            }
        });
        openOnStartChoice = findViewById(R.id.openOnStartChoice);
        if (config.openOnStartChoice) {
            openOnStartChoice.setVisibility(View.VISIBLE);
            openOnStartChoice.setOnClickListener(v -> showOpenOnStartPicker());
        }
        themeChoice = findViewById(R.id.themeChoice);
        themeChoice.setOnClickListener(v -> showThemePicker());
        screensaverChoice = findViewById(R.id.screensaverChoice);
        screensaverChoice.setOnClickListener(v -> showScreensaverPicker());
        screensaverDelayChoice = findViewById(R.id.screensaverDelayChoice);
        screensaverDelayChoice.setOnClickListener(v -> showScreensaverDelayPicker());
        fontChoice = findViewById(R.id.fontChoice);
        fontChoice.setOnClickListener(v -> showFontPicker());
        followThemeChoice = findViewById(R.id.followThemeChoice);
        followThemeChoice.setOnClickListener(v -> {
            if (!hasOnTvChoices()) return;
            choices.edit().remove("columns").remove(Config.ROWS_BELOW_DOCK_KEY).remove("animations")
                    .remove("advanced_effects").remove(Config.WALLPAPER_CHOICE_KEY)
                    .remove(Config.DOCK_OPACITY_KEY).remove(Config.CLOCK_FORMAT_KEY).remove(OpenOnStart.KEY).commit();
            Config current = Config.load(this);
            columns = current.columns;
            rowsBelowDock = current.rowsBelowDock;
            dockOpacity = current.dockOpacity;
            clockFormat = current.clockFormat;
            animations = current.animations;
            advancedEffects = current.animations && current.advancedEffects;
            changed();
            refresh();
        });
        findViewById(R.id.defaultHomeChoice).setOnClickListener(v ->
                open(new Intent(this, HomeSettingsActivity.class)));
        findViewById(R.id.tvSettingsChoice).setOnClickListener(v ->
                open(SystemSettings.intent(this, Settings.ACTION_SETTINGS)));
        refresh();
        if (getIntent().getBooleanExtra(EXTRA_FOCUS_FONT, false)) {
            getIntent().removeExtra(EXTRA_FOCUS_FONT);
            fontChoice.requestFocus();   // back where the font was picked, after recreate()
        } else if (config.launcherSettingsButton) reorderChoice.requestFocus();
        else columnChoices[Math.max(0, Math.min(columns - 4, 3))].requestFocus();
    }

    private void reverseRow(TextView[] views) {
        LinearLayout row = (LinearLayout) views[0].getParent();
        row.removeAllViews();
        for (int i = views.length - 1; i >= 0; i--) row.addView(views[i]);
    }

    private void showWallpaperPicker() {
        File dir = Config.dir(this);
        List<File> images = new java.util.ArrayList<>(WallpaperRotation.images(
                dir == null ? null : new File(dir, "wallpapers")));
        // A theme with a single wallpaper.jpg offers that picture too (Config maps the choice back to it).
        File single = dir == null ? null : new File(dir, Config.WALLPAPER_NAME);
        if (single != null && single.isFile()) images.add(0, single);
        String[] labels = new String[images.size() + 1];
        for (int i = 0; i < images.size(); i++) labels[i] = images.get(i).getName();
        labels[images.size()] = getString(R.string.wallpaper_none);
        String current = choices.getString(Config.WALLPAPER_CHOICE_KEY, null);
        int checked = "none".equals(current) ? images.size()
                : indexOf(images, current);
        new AlertDialog.Builder(this)
                .setTitle(R.string.wallpaper_label)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    if (which == images.size()) {
                        choices.edit().putString(Config.WALLPAPER_CHOICE_KEY, "none").apply();
                    } else {
                        choices.edit().putString(Config.WALLPAPER_CHOICE_KEY,
                                images.get(which).getName()).apply();
                    }
                    changed();
                    Toast.makeText(this, R.string.wallpaper_applied, Toast.LENGTH_SHORT).show();
                    refresh();
                })
                .setNeutralButton(R.string.wallpaper_theme_default, (dialog, which) -> {
                    choices.edit().remove(Config.WALLPAPER_CHOICE_KEY).apply();
                    changed();
                    refresh();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** The themes bundled in the APK (ThemeLibrary); picking one applies it and restarts Home. */
    private void showThemePicker() {
        List<String> names = ThemeLibrary.names(this);
        if (names.isEmpty()) {
            Toast.makeText(this, R.string.not_available, Toast.LENGTH_LONG).show();
            return;
        }
        String[] labels = new String[names.size()];
        String[] previews = new String[names.size()];
        for (int i = 0; i < names.size(); i++) {
            labels[i] = ThemeLibrary.label(names.get(i));
            previews[i] = ThemeLibrary.ASSET_ROOT + "/" + names.get(i) + "/preview.jpg";
        }
        int checked = names.indexOf(choices.getString(ThemeLibrary.CURRENT_KEY, ""));
        pickWithPreview(R.string.theme_label, labels, previews, 2, checked, i -> applyTheme(names.get(i)));
    }

    /** The screensaver styles ClockDream can show, each with a captured preview in assets/screensavers. */
    private static final String[] SCREENSAVER_STYLES = {"clock", ClockDream.STYLE_MYSTIFY, ClockDream.STYLE_LIGHTS,
            ClockDream.STYLE_LIGHTS3D};
    private static final int[] SCREENSAVER_LABELS = {R.string.screensaver_clock, R.string.screensaver_mystify,
            R.string.screensaver_lights, R.string.screensaver_lights3d};

    /**
     * Minutes without a key press before Android starts the screensaver. It is the system's own setting
     * (screen_off_timeout), not a launcher one, so the TV's settings and this row always agree.
     */
    private static final int[] SCREENSAVER_MINUTES = {1, 2, 5, 10, 15, 30};

    private int screensaverDelay() {
        return Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, 300000);
    }

    private String delayLabel(int millis) {
        int minutes = Math.max(1, Math.round(millis / 60000f));
        return getResources().getQuantityString(R.plurals.minutes, minutes, minutes);
    }

    private void showScreensaverDelayPicker() {
        if (!Settings.System.canWrite(this)) {
            // Granted once over adb (appops WRITE_SETTINGS) or on the system screen, where the TV has one.
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                        android.net.Uri.parse("package:" + getPackageName())));
            } catch (ActivityNotFoundException | SecurityException e) {
                Toast.makeText(this, R.string.screensaver_delay_denied, Toast.LENGTH_LONG).show();
            }
            return;
        }
        String[] labels = new String[SCREENSAVER_MINUTES.length];
        int checked = -1;
        for (int i = 0; i < labels.length; i++) {
            labels[i] = delayLabel(SCREENSAVER_MINUTES[i] * 60000);
            if (SCREENSAVER_MINUTES[i] * 60000 == screensaverDelay()) checked = i;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.screensaver_delay_label)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT,
                            SCREENSAVER_MINUTES[which] * 60000);
                    refresh();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showScreensaverPicker() {
        String[] labels = new String[SCREENSAVER_STYLES.length];
        String[] previews = new String[SCREENSAVER_STYLES.length];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = getString(SCREENSAVER_LABELS[i]);
            previews[i] = "screensavers/" + SCREENSAVER_STYLES[i] + ".jpg";
        }
        int checked = java.util.Arrays.asList(SCREENSAVER_STYLES)
                .indexOf(choices.getString(ClockDream.STYLE_KEY, "clock"));
        pickWithPreview(R.string.screensaver_label, labels, previews, 1, Math.max(0, checked), i -> {
            choices.edit().putString(ClockDream.STYLE_KEY, SCREENSAVER_STYLES[i]).apply();
            refresh();
        });
    }

    /**
     * A list of names on the left and a large preview of the focused entry on the right: the preview
     * follows the remote's focus (onItemSelected), OK picks the entry.
     */
    private void pickWithPreview(int title, String[] labels, String[] previews, int sample, int checked,
                                 java.util.function.IntConsumer onPick) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this).setTitle(title)
                .setNegativeButton(android.R.string.cancel, null);
        android.content.Context dc = builder.getContext();
        float dp = getResources().getDisplayMetrics().density;
        LinearLayout root = new LinearLayout(dc);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setPadding((int) (16 * dp), (int) (8 * dp), (int) (24 * dp), 0);
        android.widget.ListView list = new android.widget.ListView(dc);
        list.setChoiceMode(android.widget.AbsListView.CHOICE_MODE_SINGLE);
        list.setAdapter(new android.widget.ArrayAdapter<>(dc,
                android.R.layout.simple_list_item_single_choice, labels));
        root.addView(list, new LinearLayout.LayoutParams((int) (260 * dp), (int) (300 * dp)));
        android.widget.ImageView preview = new android.widget.ImageView(dc);
        preview.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        preview.setAdjustViewBounds(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) (480 * dp), (int) (270 * dp));
        lp.leftMargin = (int) (16 * dp);
        lp.gravity = android.view.Gravity.CENTER_VERTICAL;
        root.addView(preview, lp);
        builder.setView(root);
        AlertDialog dialog = builder.create();

        list.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                showPreview(preview, previews[position], sample);
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
        list.setOnItemClickListener((parent, view, position, id) -> {
            dialog.dismiss();
            onPick.accept(position);
        });
        int start = Math.max(0, checked);
        if (checked >= 0) list.setItemChecked(checked, true);
        list.setSelection(start);
        showPreview(preview, previews[start], sample);
        dialog.setOnShowListener(d -> list.requestFocus());
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout((int) (820 * dp), android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    /** Each font named in its own letters, and a sample of the focused one drawn like the launcher uses it. */
    private void showFontPicker() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this).setTitle(R.string.font_label)
                .setNegativeButton(android.R.string.cancel, null);
        android.content.Context dc = builder.getContext();
        float dp = getResources().getDisplayMetrics().density;
        LinearLayout root = new LinearLayout(dc);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setPadding((int) (16 * dp), (int) (8 * dp), (int) (24 * dp), 0);

        android.widget.ListView list = new android.widget.ListView(dc);
        list.setChoiceMode(android.widget.AbsListView.CHOICE_MODE_SINGLE);
        list.setAdapter(new android.widget.ArrayAdapter<String>(dc,
                android.R.layout.simple_list_item_single_choice, FontChoice.NAMES) {
            @Override
            public View getView(int position, View reuse, android.view.ViewGroup parent) {
                TextView row = (TextView) super.getView(position, reuse, parent);
                row.setTypeface(FontChoice.face(dc, FontChoice.KEYS[position], 400));
                return row;
            }
        });
        root.addView(list, new LinearLayout.LayoutParams((int) (260 * dp), (int) (300 * dp)));

        LinearLayout sample = new LinearLayout(dc);
        sample.setOrientation(LinearLayout.VERTICAL);
        sample.setGravity(android.view.Gravity.CENTER);
        sample.setBackgroundColor(0xFF101419);
        int[] sizes = {72, 18, 22, 17};
        int[] weights = {200, 300, 500, 400};
        String[] texts = {"21:47", sampleDate(),
                getString(R.string.font_sample_menu), getString(R.string.font_sample_text)};
        TextView[] lines = new TextView[sizes.length];
        for (int i = 0; i < lines.length; i++) {
            lines[i] = new TextView(dc);
            lines[i].setText(texts[i]);
            lines[i].setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sizes[i]);
            lines[i].setTextColor(0xFFFFFFFF);
            lines[i].setGravity(android.view.Gravity.CENTER);
            lines[i].setPadding((int) (12 * dp), (int) (4 * dp), (int) (12 * dp), (int) (4 * dp));
            sample.addView(lines[i]);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) (480 * dp), (int) (270 * dp));
        lp.leftMargin = (int) (16 * dp);
        lp.gravity = android.view.Gravity.CENTER_VERTICAL;
        root.addView(sample, lp);
        builder.setView(root);
        AlertDialog dialog = builder.create();

        java.util.function.IntConsumer show = position -> {
            for (int i = 0; i < lines.length; i++) {
                lines[i].setTypeface(FontChoice.face(dc, FontChoice.KEYS[position], weights[i]));
            }
        };
        list.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                show.accept(position);
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
        list.setOnItemClickListener((parent, view, position, id) -> {
            dialog.dismiss();
            if (FontChoice.KEYS[position].equals(FontChoice.current(this))) return;
            choices.edit().putString(FontChoice.KEY, FontChoice.KEYS[position]).apply();
            changed();                                   // Home rebuilds with it when it resumes
            getIntent().putExtra(EXTRA_FOCUS_FONT, true);
            recreate();                                  // and so does this screen, now
        });
        int checked = Math.max(0, java.util.Arrays.asList(FontChoice.KEYS).indexOf(FontChoice.current(this)));
        list.setItemChecked(checked, true);
        list.setSelection(checked);
        show.accept(checked);
        dialog.setOnShowListener(d -> list.requestFocus());
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout((int) (820 * dp), android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    /** Today, for the font sample; in Portuguese the month keeps its capital (pre-1990 spelling). */
    private String sampleDate() {
        java.util.Locale locale = getResources().getConfiguration().getLocales().get(0);
        java.util.Date today = new java.util.Date();
        if (!"pt".equals(locale.getLanguage())) {
            return java.text.DateFormat.getDateInstance(java.text.DateFormat.FULL, locale).format(today);
        }
        String month = new java.text.SimpleDateFormat("MMMM", locale).format(today);
        return new java.text.SimpleDateFormat("EEEE, d 'de' ", locale).format(today)
                + month.substring(0, 1).toUpperCase(locale) + month.substring(1);
    }

    /** A bundled preview image, decoded at 1/sample size into RGB_565 (plenty for a 480dp box). */
    private void showPreview(android.widget.ImageView view, String asset, int sample) {
        android.graphics.Bitmap bmp = null;
        try (java.io.InputStream in = getAssets().open(asset)) {
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inSampleSize = sample;
            o.inPreferredConfig = android.graphics.Bitmap.Config.RGB_565;
            bmp = android.graphics.BitmapFactory.decodeStream(in, null, o);
        } catch (java.io.IOException ignored) {
            // No preview bundled: the box stays empty.
        }
        view.setImageBitmap(bmp);
    }

    private void applyTheme(String name) {
        themeChoice.setEnabled(false);
        Toast.makeText(this, getString(R.string.theme_applying, ThemeLibrary.label(name)), Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            boolean ok;
            try {
                ThemeLibrary.apply(getApplicationContext(), name);
                ok = true;
            } catch (java.io.IOException e) {
                ok = false;
            }
            final boolean applied = ok;
            runOnUiThread(() -> {
                if (!applied) {
                    themeChoice.setEnabled(true);
                    Toast.makeText(this, R.string.theme_failed, Toast.LENGTH_LONG).show();
                    return;
                }
                changed();
                // Restart Home in a fresh process so wallpapers and layout are rebuilt from the new theme,
                // as tools/theme_restart.py does with a force-stop.
                Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                        .setPackage(getPackageName())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                android.app.AlarmManager am = (android.app.AlarmManager) getSystemService(ALARM_SERVICE);
                android.app.PendingIntent pi = android.app.PendingIntent.getActivity(this, 0, home,
                        android.app.PendingIntent.FLAG_CANCEL_CURRENT | android.app.PendingIntent.FLAG_IMMUTABLE);
                if (am != null) am.set(android.app.AlarmManager.RTC, System.currentTimeMillis() + 500, pi);
                finish();   // not finishAffinity(): this activity is started for a result, which forbids it
                android.os.Process.killProcess(android.os.Process.myPid());
            });
        }, "theme-apply").start();
    }

    /** Off, then every app with a TV entry point by name. Saved at once; it is read on the next boot. */
    private void showOpenOnStartPicker() {
        PackageManager pm = getPackageManager();
        List<String[]> apps = new ArrayList<>();
        Intent tv = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        for (ResolveInfo r : pm.queryIntentActivities(tv, 0)) {
            String pkg = r.activityInfo.packageName;
            if (pkg.equals(getPackageName())) continue;
            boolean seen = false;
            for (String[] a : apps) seen |= a[1].equals(pkg);
            if (!seen) apps.add(new String[]{r.loadLabel(pm).toString(), pkg});
        }
        Collections.sort(apps, (a, b) -> a[0].compareToIgnoreCase(b[0]));
        String[] labels = new String[apps.size() + 1];
        labels[0] = getString(R.string.off);
        String current = choices.getString(OpenOnStart.KEY, "");
        int checked = 0;
        for (int i = 0; i < apps.size(); i++) {
            labels[i + 1] = apps.get(i)[0];
            if (apps.get(i)[1].equals(current)) checked = i + 1;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.open_on_start_label)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    if (which == 0) choices.edit().remove(OpenOnStart.KEY).apply();
                    else {
                        OpenOnStart.skipThisBoot(this);
                        choices.edit().putString(OpenOnStart.KEY, apps.get(which - 1)[1]).apply();
                    }
                    refresh();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** The picked app's name, its package when it is gone, or Off. */
    private String openOnStartLabel() {
        String pkg = choices.getString(OpenOnStart.KEY, "");
        if (pkg.isEmpty()) return getString(R.string.off);
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    private static int indexOf(List<File> images, String name) {
        if (name == null) return -1;
        for (int i = 0; i < images.size(); i++) {
            if (images.get(i).getName().equals(name)) return i;
        }
        return -1;
    }

    /**
     * A choice was saved. Home rebuilds when it next resumes because the change count moved, whether these
     * settings are left with Back or with the remote's Home button (which cancels the activity result).
     */
    private void changed() {
        setResult(RESULT_OK);
        choices.edit().putLong(Config.SETTINGS_REVISION_KEY,
                choices.getLong(Config.SETTINGS_REVISION_KEY, 0) + 1).apply();
    }

    private void setAdvanced(boolean enabled) {
        advancedEffects = enabled;
        choices.edit().putBoolean("advanced_effects", enabled).apply();
        changed();
        refresh();
    }

    private void refresh() {
        for (int i = 0; i < columnChoices.length; i++) {
            columnChoices[i].setSelected(columns == i + 4);
        }
        for (int i = 0; i < rowChoices.length; i++) {
            rowChoices[i].setSelected(rowsBelowDock == i);
        }
        for (int i = 0; i < dockChoices.length; i++) {
            dockChoices[i].setSelected(dockOpacity == DOCK_OPACITIES[i]);
        }
        for (int i = 0; i < clockChoices.length; i++) {
            clockChoices[i].setSelected(CLOCK_FORMATS[i].equals(clockFormat));
        }
        animationsChoice.setText(getString(R.string.animations_state,
                getString(animations ? R.string.on : R.string.off)));
        advancedChoice.setText(getString(R.string.advanced_effects_state,
                getString(advancedEffects ? R.string.on : R.string.off)));
        advancedChoice.setEnabled(animations);
        advancedChoice.setAlpha(animations ? 1f : 0.5f);
        String ss = choices.getString(ClockDream.STYLE_KEY, "clock");
        screensaverChoice.setText(getString(R.string.screensaver_state, getString(
                ClockDream.STYLE_MYSTIFY.equals(ss) ? R.string.screensaver_mystify
                        : ClockDream.STYLE_LIGHTS.equals(ss) ? R.string.screensaver_lights
                        : ClockDream.STYLE_LIGHTS3D.equals(ss) ? R.string.screensaver_lights3d : R.string.screensaver_clock)));
        screensaverDelayChoice.setText(getString(R.string.screensaver_delay_state, delayLabel(screensaverDelay())));
        fontChoice.setText(getString(R.string.font_state, FontChoice.name(FontChoice.current(this))));
        String themeCurrent = choices.getString(ThemeLibrary.CURRENT_KEY, null);
        themeChoice.setText(getString(R.string.theme_state,
                themeCurrent == null ? getString(R.string.theme_custom) : ThemeLibrary.label(themeCurrent)));
        String wallpaperCurrent = choices.getString(Config.WALLPAPER_CHOICE_KEY, null);
        wallpaperChoice.setText(getString(R.string.wallpaper_state,
                "none".equals(wallpaperCurrent) ? getString(R.string.wallpaper_none)
                        : wallpaperCurrent != null ? wallpaperCurrent
                        : getString(R.string.wallpaper_theme_default)));
        openOnStartChoice.setText(getString(R.string.open_on_start_state, openOnStartLabel()));
        followThemeChoice.setSelected(!hasOnTvChoices());
    }

    private boolean hasOnTvChoices() {
        return choices.contains("columns") || choices.contains(Config.ROWS_BELOW_DOCK_KEY)
                || choices.contains("animations") || choices.contains("advanced_effects")
                || choices.contains(Config.WALLPAPER_CHOICE_KEY) || choices.contains(Config.DOCK_OPACITY_KEY)
                || choices.contains(Config.CLOCK_FORMAT_KEY) || choices.contains(OpenOnStart.KEY);
    }

    private void open(Intent intent) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, R.string.not_available, Toast.LENGTH_LONG).show();
        }
    }
}
