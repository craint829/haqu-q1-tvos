package com.gathin.tvhome;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The blurred picture of Home that a glass panel shows through itself: what is behind the panel, taken once
 * when the panel opens, downscaled and blurred.
 *
 * <p>Android 9 has no backdrop blur for a window, so the launcher takes its own picture instead: Home's view
 * tree drawn into a small bitmap, with the current frame of the video wallpaper underneath it (a SurfaceView
 * is not part of what a view tree draws). The picture stays still for as long as the panel is open, which is
 * what frosted glass looks like anyway.
 */
final class Backdrop {

    /** Width of the blurred copy: a sixth of 1080p, enough for a heavy blur and cheap to draw. */
    private static final int WIDTH = 320;
    /** Box-blur radius, applied three times: close enough to a wide gaussian. */
    private static final int RADIUS = 4;
    private static final int PASSES = 3;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor();

    private static Bitmap image;
    private static int screenWidth, screenHeight;
    private static Runnable listener;

    private Backdrop() { }

    /** The blurred picture, or null while none has been taken. */
    static synchronized Bitmap image() {
        return image;
    }

    /** The size of the screen the picture was taken at, so a panel can map its own place onto it. */
    static synchronized int screenWidth() {
        return screenWidth;
    }

    static synchronized int screenHeight() {
        return screenHeight;
    }

    /** Called on the main thread when a later picture (the video's frame) replaces the one on screen. */
    static synchronized void listen(Runnable runnable) {
        listener = runnable;
    }

    /**
     * Takes the picture Home's panels show through their glass.
     *
     * <p>The view tree is drawn at once, so the panel that opens right after this has something to show. The
     * video wallpaper's frame takes a decoder to read, so it is fetched on a worker and swapped in when it
     * is ready.
     *
     * @param video Home's video wallpaper, or null when there is none
     */
    static void capture(Activity home, VideoWallpaper video) {
        View decor = home.getWindow().getDecorView();
        int w = decor.getWidth(), h = decor.getHeight();
        if (w <= 0 || h <= 0) return;
        synchronized (Backdrop.class) {
            screenWidth = w;
            screenHeight = h;
        }
        boolean videoUp = video != null && video.selected();
        publish(draw(decor, w, h, null));
        if (!videoUp) return;
        WORK.execute(() -> {
            Bitmap frame = video.frame(WIDTH, Math.max(1, Math.round(WIDTH * (float) h / w)));
            if (frame == null) return;
            MAIN.post(() -> {
                // The view tree can only be drawn on the main thread, so the redraw waits for the frame.
                publish(draw(decor, w, h, frame));
                Runnable runnable;
                synchronized (Backdrop.class) {
                    runnable = listener;
                }
                if (runnable != null) runnable.run();
            });
        });
    }

    private static void publish(Bitmap picture) {
        synchronized (Backdrop.class) {
            image = picture;
        }
    }

    /** Home drawn into a small bitmap, blurred, optionally over a frame of the video wallpaper. */
    private static Bitmap draw(View decor, int w, int h, Bitmap under) {
        int height = Math.max(1, Math.round(WIDTH * (float) h / w));
        Bitmap shot = Bitmap.createBitmap(WIDTH, height, Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(shot);
            canvas.scale(WIDTH / (float) w, height / (float) h);
            if (under != null) {
                // The player crops the video to fill the screen, so the frame is laid out the same way.
                float scale = Math.max(w / (float) under.getWidth(), h / (float) under.getHeight());
                float fw = under.getWidth() * scale, fh = under.getHeight() * scale;
                canvas.drawBitmap(under, null, new RectF((w - fw) / 2f, (h - fh) / 2f, (w + fw) / 2f, (h + fh) / 2f), null);
            }
            decor.draw(canvas);
            blur(shot);
            return shot;
        } catch (RuntimeException e) {
            Log.w("TvHome.Backdrop", "Cannot take the backdrop", e);
            return null;
        }
    }

    /** A box blur, run horizontally and vertically {@link #PASSES} times. */
    private static void blur(Bitmap bitmap) {
        int w = bitmap.getWidth(), h = bitmap.getHeight();
        int[] pixels = new int[w * h];
        int[] scratch = new int[w * h];
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h);
        for (int pass = 0; pass < PASSES; pass++) {
            box(pixels, scratch, w, h, true);
            box(scratch, pixels, w, h, false);
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h);
    }

    /** One box pass: each pixel becomes the mean of its {@code 2 * RADIUS + 1} neighbours along one axis. */
    private static void box(int[] from, int[] to, int w, int h, boolean horizontal) {
        int lines = horizontal ? h : w, length = horizontal ? w : h;
        int window = 2 * RADIUS + 1;
        for (int line = 0; line < lines; line++) {
            int start = horizontal ? line * w : line;
            int step = horizontal ? 1 : w;
            int a = 0, r = 0, g = 0, b = 0;
            for (int i = -RADIUS; i <= RADIUS; i++) {
                int at = start + Math.max(0, Math.min(length - 1, i)) * step;
                int pixel = from[at];
                a += pixel >>> 24;
                r += (pixel >> 16) & 0xFF;
                g += (pixel >> 8) & 0xFF;
                b += pixel & 0xFF;
            }
            for (int i = 0; i < length; i++) {
                to[start + i * step] = ((a / window) << 24) | ((r / window) << 16) | ((g / window) << 8) | (b / window);
                int leaving = start + Math.max(0, i - RADIUS) * step;
                int entering = start + Math.min(length - 1, i + RADIUS + 1) * step;
                int out = from[leaving], in = from[entering];
                a += (in >>> 24) - (out >>> 24);
                r += ((in >> 16) & 0xFF) - ((out >> 16) & 0xFF);
                g += ((in >> 8) & 0xFF) - ((out >> 8) & 0xFF);
                b += (in & 0xFF) - (out & 0xFF);
            }
        }
    }
}
