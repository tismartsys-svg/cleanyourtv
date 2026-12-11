package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.AssetManager;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Themes bundled in the APK under assets/themes/&lt;name&gt;/, applied on the TV without a computer.
 * Applying one writes the same files tools/theme.sh pushes (config.json, wallpaper.jpg, wallpapers/,
 * theme_revision) into Config.dir, so Config picks it up exactly like a pushed theme. The owner's dock
 * and hidden apps (config.xml) are kept: dock_apps and hidden_apps are dropped from the theme's config.json.
 */
final class ThemeLibrary {
    static final String ASSET_ROOT = "themes";
    /** The bundled theme last applied from Launcher settings, for the settings row. */
    static final String CURRENT_KEY = "bundled_theme";
    private static final String[] KEEP_OWNER_KEYS = {"dock_apps", "hidden_apps"};

    private ThemeLibrary() {}

    /** Bundled theme names, sorted; empty if the APK has none. */
    static List<String> names(Context ctx) {
        List<String> out = new ArrayList<>();
        try {
            String[] list = ctx.getAssets().list(ASSET_ROOT);
            if (list != null) {
                Arrays.sort(list);
                for (String n : list) {
                    String[] files = ctx.getAssets().list(ASSET_ROOT + "/" + n);
                    if (files != null && Arrays.asList(files).contains(Config.FILE_NAME)) out.add(n);
                }
            }
        } catch (IOException ignored) {
            // No bundled themes: the row offers nothing.
        }
        return out;
    }

    /** "aerial" -> "Aerial", "istanbul_v2" -> "Istanbul v2", "new-year" -> "New year". */
    static String label(String name) {
        if ("default".equals(name)) return "Predefinido";
        String s = name.replace('_', ' ').replace('-', ' ');
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** Replaces the theme files in Config.dir with the bundled theme {@code name}. Runs off the UI thread. */
    static void apply(Context ctx, String name) throws IOException {
        File dir = Config.dir(ctx);
        if (dir == null) throw new IOException("external files directory unavailable");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("cannot create " + dir);
        AssetManager assets = ctx.getAssets();
        String base = ASSET_ROOT + "/" + name;

        // Clear the previous theme, as a theme.sh push does.
        delete(new File(dir, Config.FILE_NAME));
        delete(new File(dir, "wallpaper.jpg"));
        File walls = new File(dir, ThemeFiles.WALLPAPERS);
        File[] old = walls.listFiles();
        if (old != null) {
            for (File f : old) {
                if (ThemeFiles.collectionImage(f.getName()) || WallpaperCaptions.FILE_NAME.equals(f.getName())) delete(f);
            }
        }

        // config.json without the keys that belong to the owner's own layout.
        String json = new String(read(assets, base + "/" + Config.FILE_NAME), StandardCharsets.UTF_8);
        try {
            JSONObject o = new JSONObject(json);
            for (String k : KEEP_OWNER_KEYS) o.remove(k);
            json = o.toString(2);
        } catch (Exception e) {
            throw new IOException("theme " + name + " has an unreadable config.json", e);
        }
        write(new File(dir, Config.FILE_NAME), json.getBytes(StandardCharsets.UTF_8));

        String[] top = assets.list(base);
        if (top != null && Arrays.asList(top).contains("wallpaper.jpg")) {
            write(new File(dir, "wallpaper.jpg"), read(assets, base + "/wallpaper.jpg"));
        }
        String[] collection = assets.list(base + "/" + ThemeFiles.WALLPAPERS);
        if (collection != null && collection.length > 0) {
            if (!walls.isDirectory() && !walls.mkdirs()) throw new IOException("cannot create " + walls);
            for (String f : collection) {
                if (ThemeFiles.collectionImage(f) || WallpaperCaptions.FILE_NAME.equals(f)) {
                    write(new File(walls, f), read(assets, base + "/" + ThemeFiles.WALLPAPERS + "/" + f));
                }
            }
        }

        // A new revision makes Config treat this as a fresh theme push (on-TV choices reset).
        write(new File(dir, "theme_revision"),
                ("bundled:" + name + ":" + System.currentTimeMillis()).getBytes(StandardCharsets.UTF_8));
        SharedPreferences choices = ctx.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE);
        choices.edit().putString(CURRENT_KEY, name).commit();
    }

    private static void delete(File f) {
        if (f.isFile()) //noinspection ResultOfMethodCallIgnored
            f.delete();
    }

    private static byte[] read(AssetManager assets, String path) throws IOException {
        try (InputStream in = assets.open(path); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toByteArray();
        }
    }

    private static void write(File f, byte[] data) throws IOException {
        File tmp = new File(f.getParentFile(), f.getName() + ".tmp");
        try (OutputStream out = new FileOutputStream(tmp)) {
            out.write(data);
        }
        if (!tmp.renameTo(f)) {
            delete(f);
            if (!tmp.renameTo(f)) throw new IOException("cannot write " + f);
        }
    }
}
