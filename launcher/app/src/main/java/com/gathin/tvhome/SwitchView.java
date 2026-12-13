package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/**
 * The network panel's VPN switch: a rounded track with a thumb, green while the tunnel is up. It never takes
 * focus itself, so the remote's D-pad stays on the row and OK toggles it.
 */
final class SwitchView extends View {

    private static final int TRACK_ON = 0xFF30D158;
    private static final int TRACK_OFF = 0x59FFFFFF;
    private static final int THUMB = 0xFFFFFFFF;

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumb = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float density;
    private boolean on;

    SwitchView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        setFocusable(false);
        setClickable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void setOn(boolean on) {
        if (this.on == on) return;
        this.on = on;
        invalidate();
    }

    boolean isOn() {
        return on;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(Math.round(44 * density), Math.round(26 * density));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight();
        rect.set(0, 0, w, h);
        track.setColor(on ? TRACK_ON : TRACK_OFF);
        canvas.drawRoundRect(rect, h / 2f, h / 2f, track);
        thumb.setColor(THUMB);
        float r = h / 2f - 3f * density;
        float cx = on ? w - h / 2f : h / 2f;
        canvas.drawCircle(cx, h / 2f, r, thumb);
    }
}
