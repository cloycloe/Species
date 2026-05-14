package com.example.species;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

public class BarChartView extends View {

    private float[] values = new float[0];
    private int[] colors = new int[0];
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint axisPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public BarChartView(Context context) {
        super(context);
        init();
    }

    public BarChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public BarChartView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        axisPaint.setColor(0xFFCCCCCC);
        axisPaint.setStrokeWidth(2f);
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

        float width = getWidth();
        float height = getHeight();

        float leftPadding = getPaddingLeft();
        float rightPadding = getPaddingRight();
        float topPadding = getPaddingTop();
        float bottomPadding = getPaddingBottom() + 20f;

        float usableWidth = width - leftPadding - rightPadding;
        float usableHeight = height - topPadding - bottomPadding;

        int count = values.length;
        float barWidth = usableWidth / (count * 1.5f);
        float gap = barWidth / 2f;

        // Draw base axis
        float baseY = topPadding + usableHeight;
        canvas.drawLine(leftPadding, baseY, leftPadding + usableWidth, baseY, axisPaint);

        for (int i = 0; i < count; i++) {
            float v = Math.max(0, Math.min(100, values[i]));
            float barHeight = (v / 100f) * usableHeight;

            float left = leftPadding + i * (barWidth + gap);
            float right = left + barWidth;
            float top = baseY - barHeight;

            barPaint.setColor(colors[i]);
            RectF rect = new RectF(left, top, right, baseY);
            canvas.drawRoundRect(rect, 16f, 16f, barPaint);
        }
    }
}

