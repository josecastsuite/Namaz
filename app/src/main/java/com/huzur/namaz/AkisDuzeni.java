package com.huzur.namaz;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;

/** Cocuklari yan yana dizer, sigmayan bir alt satira gecer (zikir dugmeleri icin). */
public class AkisDuzeni extends ViewGroup {

    private final int bosluk;

    public AkisDuzeni(Context c, AttributeSet a) {
        super(c, a);
        bosluk = (int) (8 * c.getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int genislik = MeasureSpec.getSize(wSpec) - getPaddingLeft() - getPaddingRight();
        int x = 0, y = 0, satirYuk = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View c = getChildAt(i);
            if (c.getVisibility() == GONE) continue;
            LayoutParams lp = c.getLayoutParams();
            int cw = lp.width >= 0
                    ? MeasureSpec.makeMeasureSpec(Math.min(lp.width, genislik), MeasureSpec.EXACTLY)
                    : MeasureSpec.makeMeasureSpec(genislik, MeasureSpec.AT_MOST);
            int ch = lp.height >= 0
                    ? MeasureSpec.makeMeasureSpec(lp.height, MeasureSpec.EXACTLY)
                    : MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
            c.measure(cw, ch);
            int w = c.getMeasuredWidth();
            if (x > 0 && x + w > genislik) {
                x = 0;
                y += satirYuk + bosluk;
                satirYuk = 0;
            }
            x += w + bosluk;
            satirYuk = Math.max(satirYuk, c.getMeasuredHeight());
        }
        int yukseklik = y + satirYuk + getPaddingTop() + getPaddingBottom();
        setMeasuredDimension(MeasureSpec.getSize(wSpec), resolveSize(yukseklik, hSpec));
    }

    @Override
    protected void onLayout(boolean degisti, int l, int t, int r, int b) {
        int genislik = r - l - getPaddingLeft() - getPaddingRight();
        int x = 0, y = 0, satirYuk = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View c = getChildAt(i);
            if (c.getVisibility() == GONE) continue;
            int w = c.getMeasuredWidth(), h = c.getMeasuredHeight();
            if (x > 0 && x + w > genislik) {
                x = 0;
                y += satirYuk + bosluk;
                satirYuk = 0;
            }
            int sol = getPaddingLeft() + x, ust = getPaddingTop() + y;
            c.layout(sol, ust, sol + w, ust + h);
            x += w + bosluk;
            satirYuk = Math.max(satirYuk, h);
        }
    }
}
