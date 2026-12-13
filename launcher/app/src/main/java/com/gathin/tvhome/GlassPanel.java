package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.widget.FrameLayout;

/**
 * A panel's glass: the blurred picture of what is behind it (see {@link Backdrop}) seen through a rounded
 * slab, with the veil, the bright top edge and the soft rim that make it read as glass rather than as a
 * translucent rectangle.
 *
 * <p>The slab takes its colour from the screen behind it, so it is never a flat dark box: over a dark
 * wallpaper it is dark and over a bright one it is bright, which is what the frosted material looks like on
 * a phone. Without a picture (the very first panel, or a capture that failed) it falls back to a plain
 * veil.
 *
 * <p>The panel is this group itself, so its size is whatever its rows need; the slab is drawn inset by
 * {@link #INSET_DP} on every side, which is the room the shadow needs, and the rows are padded by the same
 * amount so they sit inside the slab.
 */
final class GlassPanel extends FrameLayout {

    /** Room left around the slab for its shadow, in dp. The rows are padded by the same amount. */
    static final float INSET_DP = 16f;

    private final Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glass = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint veil = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final RectF rect = new RectF();
    private final Rect source = new Rect();
    private final int[] place = new int[2];
    private final float density;
    private final float inset;
    private final float radius;

    public GlassPanel(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        inset = INSET_DP * density;
        radius = 22f * density;
        // The colour of the glass is the backdrop with its saturation lifted, as a frosted material keeps
        // more colour than a plain blur does.
        ColorMatrix matrix = new ColorMatrix();
        matrix.setSaturation(1.5f);
        glass.setColorFilter(new ColorMatrixColorFilter(matrix));
        veil.setColor(0x1FFFFFFF);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(1.2f * density);
        shadow.setStyle(Paint.Style.STROKE);
        // A group draws nothing by default: this one paints the slab behind its rows.
        setWillNotDraw(false);
        setClipChildren(false);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        rect.set(inset, inset, w - inset, h - inset);
        sheen.setShader(new LinearGradient(rect.left, rect.top, rect.left, rect.top + rect.height() * 0.5f,
                0x38FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        rim.setShader(new LinearGradient(rect.left, rect.top, rect.left, rect.bottom,
                0xF2FFFFFF, 0x33FFFFFF, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;

        // The shadow is a few rings spreading out from the slab and sinking a little, which is what a blur
        // filter would draw, without the filter.
        int rings = 8;
        float step = inset / rings;
        shadow.setStrokeWidth(step + 0.5f);
        for (int i = rings; i >= 1; i--) {
            float o = step * i;
            shadow.setColor(Math.round(0x4D * (1f - (float) (i - 1) / rings)) << 24);
            canvas.drawRoundRect(rect.left - o * 0.6f, rect.top - o * 0.4f + 4f * density,
                    rect.right + o * 0.6f, rect.bottom + o + 4f * density, radius + o, radius + o, shadow);
        }

        canvas.save();
        clip.reset();
        clip.addRoundRect(rect, radius, radius, Path.Direction.CW);
        canvas.clipPath(clip);
        Bitmap backdrop = Backdrop.image();
        int screenWidth = Backdrop.screenWidth(), screenHeight = Backdrop.screenHeight();
        if (backdrop != null && screenWidth > 0 && screenHeight > 0) {
            // The slab's own place on screen, so the glass shows the part of the picture that is behind it.
            getLocationInWindow(place);
            float kx = backdrop.getWidth() / (float) screenWidth, ky = backdrop.getHeight() / (float) screenHeight;
            float left = place[0] + rect.left, top = place[1] + rect.top;
            source.set(Math.round(left * kx), Math.round(top * ky),
                    Math.round((left + rect.width()) * kx), Math.round((top + rect.height()) * ky));
            canvas.drawBitmap(backdrop, source, rect, glass);
        } else {
            canvas.drawColor(0x33000000);
        }
        canvas.drawRect(rect, veil);
        canvas.drawRect(rect, sheen);
        canvas.restore();

        float half = rim.getStrokeWidth() / 2f;
        canvas.drawRoundRect(rect.left + half, rect.top + half, rect.right - half, rect.bottom - half,
                radius, radius, rim);
    }
}
