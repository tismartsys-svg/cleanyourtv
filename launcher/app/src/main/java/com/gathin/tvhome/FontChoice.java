package com.gathin.tvhome;

import android.app.Activity;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Typeface;
import android.os.Build;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;

import java.util.HashMap;
import java.util.Map;

/**
 * The font picked in Launcher settings, for the launcher's own text only: other apps never see it.
 *
 * <p>"default" leaves every view as the layouts made it (Outfit, with the system sans on the settings screens).
 * Any other choice is applied to each text view as it is inflated, keeping the weight the layout asked for.
 * The fonts are bundled in assets/fonts (SIL Open Font License, from github.com/google/fonts).
 */
final class FontChoice {
    private FontChoice() {}

    static final String KEY = "ui_font";
    static final String DEFAULT = "default";

    /** Keys and names as shown in the picker; the first one is the launcher's original look. */
    static final String[] KEYS = {DEFAULT, "saira", "titillium", "rajdhani", "barlow", "exo2",
            "montserrat", "nunito", "atkinson", "roboto"};
    static final String[] NAMES = {"Outfit", "Saira", "Titillium Web", "Rajdhani", "Barlow Semi Condensed",
            "Exo 2", "Montserrat", "Nunito", "Atkinson Hyperlegible", "Roboto"};

    private static final Map<String, Typeface> CACHE = new HashMap<>();

    static String current(Context context) {
        return context.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE).getString(KEY, DEFAULT);
    }

    static String name(String key) {
        for (int i = 0; i < KEYS.length; i++) {
            if (KEYS[i].equals(key)) return NAMES[i];
        }
        return NAMES[0];
    }

    /** The family {@code key} at {@code weight} (200, 300, 400 or 500). Built once per process. */
    static Typeface face(Context context, String key, int weight) {
        int w = weight <= 250 ? 200 : weight <= 350 ? 300 : weight <= 450 ? 400 : 500;
        String id = key + w;
        Typeface cached = CACHE.get(id);
        if (cached != null) return cached;
        Typeface face;
        try {
            switch (key) {
                case "saira":
                case "exo2":
                case "montserrat":
                case "nunito":
                case "atkinson":   // variable fonts: one file, the weight is an axis
                    face = new Typeface.Builder(context.getAssets(), "fonts/" + key + ".ttf")
                            .setFontVariationSettings("'wght' " + w).setWeight(w).build();
                    break;
                case "titillium":
                case "barlow":
                    face = Typeface.createFromAsset(context.getAssets(), "fonts/" + key + "-" + w + ".ttf");
                    break;
                case "rajdhani":   // its lightest cut is 300
                    face = Typeface.createFromAsset(context.getAssets(), "fonts/rajdhani-" + Math.max(300, w) + ".ttf");
                    break;
                case "roboto":
                    face = Typeface.create(w == 200 ? "sans-serif-thin" : w == 300 ? "sans-serif-light"
                            : w == 500 ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL);
                    break;
                default:   // Outfit, for the picker's own list and preview
                    face = context.getResources().getFont(w == 200 ? R.font.outfit_extralight
                            : w == 300 ? R.font.outfit_light : w == 500 ? R.font.outfit_medium : R.font.outfit_regular);
                    break;
            }
        } catch (RuntimeException e) {
            face = null;
        }
        if (face == null) face = Typeface.DEFAULT;
        CACHE.put(id, face);
        return face;
    }

    /** Call before setContentView: every text view inflated by this activity, its popups and dialogs follows. */
    static void install(Activity activity) {
        install(activity.getLayoutInflater(), current(activity));
    }

    /** For windows that are not activities (the screensaver): an inflater of their own with the choice applied. */
    static LayoutInflater inflater(Context context) {
        LayoutInflater inflater = LayoutInflater.from(context).cloneInContext(context);
        install(inflater, current(context));
        return inflater;
    }

    private static void install(LayoutInflater inflater, String key) {
        // createView(Context, ...) is Android 10; older boxes keep the original font.
        if (DEFAULT.equals(key) || Build.VERSION.SDK_INT < 29 || inflater.getFactory2() != null) return;
        inflater.setFactory2(new LayoutInflater.Factory2() {
            @Override
            public View onCreateView(View parent, String name, Context context, AttributeSet attrs) {
                return onCreateView(name, context, attrs);
            }

            @Override
            public View onCreateView(String name, Context context, AttributeSet attrs) {
                String prefix;
                switch (name) {
                    case "TextView":
                    case "TextClock":
                    case "Button":
                    case "CheckedTextView":
                    case "EditText":
                        prefix = "android.widget.";
                        break;
                    case "com.android.internal.widget.DialogTitle":
                        prefix = null;
                        break;
                    default:
                        return null;   // not a text view: the normal inflater builds it
                }
                try {
                    View view = inflater.createView(context, name, prefix, attrs);
                    if (view instanceof TextView) {
                        TextView text = (TextView) view;
                        text.setTypeface(face(context, key, weightOf(text, context, attrs)));
                    }
                    return view;
                } catch (ClassNotFoundException e) {
                    return null;
                }
            }
        });
    }

    /** The weight the layout or style asked for, so a thin clock stays thin and a button stays medium. */
    private static int weightOf(TextView view, Context context, AttributeSet attrs) {
        TypedArray a = context.obtainStyledAttributes(attrs, new int[]{android.R.attr.fontFamily});
        TypedValue value = a.peekValue(0);
        int font = value == null ? 0 : value.resourceId;
        a.recycle();
        if (font == R.font.outfit_extralight) return 200;
        if (font == R.font.outfit_light) return 300;
        if (font == R.font.outfit_medium) return 500;
        if (font == R.font.outfit_regular) return 400;
        Typeface tf = view.getTypeface();
        return tf == null ? 400 : tf.getWeight();
    }
}
