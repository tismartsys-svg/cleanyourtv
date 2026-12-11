package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;
import android.widget.FrameLayout;

import java.util.Random;

/**
 * "Lights" screensaver: a handful of large, soft, coloured lights drift slowly over a dark background,
 * their colours adding up where they overlap and shifting gently round the hue wheel, like stage lights
 * seen out of focus.
 *
 * <p>The lights are radial gradients drawn with additive blending into a hardware layer a quarter of the
 * screen's size, which is then scaled up with filtering: the gradients are smooth, so the low resolution
 * does not show, and the GPU fills 1/16 of the pixels. No bitmaps are uploaded per frame.
 */
final class LightsView extends FrameLayout {
    private static final int LIGHTS = 7;
    private static final int DIV = 4;

    private final Random random = new Random();
    /** Per light: path frequencies and phases (a slow Lissajous curve), size and hue offset. */
    private final float[] fx = new float[LIGHTS], fy = new float[LIGHTS];
    private final float[] px = new float[LIGHTS], py = new float[LIGHTS];
    private final float[] size = new float[LIGHTS], hueOffset = new float[LIGHTS];
    private final float[] pulse = new float[LIGHTS];
    private final float[] hsv = new float[3];
    private final Layer layer;
    private final InfoOverlay info;
    private boolean running;
    private long startNanos;
    private float baseHue;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            layer.invalidate();
            info.tickClock();
            info.drift((System.nanoTime() - startNanos) / 1e9f, getWidth(), getHeight());
            postOnAnimation(tick);
        }
    };

    LightsView(Context ctx) {
        super(ctx);
        setBackgroundColor(0xFF04050A);
        baseHue = random.nextFloat() * 360f;
        for (int i = 0; i < LIGHTS; i++) {
            // Periods of roughly 40 to 120 seconds per axis: calm, never quite repeating.
            fx[i] = (float) (2 * Math.PI / (40 + random.nextFloat() * 80));
            fy[i] = (float) (2 * Math.PI / (40 + random.nextFloat() * 80));
            px[i] = random.nextFloat() * 6.283f;
            py[i] = random.nextFloat() * 6.283f;
            size[i] = 0.28f + random.nextFloat() * 0.22f;      // radius as a fraction of the screen height
            hueOffset[i] = i * (360f / LIGHTS) * 0.55f;          // neighbouring, not opposite, colours
            pulse[i] = random.nextFloat() * 6.283f;
        }
        layer = new Layer(ctx);
        layer.setLayerType(LAYER_TYPE_HARDWARE, new Paint(Paint.FILTER_BITMAP_FLAG));
        addView(layer);
        info = new InfoOverlay(ctx);
        addView(info, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
    }

    void start() {
        if (running) return;
        running = true;
        if (startNanos == 0) startNanos = System.nanoTime();
        postOnAnimation(tick);
    }

    void stop() {
        running = false;
        removeCallbacks(tick);
    }

    /** The lights, drawn at 1/DIV of the screen and scaled up by DIV around the top-left corner. */
    private final class Layer extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int[] colors = new int[3];
        private final float[] stops = {0f, 0.4f, 1f};

        Layer(Context ctx) {
            super(ctx);
            paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
            setPivotX(0);
            setPivotY(0);
            setScaleX(DIV);
            setScaleY(DIV);
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            setMeasuredDimension(Math.max(1, MeasureSpec.getSize(widthSpec) / DIV),
                    Math.max(1, MeasureSpec.getSize(heightSpec) / DIV));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            float t = (System.nanoTime() - startNanos) / 1e9f;
            float hueNow = (baseHue + t * 3f) % 360f;            // a full colour cycle every two minutes
            for (int i = 0; i < LIGHTS; i++) {
                // Centres wander over the screen and a little beyond its edges.
                float cx = w * (0.5f + 0.58f * (float) Math.sin(t * fx[i] + px[i]));
                float cy = h * (0.5f + 0.58f * (float) Math.sin(t * fy[i] + py[i]));
                float breathe = 0.85f + 0.15f * (float) Math.sin(t * 0.25f + pulse[i]);
                float r = h * size[i] * breathe;
                hsv[0] = (hueNow + hueOffset[i]) % 360f;
                hsv[1] = 0.75f;
                hsv[2] = 1f;
                int rgb = Color.HSVToColor(hsv) & 0x00FFFFFF;
                colors[0] = 0x8C000000 | rgb;
                colors[1] = 0x3C000000 | rgb;
                colors[2] = rgb;                                  // fully transparent edge
                paint.setShader(new RadialGradient(cx, cy, r, colors, stops, Shader.TileMode.CLAMP));
                canvas.drawCircle(cx, cy, r, paint);
            }
        }
    }
}
