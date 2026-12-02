package com.selfcheck.pulse;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/** Lays chips out in rows, wrapping to the next line when full. */
public class FlowLayout extends ViewGroup {
    private final int gap;

    public FlowLayout(Context c, int gapPx) {
        super(c);
        gap = gapPx;
    }

    @Override protected void onMeasure(int wSpec, int hSpec) {
        int maxW = MeasureSpec.getSize(wSpec) - getPaddingLeft() - getPaddingRight();
        int x = 0, y = 0, rowH = 0, widest = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View ch = getChildAt(i);
            if (ch.getVisibility() == GONE) continue;
            ch.measure(MeasureSpec.makeMeasureSpec(maxW, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            if (x > 0 && x + ch.getMeasuredWidth() > maxW) {
                x = 0;
                y += rowH + gap;
                rowH = 0;
            }
            x += ch.getMeasuredWidth() + gap;
            widest = Math.max(widest, x - gap);
            rowH = Math.max(rowH, ch.getMeasuredHeight());
        }
        int h = y + rowH + getPaddingTop() + getPaddingBottom();
        int w = MeasureSpec.getMode(wSpec) == MeasureSpec.EXACTLY ? MeasureSpec.getSize(wSpec) : widest + getPaddingLeft() + getPaddingRight();
        setMeasuredDimension(w, resolveSize(h, hSpec));
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int maxW = r - l - getPaddingLeft() - getPaddingRight();
        int x = 0, y = 0, rowH = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View ch = getChildAt(i);
            if (ch.getVisibility() == GONE) continue;
            int w = ch.getMeasuredWidth(), h = ch.getMeasuredHeight();
            if (x > 0 && x + w > maxW) {
                x = 0;
                y += rowH + gap;
                rowH = 0;
            }
            ch.layout(getPaddingLeft() + x, getPaddingTop() + y, getPaddingLeft() + x + w, getPaddingTop() + y + h);
            x += w + gap;
            rowH = Math.max(rowH, h);
        }
    }
}
