package com.huzur.namaz;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/**
 * Kullanicinin kendi zikirleri (ad, hedef, kendi sayaci) ve gun gun kayitlar.
 * Hepsi telefonda saklanir.
 */
final class Zikirler {

    static final class Zikir {
        long id;
        String ad;
        int hedef;
        int sayi;
    }

    /** Bir gunun kaydi: hangi zikirden kac tane. */
    static final class GunKaydi {
        String gun;                 // yyyy-MM-dd
        final List<String> adlar = new ArrayList<>();
        final List<Integer> adetler = new ArrayList<>();
        int toplam;
    }

    private static final int SAKLANAN_GUN = 365;

    private final SharedPreferences prefs;
    final List<Zikir> liste = new ArrayList<>();
    long seciliId = -1;
    private JSONObject gunluk;   // {"2026-12-02": {"Salavat": 100, ...}, ...}

    Zikirler(SharedPreferences prefs) {
        this.prefs = prefs;
        yukle();
    }

    static String bugun() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    // ------------------------------------------------------------------ okuma / yazma

    private void yukle() {
        liste.clear();
        if (!prefs.contains("zikirler")) eskiVeriyiTasi();
        try {
            JSONArray a = new JSONArray(prefs.getString("zikirler", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Zikir z = new Zikir();
                z.id = o.getLong("id");
                z.ad = o.getString("ad");
                z.hedef = Math.max(1, o.optInt("hedef", 33));
                z.sayi = Math.max(0, o.optInt("sayi", 0));
                liste.add(z);
            }
        } catch (Exception ignored) {
        }
        try {
            gunluk = new JSONObject(prefs.getString("gunluk", "{}"));
        } catch (Exception e) {
            gunluk = new JSONObject();
        }
        seciliId = prefs.getLong("seciliId", -1);
        if (secili() == null) seciliId = liste.isEmpty() ? -1 : liste.get(0).id;
    }

    /** Ilk surumdeki tek sayaci kaybetmemek icin yeni yapiya tasir. */
    private void eskiVeriyiTasi() {
        try {
            JSONArray a = new JSONArray();
            JSONObject g = new JSONObject();
            int eskiSayi = prefs.getInt("zikirSayi", 0);
            String eskiAd = prefs.getString("zikirAd", "Sübhanallah");
            if (eskiSayi > 0) {
                JSONObject o = new JSONObject();
                o.put("id", 1);
                o.put("ad", eskiAd);
                o.put("hedef", prefs.getInt("hedef", 33));
                o.put("sayi", eskiSayi);
                a.put(o);
                int bugunku = bugun().equals(prefs.getString("toplamGun", "")) ? prefs.getInt("toplam", 0) : 0;
                if (bugunku > 0) g.put(bugun(), new JSONObject().put(eskiAd, bugunku));
            }
            prefs.edit()
                    .putString("zikirler", a.toString())
                    .putString("gunluk", g.toString())
                    .putLong("seciliId", eskiSayi > 0 ? 1 : -1)
                    .remove("zikirSayi").remove("zikirAd").remove("hedef")
                    .remove("toplam").remove("toplamGun")
                    .apply();
        } catch (Exception ignored) {
        }
    }

    private void kaydet() {
        try {
            JSONArray a = new JSONArray();
            for (Zikir z : liste) {
                JSONObject o = new JSONObject();
                o.put("id", z.id);
                o.put("ad", z.ad);
                o.put("hedef", z.hedef);
                o.put("sayi", z.sayi);
                a.put(o);
            }
            prefs.edit()
                    .putString("zikirler", a.toString())
                    .putString("gunluk", gunluk.toString())
                    .putLong("seciliId", seciliId)
                    .apply();
        } catch (Exception ignored) {
        }
    }

    // ------------------------------------------------------------------ zikir islemleri

    Zikir secili() {
        for (Zikir z : liste) if (z.id == seciliId) return z;
        return null;
    }

    void sec(long id) {
        seciliId = id;
        kaydet();
    }

    Zikir ekle(String ad, int hedef) {
        Zikir z = new Zikir();
        z.id = System.currentTimeMillis();
        z.ad = ad;
        z.hedef = Math.max(1, hedef);
        liste.add(z);
        seciliId = z.id;
        kaydet();
        return z;
    }

    void duzenle(Zikir z, String ad, int hedef) {
        z.ad = ad;
        z.hedef = Math.max(1, hedef);
        kaydet();
    }

    void sil(Zikir z) {
        int i = liste.indexOf(z);
        liste.remove(z);
        if (z.id == seciliId) {
            seciliId = liste.isEmpty() ? -1 : liste.get(Math.max(0, Math.min(i, liste.size()) - 1)).id;
        }
        kaydet();
    }

    void hedefDegistir(int hedef) {
        Zikir z = secili();
        if (z == null) return;
        z.hedef = Math.max(1, hedef);
        kaydet();
    }

    void sifirla() {
        Zikir z = secili();
        if (z == null) return;
        z.sayi = 0;
        kaydet();
    }

    /** Secili zikri bir arttirir ve gunluk kayda isler. Hedef tamamlandiysa true. */
    boolean say() {
        Zikir z = secili();
        if (z == null) return false;
        z.sayi++;
        try {
            String g = bugun();
            JSONObject gun = gunluk.optJSONObject(g);
            if (gun == null) {
                gun = new JSONObject();
                gunluk.put(g, gun);
                eskiGunleriSil();
            }
            gun.put(z.ad, gun.optInt(z.ad, 0) + 1);
        } catch (Exception ignored) {
        }
        kaydet();
        return z.sayi % z.hedef == 0;
    }

    // ------------------------------------------------------------------ kayitlar

    int bugunToplam() {
        JSONObject gun = gunluk.optJSONObject(bugun());
        if (gun == null) return 0;
        int t = 0;
        Iterator<String> k = gun.keys();
        while (k.hasNext()) t += gun.optInt(k.next(), 0);
        return t;
    }

    /** En yeni gun en ustte. */
    List<GunKaydi> kayitlar() {
        List<String> gunler = new ArrayList<>();
        Iterator<String> it = gunluk.keys();
        while (it.hasNext()) gunler.add(it.next());
        Collections.sort(gunler, Collections.reverseOrder());
        List<GunKaydi> sonuc = new ArrayList<>();
        for (String g : gunler) {
            JSONObject o = gunluk.optJSONObject(g);
            if (o == null) continue;
            GunKaydi k = new GunKaydi();
            k.gun = g;
            Iterator<String> ad = o.keys();
            while (ad.hasNext()) {
                String a = ad.next();
                int n = o.optInt(a, 0);
                if (n <= 0) continue;
                k.adlar.add(a);
                k.adetler.add(n);
                k.toplam += n;
            }
            if (k.toplam > 0) sonuc.add(k);
        }
        return sonuc;
    }

    void kayitlariTemizle() {
        gunluk = new JSONObject();
        kaydet();
    }

    private void eskiGunleriSil() {
        List<String> gunler = new ArrayList<>();
        Iterator<String> it = gunluk.keys();
        while (it.hasNext()) gunler.add(it.next());
        if (gunler.size() <= SAKLANAN_GUN) return;
        Collections.sort(gunler);
        for (int i = 0; i < gunler.size() - SAKLANAN_GUN; i++) gunluk.remove(gunler.get(i));
    }
}
