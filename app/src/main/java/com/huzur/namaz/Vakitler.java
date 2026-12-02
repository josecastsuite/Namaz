package com.huzur.namaz;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import java.util.Locale;
import java.util.Map;

/**
 * Namaz vakitleri: Aladhan servisinden Diyanet yontemiyle (method 13) aylik
 * takvim olarak indirilir ve telefonda saklanir. Boylece internet olmasa da
 * kayitli aylarin vakitleri gosterilir.
 */
final class Vakitler {

    /** Bir gunun verisi: 6 vakit (HH:mm) ve Hicri tarih. */
    static final class Gun {
        final String[] saat;   // Imsak, Gunes, Ogle, Ikindi, Aksam, Yatsi
        final String hicri;

        Gun(String[] saat, String hicri) {
            this.saat = saat;
            this.hicri = hicri;
        }

        /** i. vaktin bu gundeki zamani (milisaniye). */
        long zaman(Calendar gun, int i) {
            String[] p = saat[i].split(":");
            Calendar c = (Calendar) gun.clone();
            c.set(Calendar.HOUR_OF_DAY, Integer.parseInt(p[0].trim()));
            c.set(Calendar.MINUTE, Integer.parseInt(p[1].trim()));
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            return c.getTimeInMillis();
        }
    }

    private static final String[] ANAHTAR = {"Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha"};
    private static final String[] HICRI_AY = {
            "Muharrem", "Safer", "Rebiülevvel", "Rebiülahir", "Cemaziyelevvel", "Cemaziyelahir",
            "Recep", "Şaban", "Ramazan", "Şevval", "Zilkade", "Zilhicce"};

    /** Konum bu kadar derece (~3 km) degisirse vakitler yeniden indirilir. */
    private static final double KONUM_ESIGI = 0.03;

    private final SharedPreferences prefs;

    Vakitler(SharedPreferences prefs) {
        this.prefs = prefs;
    }

    private static String ayAnahtari(int yil, int ay) {
        return String.format(Locale.US, "ay_%04d_%02d", yil, ay);
    }

    private static String gunAnahtari(Calendar c) {
        return String.format(Locale.US, "%02d-%02d-%04d",
                c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1, c.get(Calendar.YEAR));
    }

    /** Kayitli veriden verilen gunu dondurur; yoksa null. */
    Gun gun(Calendar c) {
        String ham = prefs.getString(ayAnahtari(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1), null);
        if (ham == null) return null;
        try {
            JSONObject g = new JSONObject(ham).getJSONObject("gunler").optJSONObject(gunAnahtari(c));
            if (g == null) return null;
            JSONArray v = g.getJSONArray("v");
            String[] saat = new String[6];
            for (int i = 0; i < 6; i++) saat[i] = v.getString(i);
            return new Gun(saat, g.optString("h", ""));
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Bu ay ve gelecek ay icin veri yoksa ya da konum belirgin degistiyse indirir.
     * Arka planda cagrilmalidir. Bir sey indirildiyse true doner.
     */
    boolean gerekirseIndir(double lat, double lon) {
        Calendar c = Calendar.getInstance();
        boolean degisti = false;
        for (int k = 0; k < 2; k++) {
            int yil = c.get(Calendar.YEAR), ay = c.get(Calendar.MONTH) + 1;
            if (indirmeGerekli(yil, ay, lat, lon)) {
                try {
                    indir(yil, ay, lat, lon);
                    degisti = true;
                } catch (Exception ignored) {
                    // internet yok: kayitli veri kullanilmaya devam eder
                }
            }
            c.set(Calendar.DAY_OF_MONTH, 1);
            c.add(Calendar.MONTH, 1);
        }
        eskileriTemizle();
        return degisti;
    }

    private boolean indirmeGerekli(int yil, int ay, double lat, double lon) {
        String ham = prefs.getString(ayAnahtari(yil, ay), null);
        if (ham == null) return true;
        try {
            JSONObject o = new JSONObject(ham);
            return Math.abs(o.getDouble("lat") - lat) > KONUM_ESIGI
                    || Math.abs(o.getDouble("lon") - lon) > KONUM_ESIGI;
        } catch (Exception e) {
            return true;
        }
    }

    private void indir(int yil, int ay, double lat, double lon) throws Exception {
        String url = String.format(Locale.US,
                "https://api.aladhan.com/v1/calendar/%d/%d?latitude=%.5f&longitude=%.5f&method=13",
                yil, ay, lat, lon);
        JSONObject cevap = new JSONObject(getir(url));
        if (cevap.optInt("code") != 200) throw new Exception("servis hatasi");
        JSONArray veri = cevap.getJSONArray("data");

        JSONObject gunler = new JSONObject();
        for (int i = 0; i < veri.length(); i++) {
            JSONObject d = veri.getJSONObject(i);
            JSONObject t = d.getJSONObject("timings");
            JSONArray v = new JSONArray();
            for (String a : ANAHTAR) v.put(saatTemizle(t.getString(a)));

            JSONObject tarih = d.getJSONObject("date");
            String miladi = tarih.getJSONObject("gregorian").getString("date"); // 02-12-2026
            JSONObject h = tarih.getJSONObject("hijri");
            int hAy = h.getJSONObject("month").getInt("number");
            String hicri = Integer.parseInt(h.getString("day")) + " "
                    + (hAy >= 1 && hAy <= 12 ? HICRI_AY[hAy - 1] : "") + " " + h.getString("year");

            JSONObject g = new JSONObject();
            g.put("v", v);
            g.put("h", hicri);
            gunler.put(miladi, g);
        }
        if (gunler.length() < 28) throw new Exception("eksik veri");

        JSONObject kayit = new JSONObject();
        kayit.put("lat", lat);
        kayit.put("lon", lon);
        kayit.put("gunler", gunler);
        prefs.edit().putString(ayAnahtari(yil, ay), kayit.toString()).apply();
    }

    /** "06:08 (+03)" -> "06:08" */
    private static String saatTemizle(String s) {
        s = s.trim();
        int bosluk = s.indexOf(' ');
        if (bosluk > 0) s = s.substring(0, bosluk);
        String[] p = s.split(":");
        return String.format(Locale.US, "%02d:%02d", Integer.parseInt(p[0]), Integer.parseInt(p[1]));
    }

    /** Gecen aydan eski kayitlari siler. */
    private void eskileriTemizle() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.DAY_OF_MONTH, 1);
        c.add(Calendar.MONTH, -1);
        String sinir = ayAnahtari(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1);
        SharedPreferences.Editor e = null;
        for (Map.Entry<String, ?> k : prefs.getAll().entrySet()) {
            String ad = k.getKey();
            if (ad.startsWith("ay_") && ad.compareTo(sinir) < 0) {
                if (e == null) e = prefs.edit();
                e.remove(ad);
            }
        }
        if (e != null) e.apply();
    }

    static String getir(String adres) throws Exception {
        HttpURLConnection b = (HttpURLConnection) new URL(adres).openConnection();
        b.setConnectTimeout(10000);
        b.setReadTimeout(15000);
        b.setRequestProperty("Accept", "application/json");
        try {
            if (b.getResponseCode() != 200) throw new Exception("HTTP " + b.getResponseCode());
            InputStream in = b.getInputStream();
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String satir;
            while ((satir = r.readLine()) != null) sb.append(satir);
            r.close();
            return sb.toString();
        } finally {
            b.disconnect();
        }
    }
}
