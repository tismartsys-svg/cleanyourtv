package com.gathin.tvhome;

import android.service.dreams.DreamService;

/**
 * Screensaver: the launcher's thin clock and date on black, over a slow ambient glow (ClockScene).
 * No network, no images: cheap enough for a 1 GB TV.
 */
public class ClockDream extends DreamService {

    private ClockScene scene;
    /** Set when Launcher settings chose the Mystify screensaver instead of the theme clock. */
    private MystifyView mystify;
    private LightsView lights;
    private android.webkit.WebView web;
    /** Launcher settings key: "clock" (default, the theme clock), "mystify" or "lights". */
    static final String STYLE_KEY = "screensaver_style";
    static final String STYLE_MYSTIFY = "mystify";
    static final String STYLE_LIGHTS = "lights";
    /** A local, offline copy of "VoodooLights Revisited" (MIT, assets/lights3d) in a WebView. */
    static final String STYLE_LIGHTS3D = "lights3d";

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));   // the theme's locale, as ClockActivity
    }

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);   // any key wakes the TV back to where it was
        setFullscreen(true);
        setScreenBright(false);
        String style = getSharedPreferences(Config.SETTINGS_NAME, MODE_PRIVATE).getString(STYLE_KEY, "clock");
        if (STYLE_LIGHTS3D.equals(style)) {
            web = new android.webkit.WebView(this);
            web.setBackgroundColor(android.graphics.Color.BLACK);
            web.getSettings().setJavaScriptEnabled(true);
            web.getSettings().setDomStorageEnabled(true);
            web.setFocusable(false);
            web.loadUrl("file:///android_asset/lights3d/index.html");
            setContentView(web);
            return;
        }
        if (STYLE_LIGHTS.equals(style)) {
            lights = new LightsView(this);
            setContentView(lights);
            return;
        }
        if (STYLE_MYSTIFY.equals(style)) {
            mystify = new MystifyView(this);
            setContentView(mystify);
            return;
        }
        setContentView(FontChoice.inflater(this).inflate(R.layout.dream_clock, null));
        ClockFormat.apply(getWindow().getDecorView(), Config.load(this).clockFormat);
        scene = new ClockScene(getWindow().getDecorView());
        scene.useHomeWallpaper(this);
    }

    @Override
    public void onDreamingStarted() {
        super.onDreamingStarted();
        if (lights != null) lights.start();
        else if (mystify != null) mystify.start();
        else if (scene != null) scene.start();
    }

    @Override
    public void onDreamingStopped() {
        if (web != null) web.onPause();
        if (lights != null) lights.stop();
        if (mystify != null) mystify.stop();
        if (scene != null) scene.stop();
        super.onDreamingStopped();
    }

    @Override
    public void onDetachedFromWindow() {
        if (web != null) { web.destroy(); web = null; }
        if (lights != null) lights.stop();
        if (mystify != null) mystify.stop();
        if (scene != null) scene.stop();
        super.onDetachedFromWindow();
    }
}
