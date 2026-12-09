package com.selfcheck.pulse;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** One rounded bar split into each app's share, in the app's own colour. */
public class StackBar extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path clip = new Path();
    private int[] values = new int[0];
    private int[] colors = new int[0];

    public StackBar(Context c) { super(c); }

    public void setData(int[] values, int[] colors) {
        this.values = values;
        this.colors = colors;
        invalidate();
    }

    @Override protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), Ui.dp(getContext(), 12));
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), rad = h / 2;
        clip.reset();
        r.set(0, 0, w, h);
        clip.addRoundRect(r, rad, rad, Path.Direction.CW);
        c.save();
        c.clipPath(clip);
        p.setColor(Ui.SURFACE_2);
        c.drawRect(r, p);
        int total = 0;
        for (int v : values) total += v;
        if (total > 0) {
            float gap = Ui.dp(getContext(), 3), x = 0;
            int shown = 0;
            for (int v : values) if (v > 0) shown++;
            float usable = w - gap * Math.max(0, shown - 1);
            for (int i = 0; i < values.length; i++) {
                if (values[i] <= 0) continue;
                float seg = usable * values[i] / total;
                p.setColor(colors[i]);
                c.drawRect(x, 0, x + seg, h, p);
                x += seg + gap;
            }
        }
        c.restore();
    }
}
