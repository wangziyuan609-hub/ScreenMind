/*
 * AGSL lensing/dispersion code adapted from AndroidLiquidGlassView
 * (MIT License, Copyright (c) 2025-2026 Donny Yang)
 * https://github.com/QmDeve/AndroidLiquidGlassView
 * Local changes: transparent backdrop source, clean rounded outline, rim reflection.
 */
package com.screenmind.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;
import android.util.Log;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewOutlineProvider;

/**
 * A real backdrop-lensing glass view.
 *
 * The transparent backdrop is drawn from the current screen region, blurred and run
 * through a 7-tap dispersion lens shader. A rounded outline clips the output cleanly;
 * the gloss follows the SDF normal instead of drawing a flat border.
 */
public class LiquidGlassView extends View {
    private static final String TAG = "ScreenMind";

    private static final String SHADER = "uniform shader content;\nuniform float2 size;\nuniform float2 offset;\nuniform float4 cornerRadii;\nuniform float refractionHeight;\nuniform float refractionAmount;\nuniform float depthEffect;\nuniform float chromaticAberration;\nuniform float contrast;\nuniform float whitePoint;\nuniform float chromaMultiplier;\nuniform float3 tintColor;\nuniform float tintAlpha;\nuniform float specStrength;\n\nconst half3 rgbToY = half3(0.2126, 0.7152, 0.0722);\n\nfloat radiusAt(float2 coord, float4 radii) {\n    if (coord.x >= 0.0) {\n        if (coord.y <= 0.0) return radii.y;\n        else return radii.z;\n    } else {\n        if (coord.y <= 0.0) return radii.x;\n        else return radii.w;\n    }\n}\n\nfloat sdRoundedRect(float2 coord, float2 halfSize, float radius) {\n    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));\n    float outside = length(max(cornerCoord, 0.0)) - radius;\n    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);\n    return outside + inside;\n}\n\nfloat safeSign(float value) {\n    return value < 0.0 ? -1.0 : 1.0;\n}\n\nfloat2 safeNormalize(float2 value, float2 fallback) {\n    float len = length(value);\n    if (len > 0.001) {\n        return value / len;\n    }\n    return fallback;\n}\n\nfloat2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {\n    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));\n    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {\n        float2 outside = max(cornerCoord, 0.0);\n        float outsideLength = length(outside);\n        if (outsideLength > 0.001) {\n            return sign(coord) * (outside / outsideLength);\n        }\n        float useX = step(cornerCoord.y, cornerCoord.x);\n        return float2(useX * safeSign(coord.x), (1.0 - useX) * safeSign(coord.y));\n    } else {\n        float gradX = step(cornerCoord.y, cornerCoord.x);\n        return sign(coord) * float2(gradX, 1.0 - gradX);\n    }\n}\n\nfloat circleMap(float x) {\n    return 1.0 - sqrt(1.0 - x * x);\n}\n\nhalf4 saturateColor(half4 color, float amount) {\n    half3 lin = toLinearSrgb(color.rgb);\n    float y = dot(lin, rgbToY);\n    half3 gray = half3(y);\n    half3 sat = fromLinearSrgb(mix(gray, lin, amount));\n    return half4(sat, color.a);\n}\n\nhalf4 main(float2 coord) {\n    float2 halfSize = size * 0.5;\n    float2 centeredCoord = (coord + offset) - halfSize;\n    float radius = radiusAt(centeredCoord, cornerRadii);\n    float sd = sdRoundedRect(centeredCoord, halfSize, radius);\n\n    if (-sd >= refractionHeight) {\n        half4 baseColor = content.eval(coord);\n        baseColor = saturateColor(baseColor, chromaMultiplier);\n        float3 target = (whitePoint > 0.0) ? float3(1.0) : float3(0.0);\n        baseColor.rgb = mix(baseColor.rgb, target, abs(whitePoint));\n        baseColor.rgb = (baseColor.rgb - 0.5) * (1.0 + contrast) + 0.5;\n        half3 tintedRGB = mix(baseColor.rgb, tintColor, tintAlpha);\n        return half4(tintedRGB, baseColor.a);\n    }\n\n    float originalSd = sd;\n    sd = min(sd, 0.0);\n    float d = circleMap(1.0 - -sd / refractionHeight) * refractionAmount;\n    float smoothRadius = max(radius * 1.5, 30.0);\n    float gradRadius = min(smoothRadius, min(halfSize.x, halfSize.y));\n    float2 shapeGrad = gradSdRoundedRect(centeredCoord, halfSize, gradRadius);\n    float2 depthGrad = safeNormalize(centeredCoord, shapeGrad);\n    float2 grad = safeNormalize(shapeGrad + depthEffect * depthGrad, shapeGrad);\n    float2 refractedCoord = coord + d * grad;\n    float dispersionIntensity = chromaticAberration * ((centeredCoord.x * centeredCoord.y) / (halfSize.x * halfSize.y));\n    float2 dispersedCoord = d * grad * dispersionIntensity;\n\n    half4 color = half4(0.0);\n    half4 red = content.eval(refractedCoord + dispersedCoord);\n    color.r += red.r / 3.5;\n    color.a += red.a / 7.0;\n    half4 orange = content.eval(refractedCoord + dispersedCoord * (2.0 / 3.0));\n    color.r += orange.r / 3.5;\n    color.g += orange.g / 7.0;\n    color.a += orange.a / 7.0;\n    half4 yellow = content.eval(refractedCoord + dispersedCoord * (1.0 / 3.0));\n    color.r += yellow.r / 3.5;\n    color.g += yellow.g / 3.5;\n    color.a += yellow.a / 7.0;\n    half4 green = content.eval(refractedCoord);\n    color.g += green.g / 3.5;\n    color.a += green.a / 7.0;\n    half4 cyan = content.eval(refractedCoord - dispersedCoord * (1.0 / 3.0));\n    color.g += cyan.g / 3.5;\n    color.b += cyan.b / 3.0;\n    color.a += cyan.a / 7.0;\n    half4 blue = content.eval(refractedCoord - dispersedCoord * (2.0 / 3.0));\n    color.b += blue.b / 3.0;\n    color.a += blue.a / 7.0;\n    half4 purple = content.eval(refractedCoord - dispersedCoord);\n    color.r += purple.r / 7.0;\n    color.b += purple.b / 3.0;\n    color.a += purple.a / 7.0;\n\n    color = saturateColor(color, chromaMultiplier);\n    float3 target = (whitePoint > 0.0) ? float3(1.0) : float3(0.0);\n    color.rgb = mix(color.rgb, target, abs(whitePoint));\n    color.rgb = (color.rgb - 0.5) * (1.0 + contrast) + 0.5;\n    half3 tintedRGB = mix(color.rgb, tintColor, tintAlpha);\n\n    // Reflected light on the curved rim. The highlight follows the SDF normal\n    // and a top-left light, so it wraps around corners instead of forming a border.\n    float edgeDepth = clamp(-originalSd / max(refractionHeight, 1.0), 0.0, 1.0);\n    float edge = 1.0 - edgeDepth;\n    float2 rimGrad = gradSdRoundedRect(centeredCoord, halfSize, gradRadius);\n    float3 lightNormal = normalize(float3(rimGrad, 0.62));\n    float3 lightDir = normalize(float3(-0.55, -0.72, 0.56));\n    float spec = pow(max(dot(lightNormal, lightDir), 0.0), 9.0);\n    tintedRGB += spec * edge * specStrength;\n\n    return half4(clamp(tintedRGB, 0.0, 1.0), color.a);\n}\n";

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final int[] location = new int[2];

