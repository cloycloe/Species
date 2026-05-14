package com.example.species;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

public class PieChartView extends View {

    private float[] values = new float[0];
    private int[] colors = new int[0];
    private final Paint slicePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public PieChartView(Context context) {
        super(context);
        init();
    }

    public PieChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public PieChartView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        slicePaint.setStyle(Paint.Style.FILL);
    }

    public void setData(float[] values, int[] colors) {
        if (values == null || colors == null || values.length != colors.length) {
            this.values = new float[0];
            this.colors = new int[0];
        } else {
            this.values = values;
            this.colors = colors;
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        if (values.length == 0) {
            return;
        }

        float total = 0f;
        for (float v : values) {
            if (v > 0) {
                total += v;
            }
        }
        if (total <= 0f) {
            return;
        }

        float width = getWidth();
        float height = getHeight();
        float left = getPaddingLeft();
        float top = getPaddingTop();
        float right = width - getPaddingRight();
        float bottom = height - getPaddingBottom();

        float size = Math.min(right - left, bottom - top);
        float cx = left + (right - left) / 2f;
        float cy = top + (bottom - top) / 2f;
        float radius = size / 2f;

        RectF oval = new RectF(cx - radius, cy - radius, cx + radius, cy + radius);

        float startAngle = -90f;
        for (int i = 0; i < values.length; i++) {
            float v = Math.max(0, values[i]);
            if (v == 0f) {
                continue;
            }
            float sweepAngle = (v / total) * 360f;
            slicePaint.setColor(colors[i]);
            canvas.drawArc(oval, startAngle, sweepAngle, true, slicePaint);
            startAngle += sweepAngle;
        }
    }
}

