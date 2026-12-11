package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;
import android.widget.FrameLayout;

import java.util.Random;

/**
 * A screensaver in the spirit of the classic "Mystify": two four-cornered outlines bounce around a black
 * screen, each leaving a dense trail of earlier positions that fades quadratically, while their colours
 * drift slowly round the hue wheel.
 *
 * <p>The neon glow comes from two small hardware layers (1/4 and 1/8 of the screen) holding only the newest
 * outlines drawn thick; each layer is scaled up to full size, and the GPU's bilinear filtering of that
 * scale turns the thick lines into a soft halo. Everything stays on the GPU: no bitmap is uploaded per frame
 * and no wide translucent stroke is drawn at full resolution, both of which were too slow on a TV GPU.
 */
final class MystifyView extends FrameLayout {
    private static final int SHAPES = 2;
    private static final int CORNERS = 4;
    /** Outlines kept per shape, newest first; one is recorded every TRAIL_STEP frames. */
    private static final int TRAIL = 28;
    private static final int TRAIL_STEP = 2;
    /** Newest outlines that also glow. */
    private static final int GLOW_OUTLINES = 5;

    private final Random random = new Random();
    private final float[][] x = new float[SHAPES][CORNERS];
    private final float[][] y = new float[SHAPES][CORNERS];
    private final float[][] vx = new float[SHAPES][CORNERS];
    private final float[][] vy = new float[SHAPES][CORNERS];
    /** history[shape][slot][corner*2 (+1)]: a ring of past outlines, in full-screen pixels. */
    private final float[][][] history = new float[SHAPES][TRAIL][CORNERS * 2];
    private final int[] head = new int[SHAPES];
    private final int[] filled = new int[SHAPES];
    private final float[] hue = new float[SHAPES];
    private final int[] rgb = new int[SHAPES];
    private final float[] hsv = new float[3];
    private final Layer sharp;
    private final Layer glowNear;
    private final Layer glowFar;
    private boolean running;
    private boolean seeded;
    private long frame;
    private long lastNanos;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            step();
            sharp.invalidate();
            glowNear.invalidate();
            glowFar.invalidate();
            postOnAnimation(tick);
        }
    };

    MystifyView(Context ctx) {
        super(ctx);
        setBackgroundColor(Color.BLACK);
        float density = ctx.getResources().getDisplayMetrics().density;
        float stroke = Math.max(1f, 1.5f * density);
        hue[0] = random.nextFloat() * 360f;
        hue[1] = (hue[0] + 150f) % 360f;
        glowFar = new Layer(ctx, 8, 3f, 110, GLOW_OUTLINES);
        glowNear = new Layer(ctx, 4, 3f, 150, GLOW_OUTLINES);
        sharp = new Layer(ctx, 1, stroke, 255, TRAIL);
        // The glow layers are rendered small into their own GPU layer, then scaled up with filtering.
        glowFar.setLayerType(LAYER_TYPE_HARDWARE, new Paint(Paint.FILTER_BITMAP_FLAG));
        glowNear.setLayerType(LAYER_TYPE_HARDWARE, new Paint(Paint.FILTER_BITMAP_FLAG));
        addView(glowFar);
        addView(glowNear);
        addView(sharp);
    }

    void start() {
        if (running) return;
        running = true;
        postOnAnimation(tick);
    }

    void stop() {
        running = false;
        lastNanos = 0;
        removeCallbacks(tick);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w == 0 || h == 0) return;
        // Speed scales with the screen so a 4K and a 1080p panel look the same (one unit per 60 Hz frame).
        float base = Math.min(w, h) / 360f;
        for (int s = 0; s < SHAPES; s++) {
            for (int c = 0; c < CORNERS; c++) {
                x[s][c] = random.nextFloat() * w;
                y[s][c] = random.nextFloat() * h;
                vx[s][c] = (0.5f + random.nextFloat()) * base * (random.nextBoolean() ? 1 : -1);
                vy[s][c] = (0.5f + random.nextFloat()) * base * (random.nextBoolean() ? 1 : -1);
            }
            filled[s] = 0;
        }
        seeded = true;
    }

    private void step() {
        if (!seeded) return;
        // Move by elapsed time, not by frame, so the speed is the same at 30 or 60 fps.
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 1f : Math.min(4f, (now - lastNanos) / 16_666_667f);
        lastNanos = now;
        int w = getWidth(), h = getHeight();
        for (int s = 0; s < SHAPES; s++) {
            for (int c = 0; c < CORNERS; c++) {
                x[s][c] += vx[s][c] * dt;
                y[s][c] += vy[s][c] * dt;
                if (x[s][c] < 0) { x[s][c] = 0; vx[s][c] = Math.abs(vx[s][c]); }
                else if (x[s][c] > w) { x[s][c] = w; vx[s][c] = -Math.abs(vx[s][c]); }
                if (y[s][c] < 0) { y[s][c] = 0; vy[s][c] = Math.abs(vy[s][c]); }
                else if (y[s][c] > h) { y[s][c] = h; vy[s][c] = -Math.abs(vy[s][c]); }
            }
            hue[s] = (hue[s] + 0.12f * dt) % 360f;
            hsv[0] = hue[s];
            hsv[1] = 0.85f;
            hsv[2] = 1f;
            rgb[s] = Color.HSVToColor(hsv) & 0x00FFFFFF;
            if (frame % TRAIL_STEP == 0) {
                head[s] = (head[s] + 1) % TRAIL;
                float[] slot = history[s][head[s]];
                for (int c = 0; c < CORNERS; c++) {
                    slot[c * 2] = x[s][c];
                    slot[c * 2 + 1] = y[s][c];
                }
                if (filled[s] < TRAIL) filled[s]++;
            }
        }
        frame++;
    }

    /**
     * One drawing of the trail. {@code div} 1 is the sharp, full-size trail; 4 and 8 are glow layers that
     * measure 1/div of the screen and are scaled back up by div around the top-left corner.
     */
    private final class Layer extends View {
        private final int div;
        private final int maxAlpha;
        private final int outlines;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float[] lines = new float[CORNERS * 4];

        Layer(Context ctx, int div, float width, int maxAlpha, int outlines) {
            super(ctx);
            this.div = div;
            this.maxAlpha = maxAlpha;
            this.outlines = outlines;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(width);
            if (div > 1) paint.setStrokeCap(Paint.Cap.ROUND);
            setPivotX(0);
            setPivotY(0);
            setScaleX(div);
            setScaleY(div);
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            setMeasuredDimension(Math.max(1, MeasureSpec.getSize(widthSpec) / div),
                    Math.max(1, MeasureSpec.getSize(heightSpec) / div));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float k = 1f / div;
            for (int s = 0; s < SHAPES; s++) {
                int n = Math.min(outlines, filled[s]);
                // Oldest first, so newer outlines are drawn over older ones.
                for (int i = n - 1; i >= 0; i--) {
                    float[] p = history[s][(head[s] - i + TRAIL) % TRAIL];
                    for (int c = 0; c < CORNERS; c++) {
                        int m = (c + 1) % CORNERS;
                        lines[c * 4] = p[c * 2] * k;
                        lines[c * 4 + 1] = p[c * 2 + 1] * k;
                        lines[c * 4 + 2] = p[m * 2] * k;
                        lines[c * 4 + 3] = p[m * 2 + 1] * k;
                    }
                    float age = (float) i / n;
                    float fade = (1f - age) * (1f - age);   // quadratic falloff
                    paint.setColor(((int) (maxAlpha * fade) << 24) | rgb[s]);
                    canvas.drawLines(lines, paint);
                }
            }
        }
    }
}