    private Bitmap backdrop;
    private RuntimeShader shader;
    private boolean failed;
    private boolean effectDirty = true;

    private float radiusDp = 40f;
    private float blurDp = 0.01f;
    private float refractionHeightDp = 20f;
    private float refractionOffsetDp = 70f;
    private float dispersion = 0.5f;
    private float tintAlpha = 0.03f;
    private float specStrength = 0.85f;

    public LiquidGlassView(Context context) {
        super(context);
        setWillNotDraw(false);
        setClipToOutline(true);
    }

    public static boolean isSupported() {
        return Build.VERSION.SDK_INT >= 33;
    }

    public void setCornerRadiusDp(float radiusDp) {
        this.radiusDp = radiusDp;
        updateOutline();
        effectDirty = true;
        updateEffect();
    }

    public void setEffectParams(float blurDp, float refractionHeightDp, float refractionOffsetDp,
                                float dispersion, float tintAlpha) {
        this.blurDp = blurDp;
        this.refractionHeightDp = refractionHeightDp;
        this.refractionOffsetDp = refractionOffsetDp;
        this.dispersion = dispersion;
        this.tintAlpha = tintAlpha;
        effectDirty = true;
        updateEffect();
    }

    public void setBackdrop(Bitmap bitmap) {
        this.backdrop = bitmap;
        effectDirty = true;
        updateEffect();
        invalidate();
    }

