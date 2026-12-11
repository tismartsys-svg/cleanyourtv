package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Clock, date and a two-line weather report (now and tomorrow) for the Lights screensaver. The block
 * drifts slowly over the screen on a long Lissajous path, so nothing stays still long enough to mark
 * the panel.
 *
 * <p>Weather is off unless the build sets a place (weather.place, weather.latitude and weather.longitude in the
 * git-ignored local.properties). Then it comes from Open-Meteo (free, no account): one HTTPS request with those
 * coordinates, at most every 30 minutes, cached across screensaver runs. Nothing else is sent.
 */
final class InfoOverlay extends LinearLayout {
    private static final String URL_FORECAST = "https://api.open-meteo.com/v1/forecast"
            + "?current=temperature_2m,weather_code"
            + "&daily=weather_code,temperature_2m_max,temperature_2m_min"
            + "&timezone=Europe%2FLisbon&forecast_days=2";
    private static final long REFRESH_MS = 30 * 60 * 1000L;

    /** Last report, shared by every screensaver run in this process. */
    private static String nowLine, tomorrowLine;
    private static long fetchedAt;
    private static boolean fetching;

    private final TextView time, date, now, tomorrow;
    /** The place to report on, or empty: no weather and no network. */
    private final String place, forecastUrl;
    private final Locale pt = new Locale("pt", "PT");
    private final boolean h24;
    private final Handler main = new Handler(Looper.getMainLooper());
    private String shownMinute = "";

    InfoOverlay(Context ctx) {
        super(ctx);
        setOrientation(VERTICAL);
        setGravity(Gravity.START);
        setPadding(0, 0, dp(12), 0);
        h24 = android.text.format.DateFormat.is24HourFormat(ctx);
        String latitude = ctx.getString(R.string.weather_latitude);
        String longitude = ctx.getString(R.string.weather_longitude);
        place = latitude.isEmpty() || longitude.isEmpty() ? "" : ctx.getString(R.string.weather_place);
        forecastUrl = URL_FORECAST + "&latitude=" + latitude + "&longitude=" + longitude;
        // The font from Launcher settings; the original look is the system's thin and light cuts.
        String chosen = FontChoice.current(ctx);
        boolean original = FontChoice.DEFAULT.equals(chosen);
        Typeface thin = original ? Typeface.create("sans-serif-thin", Typeface.NORMAL) : FontChoice.face(ctx, chosen, 200);
        Typeface light = original ? Typeface.create("sans-serif-light", Typeface.NORMAL) : FontChoice.face(ctx, chosen, 300);
        time = text(ctx, 88, thin, 0xF2FFFFFF);
        date = text(ctx, 20, light, 0xCCFFFFFF);
        now = text(ctx, 22, light, 0xE6FFFFFF);
        tomorrow = text(ctx, 18, light, 0xB3FFFFFF);
        addView(time);
        addView(date);
        LayoutParams gap = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        gap.topMargin = dp(18);
        addView(now, gap);
        addView(tomorrow);
        if (place.isEmpty()) {
            now.setVisibility(GONE);
            tomorrow.setVisibility(GONE);
        }
        showWeather();
        tickClock();
    }

    private TextView text(Context ctx, int sp, Typeface face, int color) {
        TextView v = new TextView(ctx);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        v.setTypeface(face);
        v.setTextColor(color);
        v.setShadowLayer(dp(6), 0, 0, 0x99000000);
        v.setIncludeFontPadding(false);
        v.setSingleLine(true);   // never wrap: the block is as wide as its longest line
        return v;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    /** Called every frame by the screensaver; updates the text only when the minute changes. */
    void tickClock() {
        Date d = new Date();
        String minute = new SimpleDateFormat(h24 ? "HH:mm" : "h:mm", pt).format(d);
        if (minute.equals(shownMinute)) return;
        shownMinute = minute;
        time.setText(minute);
        String day = new SimpleDateFormat("EEEE, d 'de' MMMM", pt).format(d).toUpperCase(pt);
        date.setText(day);
        fitWidth();
        if (System.currentTimeMillis() - fetchedAt > REFRESH_MS) fetchWeather();
    }

    /** Moves the block along a slow path inside the screen; {@code t} is seconds since start. */
    void drift(float t, int screenW, int screenH) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        float margin = screenH * 0.06f;
        float fx = 0.5f + 0.5f * (float) Math.sin(t * 2 * Math.PI / 340 + 1.3);
        float fy = 0.5f + 0.5f * (float) Math.sin(t * 2 * Math.PI / 470 + 0.4);
        setTranslationX(margin + fx * Math.max(0, screenW - w - 2 * margin));
        setTranslationY(margin + fy * Math.max(0, screenH - h - 2 * margin));
    }

