package com.huzur.namaz;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/** Dokundukca sayan yuvarlak zikirmatik: altin halka hedefe ilerlemeyi gosterir. */
public class ZikirHalkasi extends View {

    private static final int YESIL = Color.parseColor("#1A3A2F");
    private static final int ALTIN = Color.parseColor("#C9A86A");
    private static final int BEJ = Color.parseColor("#EDE8DE");
    private static final int GRI = Color.parseColor("#6B7A70");
    private static final int GRI_ACIK = Color.parseColor("#8A9A90");

    private final Paint disk = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iz = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint yay = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sayiYazi = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint adYazi = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ipucu = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF kutu = new RectF();

    private int sayi = 0;
    private int hedef = 33;
    private String ad = null;   // null: henuz zikir yok

    private float cx, cy, r;
    private float basX, basY;
    private boolean gecerli;

    public ZikirHalkasi(Context c, AttributeSet a) {
        super(c, a);
        setLayerType(LAYER_TYPE_SOFTWARE, null); // golge icin
        disk.setColor(Color.WHITE);
        iz.setStyle(Paint.Style.STROKE);
        iz.setColor(BEJ);
        yay.setStyle(Paint.Style.STROKE);
        yay.setColor(ALTIN);
        yay.setStrokeCap(Paint.Cap.ROUND);
        sayiYazi.setColor(YESIL);
        sayiYazi.setTextAlign(Paint.Align.CENTER);
        sayiYazi.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        adYazi.setColor(GRI);
        adYazi.setTextAlign(Paint.Align.CENTER);
        adYazi.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        ipucu.setColor(GRI_ACIK);
        ipucu.setTextAlign(Paint.Align.CENTER);
        setClickable(true);
    }

    void ayarla(int sayi, int hedef, String ad) {
        this.sayi = sayi;
        this.hedef = hedef;
        this.ad = ad;
        invalidate();
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        int ekranYuk = getResources().getDisplayMetrics().heightPixels;
        int h = (int) Math.min(w * 0.92f, ekranYuk * 0.46f);
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        cx = w / 2f;
        cy = h / 2f;
        float d = getResources().getDisplayMetrics().density;
        r = Math.min(w, h) / 2f - 10 * d; // golgeye pay
        float kalinlik = Math.max(8 * d, r * 0.085f);
        iz.setStrokeWidth(kalinlik);
        yay.setStrokeWidth(kalinlik);
        disk.setShadowLayer(14 * d, 0, 5 * d, Color.argb(30, 26, 58, 47));
        adYazi.setTextSize(Math.max(13 * d, r * 0.12f));
        ipucu.setTextSize(Math.max(11 * d, r * 0.085f));
    }

    @Override
    protected void onDraw(Canvas c) {
        if (r <= 0) return;
        c.drawCircle(cx, cy, r, disk);

        float halka = r - iz.getStrokeWidth() / 2f - r * 0.06f;
        kutu.set(cx - halka, cy - halka, cx + halka, cy + halka);
        c.drawCircle(cx, cy, halka, iz);

        if (ad == null) {
            // Bos durum: zikir eklemeye davet
            sayiYazi.setTextSize(r * 0.42f);
            Paint.FontMetrics fm = sayiYazi.getFontMetrics();
            float taban = cy - (fm.ascent + fm.descent) / 2f - r * 0.12f;
            sayiYazi.setColor(ALTIN);
            c.drawText("+", cx, taban, sayiYazi);
            sayiYazi.setColor(YESIL);
            c.drawText("Zikir ekleyin", cx, taban + r * 0.26f, adYazi);
            c.drawText("Dokunarak başlayın", cx, taban + r * 0.40f, ipucu);
            return;
        }

        int h = hedef > 0 ? hedef : 33;
        float aci = (sayi % h) * 360f / h;
        if (aci > 0) c.drawArc(kutu, -90, aci, false, yay);

        // Sayi: genislige sigacak sekilde boyutlanir
        String s = String.valueOf(sayi);
        float boy = r * 0.52f;
        sayiYazi.setTextSize(boy);
        float sigacak = halka * 1.35f;
        float gen = sayiYazi.measureText(s);
        if (gen > sigacak) sayiYazi.setTextSize(boy * sigacak / gen);
        Paint.FontMetrics fm = sayiYazi.getFontMetrics();
        float sayiTaban = cy - (fm.ascent + fm.descent) / 2f - r * 0.06f;
        c.drawText(s, cx, sayiTaban, sayiYazi);

        String gorunen = ad;
        float adSinir = halka * 1.6f;
        while (adYazi.measureText(gorunen) > adSinir && gorunen.length() > 4) {
            gorunen = gorunen.substring(0, gorunen.length() - 2) + "…";
            gorunen = gorunen.replace("……", "…");
        }
        c.drawText(gorunen, cx, sayiTaban + r * 0.24f, adYazi);
        c.drawText(sayi % h + " / " + h, cx, sayiTaban + r * 0.38f, ipucu);
    }

    private boolean icinde(MotionEvent e) {
        float dx = e.getX() - cx, dy = e.getY() - cy;
        return dx * dx + dy * dy <= r * r;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (!icinde(e)) return false;
                basX = e.getX();
                basY = e.getY();
                gecerli = true;
                animate().scaleX(0.97f).scaleY(0.97f).setDuration(70).start();
                return true;
            case MotionEvent.ACTION_MOVE:
                // Parmak kaydirilirsa (sayfa degistirme) sayma
                float kay = 24 * getResources().getDisplayMetrics().density;
                if (Math.abs(e.getX() - basX) > kay || Math.abs(e.getY() - basY) > kay) gecerli = false;
                return true;
            case MotionEvent.ACTION_UP:
                animate().scaleX(1f).scaleY(1f).setDuration(110).start();
                if (gecerli && icinde(e)) performClick();
                return true;
            case MotionEvent.ACTION_CANCEL:
                animate().scaleX(1f).scaleY(1f).setDuration(110).start();
                return true;
            default:
                return true;
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }
}
