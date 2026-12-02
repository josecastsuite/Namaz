package com.huzur.namaz;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.GestureDetector;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private static final String[] VAKIT_ADI = {"İmsak", "Güneş", "Öğle", "İkindi", "Akşam", "Yatsı"};
    private static final String[] VAKIT_IKON = {"🌅", "☀️", "🌞", "🌤️", "🌇", "🌙"};
    private static final Locale TR = new Locale("tr", "TR");

    // Varsayilan konum: Corum
    private static final double VARSAYILAN_LAT = 40.5506;
    private static final double VARSAYILAN_LON = 34.9556;

    private final Handler ana = new Handler(Looper.getMainLooper());
    private final ExecutorService arka = Executors.newSingleThreadExecutor();

    private SharedPreferences prefs;
    private Vakitler vakitler;

    // Vakitler sayfasi
    private TextView sehir, konumAlt, miladi, gun, hicri, siradakiAd, geriSayim, siradakiSaat;
    private ProgressBar ilerleme;
    private LinearLayout liste;
    private View sayfaVakit, sayfaZikir, sekmeVakit, sekmeZikir;
    private final View[] satirlar = new View[6];

    // Zikir sayfasi
    private ZikirHalkasi halka;
    private TextView bugunToplam;
    private LinearLayout zikirler, hedefler;
    private int sayi, hedef, toplam;
    private String zikirAd;
    private Vibrator titresim;

    private String cizilenGun = "";
    private int cizilenSiradaki = -2;
    private boolean zikirSayfasi = false;

    private LocationManager konumYoneticisi;
    private LocationListener konumDinleyici;
    private GestureDetector kaydirma;

    // ------------------------------------------------------------------ yasam dongusu

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        prefs = getSharedPreferences("namaz", MODE_PRIVATE);
        vakitler = new Vakitler(prefs);
        titresim = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        konumYoneticisi = (LocationManager) getSystemService(Context.LOCATION_SERVICE);

        baglaVakitSayfasi();
        baglaZikirSayfasi();
        baglaSekmeler();

        if (!prefs.contains("lat")) {
            konumAlt.setText("Çorum • Varsayılan");
        } else {
            sehir.setText("📍 " + prefs.getString("sehir", "Konumunuz"));
            konumAlt.setText("Son bilinen konum");
        }
        sayfaGoster(false);

        if (!konumIzniVar()) {
            requestPermissions(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        cizilenGun = "";          // gun degismis olabilir: her seyi yeniden ciz
        cizilenSiradaki = -2;
        zikirYukle();
        tik.run();
        verileriGuncelle(kayitliLat(), kayitliLon());
        if (konumIzniVar()) konumAl();
    }

    @Override
    protected void onStop() {
        super.onStop();
        ana.removeCallbacks(tik);
        konumDinlemeyiBirak();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        arka.shutdown();
    }

    /** Arka planda calistir (ekran kapandiktan sonra gelen istekleri yok say). */
    private void arkada(Runnable r) {
        try {
            if (!arka.isShutdown()) arka.execute(r);
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onRequestPermissionsResult(int kod, String[] izinler, int[] sonuc) {
        super.onRequestPermissionsResult(kod, izinler, sonuc);
        if (konumIzniVar()) {
            konumAl();
        } else if (!prefs.contains("lat")) {
            konumAlt.setText("Konum izni yok • Çorum varsayılan");
        }
    }

    @Override
    public void onBackPressed() {
        if (zikirSayfasi) sayfaGoster(false);
        else super.onBackPressed();
    }

    // ------------------------------------------------------------------ sekmeler

    private void baglaSekmeler() {
        sekmeVakit = findViewById(R.id.sekmeVakit);
        sekmeZikir = findViewById(R.id.sekmeZikir);
        sayfaVakit = findViewById(R.id.sayfaVakit);
        sayfaZikir = findViewById(R.id.sayfaZikir);
        sekmeVakit.setOnClickListener(v -> sayfaGoster(false));
        sekmeZikir.setOnClickListener(v -> sayfaGoster(true));

        final float esik = 70 * getResources().getDisplayMetrics().density;
        kaydirma = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                if (e1 == null || e2 == null) return false;
                float dx = e2.getX() - e1.getX(), dy = e2.getY() - e1.getY();
                if (Math.abs(dx) < esik || Math.abs(dx) < Math.abs(dy) * 1.5f) return false;
                sayfaGoster(dx < 0);
                return true;
            }
        });
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        if (kaydirma != null) kaydirma.onTouchEvent(e);
        return super.dispatchTouchEvent(e);
    }

    private void sayfaGoster(boolean zikir) {
        zikirSayfasi = zikir;
        sayfaVakit.setVisibility(zikir ? View.GONE : View.VISIBLE);
        sayfaZikir.setVisibility(zikir ? View.VISIBLE : View.GONE);
        sekmeVakit.setSelected(!zikir);
        sekmeZikir.setSelected(zikir);
        sekmeVakit.setElevation(zikir ? 0 : dp(2));
        sekmeZikir.setElevation(zikir ? dp(2) : 0);
    }

    // ------------------------------------------------------------------ vakitler

    private void baglaVakitSayfasi() {
        sehir = findViewById(R.id.sehir);
        konumAlt = findViewById(R.id.konumAlt);
        miladi = findViewById(R.id.miladi);
        gun = findViewById(R.id.gun);
        hicri = findViewById(R.id.hicri);
        siradakiAd = findViewById(R.id.siradakiAd);
        geriSayim = findViewById(R.id.geriSayim);
        siradakiSaat = findViewById(R.id.siradakiSaat);
        ilerleme = findViewById(R.id.ilerleme);
        liste = findViewById(R.id.liste);

        LayoutInflater li = LayoutInflater.from(this);
        for (int i = 0; i < 6; i++) {
            View s = li.inflate(R.layout.satir_vakit, liste, false);
            ((TextView) s.findViewById(R.id.ikon)).setText(VAKIT_IKON[i]);
            ((TextView) s.findViewById(R.id.ad)).setText(VAKIT_ADI[i]);
            ((TextView) s.findViewById(R.id.saat)).setText("--:--");
            liste.addView(s);
            satirlar[i] = s;
        }
    }

    /** Her saniye: geri sayim, ilerleme cubugu ve gerekirse gun/liste yenilenir. */
    private final Runnable tik = new Runnable() {
        @Override
        public void run() {
            guncelle();
            long simdi = System.currentTimeMillis();
            ana.postDelayed(this, 1000 - (simdi % 1000) + 5);
        }
    };

    private void guncelle() {
        long simdi = System.currentTimeMillis();
        Calendar bugun = Calendar.getInstance();
        Vakitler.Gun b = vakitler.gun(bugun);

        String gunKimligi = bugun.get(Calendar.YEAR) + "-" + bugun.get(Calendar.DAY_OF_YEAR) + "-" + (b != null);
        if (!gunKimligi.equals(cizilenGun)) {
            cizilenGun = gunKimligi;
            cizilenSiradaki = -2;
            miladi.setText(new SimpleDateFormat("d MMMM yyyy", TR).format(bugun.getTime()));
            gun.setText(new SimpleDateFormat("EEEE", TR).format(bugun.getTime()));
            hicri.setText(b != null ? b.hicri : "");
            for (int i = 0; i < 6; i++) {
                ((TextView) satirlar[i].findViewById(R.id.saat)).setText(b != null ? b.saat[i] : "--:--");
            }
        }

        if (b == null) {
            siradakiAd.setText("Vakitler yok");
            geriSayim.setText("--:--:--");
            siradakiSaat.setText("Vakitleri almak için internete bağlanın");
            ilerleme.setProgress(0);
            satirlariIsaretle(-1);
            return;
        }

        // Siradaki vakti bul
        int sira = -1;
        long sonraki = 0, onceki;
        for (int i = 0; i < 6; i++) {
            long z = b.zaman(bugun, i);
            if (z > simdi) {
                sira = i;
                sonraki = z;
                break;
            }
        }
        if (sira == -1) {
            // Yatsidan sonra: yarinin imsaki
            Calendar yarin = (Calendar) bugun.clone();
            yarin.add(Calendar.DAY_OF_YEAR, 1);
            Vakitler.Gun y = vakitler.gun(yarin);
            sira = 0;
            sonraki = y != null ? y.zaman(yarin, 0) : b.zaman(bugun, 0) + 86400000L;
            onceki = b.zaman(bugun, 5);
        } else if (sira == 0) {
            // Imsaktan once: dunun yatsisi
            Calendar dun = (Calendar) bugun.clone();
            dun.add(Calendar.DAY_OF_YEAR, -1);
            Vakitler.Gun d = vakitler.gun(dun);
            onceki = d != null ? d.zaman(dun, 5) : b.zaman(bugun, 5) - 86400000L;
        } else {
            onceki = b.zaman(bugun, sira - 1);
        }

        long kalanSn = (sonraki - simdi + 999) / 1000;
        long sa = kalanSn / 3600, dk = (kalanSn % 3600) / 60, sn = kalanSn % 60;
        geriSayim.setText(String.format(Locale.US, "%02d:%02d:%02d", sa, dk, sn));

        long aralik = sonraki - onceki;
        int oran = aralik > 0 ? (int) Math.max(0, Math.min(1000, (simdi - onceki) * 1000 / aralik)) : 0;
        ilerleme.setProgress(oran);

        if (sira != cizilenSiradaki) {
            cizilenSiradaki = sira;
            siradakiAd.setText(VAKIT_ADI[sira]);
            siradakiSaat.setText(VAKIT_ADI[sira] + " vaktine kaldı • Saat " + b.saat[sira]);
            satirlariIsaretle(sira);
        }
    }

    private void satirlariIsaretle(int aktif) {
        for (int i = 0; i < 6; i++) {
            boolean a = i == aktif;
            satirlar[i].setBackgroundResource(a ? R.drawable.bg_kart_aktif : R.drawable.bg_kart);
            satirlar[i].findViewById(R.id.ikon).setBackgroundResource(a ? R.drawable.bg_ikon_aktif : R.drawable.bg_ikon);
        }
    }

    /** Konum icin vakitler kayitli degilse arka planda indirir, sonra ekrani yeniler. */
    private void verileriGuncelle(final double lat, final double lon) {
        arkada(() -> {
            final boolean yeni = vakitler.gerekirseIndir(lat, lon);
            if (yeni) ana.post(() -> {
                cizilenGun = "";
                cizilenSiradaki = -2;
                guncelle();
            });
        });
    }

    // ------------------------------------------------------------------ konum

    private boolean konumIzniVar() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private double kayitliLat() {
        return Double.longBitsToDouble(prefs.getLong("lat", Double.doubleToRawLongBits(VARSAYILAN_LAT)));
    }

    private double kayitliLon() {
        return Double.longBitsToDouble(prefs.getLong("lon", Double.doubleToRawLongBits(VARSAYILAN_LON)));
    }

    @SuppressWarnings("MissingPermission")
    private void konumAl() {
        if (konumYoneticisi == null) return;
        try {
            // 1) Telefonun bildigi son konum (aninda)
            Location enIyi = null;
            for (String p : konumYoneticisi.getProviders(true)) {
                Location l = konumYoneticisi.getLastKnownLocation(p);
                if (l != null && (enIyi == null || l.getTime() > enIyi.getTime())) enIyi = l;
            }
            if (enIyi != null) konumGeldi(enIyi);

            // 2) Taze konum (bir kez)
            String saglayici = null;
            if (konumYoneticisi.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                saglayici = LocationManager.NETWORK_PROVIDER;
            } else if (konumYoneticisi.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                saglayici = LocationManager.GPS_PROVIDER;
            }
            if (saglayici == null) {
                if (enIyi == null && !prefs.contains("lat")) konumAlt.setText("Konum kapalı • Çorum varsayılan");
                return;
            }
            konumDinlemeyiBirak();
            konumDinleyici = new LocationListener() {
                @Override
                public void onLocationChanged(Location l) {
                    konumDinlemeyiBirak();
                    konumGeldi(l);
                }

                @Override
                public void onStatusChanged(String p, int s, Bundle b) {
                }

                @Override
                public void onProviderEnabled(String p) {
                }

                @Override
                public void onProviderDisabled(String p) {
                }
            };
            konumYoneticisi.requestLocationUpdates(saglayici, 0, 0, konumDinleyici, Looper.getMainLooper());
            ana.postDelayed(this::konumDinlemeyiBirak, 30000);
        } catch (Exception ignored) {
            // izin geri alinmis olabilir: kayitli konumla devam
        }
    }

    private void konumDinlemeyiBirak() {
        if (konumDinleyici != null && konumYoneticisi != null) {
            try {
                konumYoneticisi.removeUpdates(konumDinleyici);
            } catch (Exception ignored) {
            }
        }
        konumDinleyici = null;
    }

    private void konumGeldi(Location l) {
        final double lat = l.getLatitude(), lon = l.getLongitude();
        // Sehir adi en son hangi noktada bulunduysa ona yakinsak tekrar sorma
        final boolean ayniYer = prefs.contains("sehir")
                && Math.abs(prefs.getFloat("sehirLat", 999f) - lat) < 0.02
                && Math.abs(prefs.getFloat("sehirLon", 999f) - lon) < 0.02;
        prefs.edit()
                .putLong("lat", Double.doubleToRawLongBits(lat))
                .putLong("lon", Double.doubleToRawLongBits(lon))
                .apply();
        konumAlt.setText("Telefondan otomatik alındı");
        verileriGuncelle(lat, lon);
        if (ayniYer) return;

        arkada(() -> {
            final String ad = sehirAdi(lat, lon);
            if (ad == null) return;
            prefs.edit().putString("sehir", ad)
                    .putFloat("sehirLat", (float) lat).putFloat("sehirLon", (float) lon).apply();
            ana.post(() -> sehir.setText("📍 " + ad));
        });
    }

    /** Koordinattan il/ilce adi. Once telefonun kendi servisi, olmazsa internet. */
    @SuppressWarnings("deprecation")
    private String sehirAdi(double lat, double lon) {
        try {
            if (Geocoder.isPresent()) {
                List<Address> a = new Geocoder(this, TR).getFromLocation(lat, lon, 1);
                if (a != null && !a.isEmpty()) {
                    Address x = a.get(0);
                    String ilce = x.getSubAdminArea(), il = x.getAdminArea();
                    if (ilce != null && !ilce.isEmpty() && !ilce.contains("Merkez")) return ilce;
                    if (il != null && !il.isEmpty()) return il;
                    if (x.getLocality() != null) return x.getLocality();
                }
            }
        } catch (Exception ignored) {
        }
        try {
            JSONObject j = new JSONObject(Vakitler.getir(String.format(Locale.US,
                    "https://api.bigdatacloud.net/data/reverse-geocode-client?latitude=%.5f&longitude=%.5f&localityLanguage=tr",
                    lat, lon)));
            String s = j.optString("city", "");
            if (s.isEmpty()) s = j.optString("locality", "");
            if (s.isEmpty()) s = j.optString("principalSubdivision", "");
            if (!s.isEmpty()) return s;
        } catch (Exception ignored) {
        }
        return null;
    }

    // ------------------------------------------------------------------ zikir

    private void baglaZikirSayfasi() {
        halka = findViewById(R.id.halka);
        bugunToplam = findViewById(R.id.bugunToplam);
        zikirler = findViewById(R.id.zikirler);
        hedefler = findViewById(R.id.hedefler);

        halka.setOnClickListener(v -> say());
        for (int i = 0; i < zikirler.getChildCount(); i++) {
            final View c = zikirler.getChildAt(i);
            c.setOnClickListener(v -> {
                zikirAd = (String) c.getTag();
                prefs.edit().putString("zikirAd", zikirAd).apply();
                zikirCiz();
            });
        }
        for (int i = 0; i < hedefler.getChildCount(); i++) {
            final View c = hedefler.getChildAt(i);
            c.setOnClickListener(v -> {
                hedef = Integer.parseInt((String) c.getTag());
                prefs.edit().putInt("hedef", hedef).apply();
                zikirCiz();
            });
        }
        findViewById(R.id.sifirla).setOnClickListener(v ->
                new AlertDialog.Builder(this, android.R.style.Theme_Material_Light_Dialog_Alert)
                        .setMessage("Sayaç sıfırlansın mı?")
                        .setPositiveButton("Sıfırla", (d, w) -> {
                            sayi = 0;
                            prefs.edit().putInt("zikirSayi", 0).apply();
                            zikirCiz();
                        })
                        .setNegativeButton("Vazgeç", null)
                        .show());
    }

    private String bugunKodu() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new java.util.Date());
    }

    private void zikirYukle() {
        sayi = prefs.getInt("zikirSayi", 0);
        hedef = prefs.getInt("hedef", 33);
        zikirAd = prefs.getString("zikirAd", "Sübhanallah");
        toplam = bugunKodu().equals(prefs.getString("toplamGun", "")) ? prefs.getInt("toplam", 0) : 0;
        zikirCiz();
    }

    private void say() {
        sayi++;
        String g = bugunKodu();
        if (!g.equals(prefs.getString("toplamGun", ""))) toplam = 0; // yeni gun
        toplam++;
        prefs.edit().putInt("zikirSayi", sayi).putInt("toplam", toplam).putString("toplamGun", g).apply();
        zikirCiz();
        titret();
    }

    private void zikirCiz() {
        halka.ayarla(sayi, hedef, zikirAd);
        bugunToplam.setText("Bugün toplam: " + toplam);
        for (int i = 0; i < zikirler.getChildCount(); i++) {
            View c = zikirler.getChildAt(i);
            c.setSelected(c.getTag().equals(zikirAd));
        }
        for (int i = 0; i < hedefler.getChildCount(); i++) {
            View c = hedefler.getChildAt(i);
            c.setSelected(c.getTag().equals(String.valueOf(hedef)));
        }
    }

    @SuppressWarnings("deprecation")
    private void titret() {
        if (titresim == null || !titresim.hasVibrator()) return;
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                titresim.vibrate(VibrationEffect.createOneShot(15, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                titresim.vibrate(15);
            }
        } catch (Exception ignored) {
        }
    }

    // ------------------------------------------------------------------ yardimci

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}
