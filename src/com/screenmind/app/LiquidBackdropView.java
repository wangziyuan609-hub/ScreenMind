package com.screenmind.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

/** Full-window ambient glass tint; the same overlay is composited into the main-screen lens source. */
public class LiquidBackdropView extends View {
    public LiquidBackdropView(Context context) {
        super(context);
        setLayerType(View.LAYER_TYPE_HARDWARE, null);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        applyOverlay(canvas, getWidth(), getHeight());
    }

    public static void applyOverlay(Canvas canvas, int w, int h) {
        if (w <= 0 || h <= 0) {
            return;
        }
        Paint base = new Paint(Paint.ANTI_ALIAS_FLAG);
        base.setShader(new LinearGradient(0f, 0f, 0f, h,
                new int[]{0xB80B1224, 0xC8182036, 0xB80A1020},
                new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0f, 0f, w, h, base);

        Paint blob = new Paint(Paint.ANTI_ALIAS_FLAG);
        drawBlob(canvas, blob, w, h, 0x553B82F6, 0.08f, 0.14f, 0.66f);
        drawBlob(canvas, blob, w, h, 0x4D8B5CF6, 0.96f, 0.06f, 0.62f);
        drawBlob(canvas, blob, w, h, 0x3D22D3EE, 0.88f, 0.88f, 0.56f);
        drawBlob(canvas, blob, w, h, 0x2EF472B6, 0.02f, 0.96f, 0.48f);
    }

    private static void drawBlob(Canvas canvas, Paint blob, int w, int h, int color,
                                 float cx, float cy, float radiusRatio) {
        blob.setShader(new RadialGradient(w * cx, h * cy, Math.max(w, h) * radiusRatio,
                color, color & 0x00FFFFFF, Shader.TileMode.CLAMP));
        canvas.drawRect(0f, 0f, w, h, blob);
    }
}
