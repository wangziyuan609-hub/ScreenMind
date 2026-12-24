package com.screenmind.app;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;

/**
 * FrameLayout whose lens background child is laid out to the final content size.
 * The lens child is measured at zero height so it never inflates a WRAP_CONTENT card,
 * then stretched in onLayout; this keeps glass cards wrap-content friendly.
 */
public class GlassFrameLayout extends FrameLayout {
    private View lensBackground;

    public GlassFrameLayout(Context context) {
        super(context);
    }

    public void setLensBackground(View view) {
        if (lensBackground != null) {
            removeView(lensBackground);
        }
        lensBackground = view;
        view.setLayoutParams(new LayoutParams(LayoutParams.MATCH_PARENT, 0));
        addView(view, 0);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (lensBackground != null) {
            lensBackground.layout(0, 0, getWidth(), getHeight());
        }
    }
}
