# Namaz Vakitleri

Annem için yazılmış sade bir Android uygulaması (tamamen native, Java).

## Özellikler
- **Vakitler:** Konum telefondan otomatik alınır, il/ilçe adı gösterilir. Vakitler Diyanet yöntemiyle hesaplanır (Aladhan, method 13).
- **Sıradaki vakit:** Saniye saniye geri sayım ve ilerleme çubuğu.
- **Tarih:** Miladi ve Hicri tarih (Türkçe ay adlarıyla).
- **Çevrimdışı:** Bu ayın ve gelecek ayın vakitleri telefonda saklanır, internet yokken de çalışır.
- **Zikirmatik:** Sübhanallah / Elhamdülillah / Allahu Ekber, hedef 33/99/100/500. Sayı telefonda saklanır, "Bugün toplam" her gün sıfırlanır.
- Sekmeler arasında sağa-sola kaydırarak geçilir.

## Derleme (GitHub)
`main` dalına her gönderimde GitHub Actions APK'yı derler:
**Actions → son çalışma → Artifacts → NamazVakitleri-APK** (zip içinde `NamazVakitleri.apk`).

Telefondan kolay indirmek için sürüm etiketi atın; APK, **Releases** sayfasına eklenir:
```
git tag v1.0
git push origin v1.0
```

## İmza
Her derleme `keystore/namaz.p12` anahtarıyla imzalanır. Böylece yeni APK eskisinin
üzerine **güncelleme** olarak kurulur ve zikir sayısı kaybolmaz. Bu anahtarı silmeyin
veya değiştirmeyin; değişirse telefondaki uygulamayı önce kaldırmak gerekir.

## Android Studio ile
Klasörü açın, Gradle senkronize olunca **Build → Build APK(s)**.