    private void showWeather() {
        now.setText(nowLine != null ? nowLine : place + " · a obter a meteorologia…");
        tomorrow.setText(tomorrowLine != null ? tomorrowLine : "");
        fitWidth();
    }

    /**
     * Gives every line the width of the widest one, measured from the paint. Left to wrap_content, the block
     * took the width of the weather line and clipped a longer date ("DOMINGO, 6 DE DEZEMBRO" lost its last letter).
     */
    private void fitWidth() {
        TextView[] lines = {time, date, now, tomorrow};
        int w = 0;
        for (TextView v : lines) {
            w = Math.max(w, (int) Math.ceil(v.getPaint().measureText(v.getText().toString())));
        }
        w += dp(16);   // room for the glyph overhang and the shadow
        for (TextView v : lines) {
            LayoutParams lp = (LayoutParams) v.getLayoutParams();
            if (lp == null) lp = new LayoutParams(w, LayoutParams.WRAP_CONTENT);
            lp.width = w;
            v.setLayoutParams(lp);
        }
        setClipChildren(false);
        setClipToPadding(false);
    }

    private void fetchWeather() {
        if (fetching || place.isEmpty()) return;
        fetching = true;
        new Thread(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(forecastUrl).openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                String body;
                try (InputStream in = c.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    body = out.toString("UTF-8");
                } finally {
                    c.disconnect();
                }
                JSONObject j = new JSONObject(body);
                JSONObject cur = j.getJSONObject("current");
                JSONObject day = j.getJSONObject("daily");
                JSONArray max = day.getJSONArray("temperature_2m_max");
                JSONArray min = day.getJSONArray("temperature_2m_min");
                JSONArray code = day.getJSONArray("weather_code");
                nowLine = place + " · " + Math.round(cur.getDouble("temperature_2m")) + "° · "
                        + describe(cur.getInt("weather_code"));
                tomorrowLine = "Amanhã · " + Math.round(min.getDouble(1)) + "° / "
                        + Math.round(max.getDouble(1)) + "° · " + describe(code.getInt(1));
                fetchedAt = System.currentTimeMillis();
            } catch (Exception e) {
                // Offline or a bad reply: keep the last report and try again in 5 minutes.
                fetchedAt = System.currentTimeMillis() - REFRESH_MS + 5 * 60 * 1000L;
            } finally {
                fetching = false;
                main.post(this::showWeather);
            }
        }, "weather").start();
    }

    /** WMO weather interpretation codes, as Open-Meteo returns them, in European Portuguese. */
    private static String describe(int c) {
        if (c == 0) return "Céu limpo";
        if (c == 1) return "Pouco nublado";
        if (c == 2) return "Parcialmente nublado";
        if (c == 3) return "Nublado";
        if (c == 45 || c == 48) return "Nevoeiro";
        if (c >= 51 && c <= 57) return "Chuvisco";
        if (c == 61 || c == 80) return "Chuva fraca";
        if (c == 63 || c == 81) return "Chuva";
        if (c == 65 || c == 82) return "Chuva forte";
        if (c == 66 || c == 67) return "Chuva gelada";
        if (c >= 71 && c <= 77 || c == 85 || c == 86) return "Neve";
        if (c >= 95) return "Trovoada";
        return "—";
    }
}
