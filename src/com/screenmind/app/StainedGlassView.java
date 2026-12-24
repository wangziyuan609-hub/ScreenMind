package com.screenmind.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/**
 * Decorative stained-glass layer drawn over the live system blur behind the panel.
 * It never samples the screen: the only "background" is the window's real-time blur,
 * and this view adds translucent colour, facets, glare and a luminous edge.
 */
final class StainedGlassView extends View {
    private final float radius;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shape = new Path();
    private final RectF rect = new RectF();

    void setTransparency(int percent) {
        int clamped = Math.max(0, Math.min(100, percent));
        setAlpha((100 - clamped) / 100f);
    }

    StainedGlassView(Context context) {
        super(context);
        radius = 30f * context.getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(1.2f * context.getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        rect.set(0f, 0f, w, h);
        shape.reset();
        shape.addRoundRect(rect, radius, radius, Path.Direction.CW);

        canvas.save();
        canvas.clipPath(shape);

        // Deep coloured glass body: translucent enough that the live blur shows through.
        fill.setShader(new LinearGradient(0f, 0f, 0f, h,
                new int[]{0xFF1B3146, 0xFF142238, 0xFF0B1424},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0f, 0f, w, h, fill);

        // Painted light pools: cyan from the upper-left, rose from the right,
        // amber from below, emerald from the lower-left. All are translucent.
        float span = Math.max(w, h);
        glow.setShader(new RadialGradient(w * 0.10f, h * 0.04f, span * 0.72f,
                new int[]{0xFF47CFFF, 0x00000000}, null, Shader.TileMode.CLAMP));
        canvas.drawRect(0f, 0f, w, h, glow);
        glow.setShader(new RadialGradient(w * 0.98f, h * 0.26f, w * 0.88f,
                new int[]{0xFFFF78C7, 0x00000000}, null, Shader.TileMode.CLAMP));
        canvas.drawRect(0f, 0f, w, h, glow);
        glow.setShader(new RadialGradient(w * 0.48f, h * 1.08f, w * 0.78f,
                new int[]{0xFFFFD27A, 0x00000000}, null, Shader.TileMode.CLAMP));
        canvas.drawRect(0f, 0f, w, h, glow);
        glow.setShader(new RadialGradient(0f, h * 0.88f, w * 0.62f,
                new int[]{0xFF5CE6B4, 0x00000000}, null, Shader.TileMode.CLAMP));
        canvas.drawRect(0f, 0f, w, h, glow);

        // Diagonal window glare.
        sheen.setShader(new LinearGradient(0f, 0f, w, h,
                new int[]{0x00FFFFFF, 0xCCFFFFFF, 0x22FFFFFF, 0x00FFFFFF},
                new float[]{0f, 0.18f, 0.44f, 0.72f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0f, 0f, w, h, sheen);

        canvas.restore();

        // Luminous coloured rim, visible over the blur at the edge.
        border.setShader(new LinearGradient(0f, 0f, w, h,
                new int[]{0xAAEFFAFF, 0x77B5D2FF, 0x77E6A0FF, 0x77FF9DD6, 0x88FFE3A0},
                null, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect, radius, radius, border);
    }
}
