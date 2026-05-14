package com.example.species;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ViewParent;
import android.widget.FrameLayout;

/**
 * Wraps an embedded {@link com.google.android.gms.maps.MapView} so {@link androidx.core.widget.NestedScrollView}
 * does not steal drag gestures — the map stays pannable while still allowing the page to scroll outside the map.
 */
public class MapNestedScrollDisallowFrameLayout extends FrameLayout {

    public MapNestedScrollDisallowFrameLayout(Context context) {
        super(context);
    }

    public MapNestedScrollDisallowFrameLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public MapNestedScrollDisallowFrameLayout(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
            ViewParent p = getParent();
            while (p != null) {
                p.requestDisallowInterceptTouchEvent(true);
                p = p.getParent();
            }
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            ViewParent p = getParent();
            while (p != null) {
                p.requestDisallowInterceptTouchEvent(false);
                p = p.getParent();
            }
        }
        return super.dispatchTouchEvent(ev);
    }
}
