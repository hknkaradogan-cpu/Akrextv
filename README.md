# AKREX TV — Global Live Television

Dünya genelindeki **ücretsiz ve herkese açık** canlı TV yayınlarını izlemek için Android uygulaması.

## 📥 İndir
En son APK: **[Releases](../../releases/latest)** → `AkrexTV-x.y.z.apk` dosyasını telefonunuza indirip kurun
("Bilinmeyen kaynaklardan yüklemeye izin ver" onayı gerekir).

## Özellikler
- Premium koyu tema (siyah / lacivert / elektrik mavisi), açılış ekranı, adaptive ikon
- Ülkeler: Türkiye, ABD, İngiltere, Almanya, Fransa, İtalya, İspanya, Rusya, Azerbaycan, Arap ülkeleri, diğer ülkeler
- Kategoriler: Haber, Spor, Belgesel, Müzik, Sinema, Çocuk, Eğlence, Genel yayın
- Media3 ExoPlayer: HLS (M3U8), DASH, tam ekran, yatay/dikey, ses kontrolü, uyarlamalı kalite, veri tasarrufu
- Bağlantı kopunca otomatik yeniden bağlanma, yedek yayın adresine otomatik geçiş, hata + tekrar dene
- Favoriler, son izlenenler, kanal arama, ülke/kategori filtreleri, internet bağlantı kontrolü
- Kanal listesi uzaktan (JSON veya M3U) güncellenir, önbelleğe alınır; kaynak kapalıysa uygulama çökmez

## Kanal listesi nasıl çalışır?
- `channels/sources.json`: seçilen kanallar (kamu yayıncıları, ulusal açık kanallar, resmi ücretsiz haber kanalları).
  Ücretli platform kanalları (beIN, S Sport, Exxen, DAZN…) bilerek dışarıda bırakılır.
- `tools/build_channels.py`: kanalları açık [iptv-org](https://github.com/iptv-org/iptv) veritabanında bulur ve
  **her yayını gerçekten test eder** (playlist → varyant → video segmenti indirilebiliyor mu).
- **Kanal listesi (yayın testi)** workflow'u bunu her gün çalıştırır; yalnızca çalışan yayınlar
  `channels/channels.json`'a yazılır. Uygulama bu dosyayı açılışta indirir — yeni kanal için APK güncellemesi gerekmez.
- Test sonuçları: [`channels/report.md`](channels/report.md)

Yeni kanal eklemek için `channels/sources.json` içine kanal adını yazmanız yeterli.

## Derleme
GitHub Actions her push'ta debug + release APK üretir. `v1.2.3` biçiminde bir tag gönderildiğinde
APK'lar otomatik olarak GitHub Releases'a yüklenir.

```bash
git tag v1.0.1 && git push origin v1.0.1
```

Yerel derleme: Android Studio (JDK 17) ile açın veya `./gradlew assembleDebug`.

## Teknoloji
Kotlin · Jetpack Compose · Material 3 · AndroidX Media3 (ExoPlayer) · Coil · Navigation Compose

> Yayın içerikleri ve hakları ilgili kanallara aittir. AKREX TV yalnızca yayıncıların internette herkese açık sunduğu
> yayınları listeler; bazı yayınlar bulunduğunuz ülkeye göre kısıtlanabilir.