    /** Replace only the background image; the lens shader stays compiled. Used for live frames. */
    public void setLiveBackdrop(Bitmap bitmap) {
        if (bitmap == null) {
            return;
        }
        this.backdrop = bitmap;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        updateOutline();
        effectDirty = true;
        updateEffect();
    }

    private void updateOutline() {
        final int w = getWidth();
        final int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        final float r = Math.min(dp(radiusDp), Math.min(w, h) * 0.5f);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, w, h, r);
            }
        });
        setClipToOutline(true);
        invalidateOutline();
    }

    private void updateEffect() {
        if (Build.VERSION.SDK_INT < 33) {
            return;
        }
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0 || backdrop == null) {
            return;
        }
        if (!effectDirty && shader != null) {
            return;
        }
        try {
            if (shader == null) {
                shader = new RuntimeShader(SHADER);
            }
            float minSide = Math.min(w, h);
            float radius = Math.min(dp(radiusDp), minSide * 0.5f);
            float refractionHeight = Math.max(dp(12f), Math.min(dp(refractionHeightDp), minSide * 0.45f));
            float refractionOffset = Math.max(dp(20f), Math.min(dp(refractionOffsetDp), minSide * 0.45f));
            shader.setFloatUniform("size", (float) w, (float) h);
            shader.setFloatUniform("offset", 0f, 0f);
            shader.setFloatUniform("cornerRadii", radius, radius, radius, radius);
            shader.setFloatUniform("refractionHeight", refractionHeight);
            shader.setFloatUniform("refractionAmount", -refractionOffset);
            shader.setFloatUniform("depthEffect", 0.3f);
            shader.setFloatUniform("chromaticAberration", dispersion);
            shader.setFloatUniform("contrast", 0f);
            shader.setFloatUniform("whitePoint", 0f);
            shader.setFloatUniform("chromaMultiplier", 1f);
            shader.setFloatUniform("tintColor", 1f, 1f, 1f);
            shader.setFloatUniform("tintAlpha", tintAlpha);
            shader.setFloatUniform("specStrength", specStrength);
            RenderEffect lens = RenderEffect.createRuntimeShaderEffect(shader, "content");
            float blurPx = dp(blurDp);
            if (blurPx > 0.3f) {
                RenderEffect blur = RenderEffect.createBlurEffect(blurPx, blurPx,
                        Shader.TileMode.CLAMP);
                setRenderEffect(RenderEffect.createChainEffect(lens, blur));
            } else {
                setRenderEffect(lens);
            }
            failed = false;
            effectDirty = false;
        } catch (Throwable t) {
            failed = true;
            Log.e(TAG, "liquid glass shader failed", t);
            setRenderEffect(null);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (failed || backdrop == null || backdrop.isRecycled()) {
            return;
        }
        getLocationOnScreen(location);
        // The live source is half-resolution; map any source to the full display so
        // the refracting shader always sees screen coordinates, not bitmap pixels.
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int screenH = getResources().getDisplayMetrics().heightPixels;
        RectF dst = new RectF(-location[0], -location[1],
                -location[0] + screenW, -location[1] + screenH);
        canvas.drawBitmap(backdrop, null, dst, paint);
    }

    private float dp(float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                getResources().getDisplayMetrics());
    }
}
