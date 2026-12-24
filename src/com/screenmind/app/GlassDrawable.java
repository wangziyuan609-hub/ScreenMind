package com.screenmind.app;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** A small, dependency-free "liquid glass" surface: translucent gradient, gloss and rim. */
public class GlassDrawable extends Drawable {
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gloss = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lowGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shape = new Path();
    private final RectF rect = new RectF();

    private final int topColor;
    private final int bottomColor;
    private final int borderColor;
    private final int glossColor;
    private final float radius;
    private final float strokeWidth;
    private final boolean circle;

    public GlassDrawable(int topColor, int bottomColor, int borderColor, int glossColor,
                         float radius, float strokeWidth, boolean circle) {
        this.topColor = topColor;
        this.bottomColor = bottomColor;
        this.borderColor = borderColor;
        this.glossColor = glossColor;
        this.radius = radius;
        this.strokeWidth = strokeWidth;
        this.circle = circle;
        border.setStyle(Paint.Style.STROKE);
    }

    @Override
    public void draw(Canvas canvas) {
        rect.set(getBounds());
        if (rect.width() <= 0f || rect.height() <= 0f) {
            return;
        }
        shape.reset();
        if (circle) {
            shape.addOval(rect, Path.Direction.CW);
        } else {
            shape.addRoundRect(rect, radius, radius, Path.Direction.CW);
        }

        fill.setShader(new LinearGradient(0f, rect.top, 0f, rect.bottom,
                topColor, bottomColor, Shader.TileMode.CLAMP));

        canvas.save();
        canvas.clipPath(shape);
        canvas.drawRect(rect, fill);

        // Liquid highlight: a soft light pooling near the top-left.
        gloss.setShader(new RadialGradient(
                rect.left + rect.width() * 0.26f,
                rect.top + rect.height() * 0.08f,
                Math.max(rect.width(), rect.height()) * 0.95f,
                new int[]{glossColor, glossColor & 0x00FFFFFF},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(rect, gloss);

        // A second, dimmer glow from the lower-right keeps the edge from feeling flat.
        lowGlow.setShader(new RadialGradient(
                rect.right - rect.width() * 0.18f,
                rect.bottom + rect.height() * 0.10f,
                Math.max(rect.width(), rect.height()) * 0.72f,
                new int[]{glossColor & 0x00FFFFFF, glossColor & 0x66FFFFFF},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(rect, lowGlow);
        canvas.restore();

        border.setStrokeWidth(strokeWidth);
        border.setColor(borderColor);
        canvas.drawPath(shape, border);
    }

    @Override
    public void setAlpha(int alpha) {
        fill.setAlpha(alpha);
        border.setAlpha(alpha);
        gloss.setAlpha(alpha);
        lowGlow.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        fill.setColorFilter(colorFilter);
        border.setColorFilter(colorFilter);
        gloss.setColorFilter(colorFilter);
        lowGlow.setColorFilter(colorFilter);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
