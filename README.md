# Tilafonmanda 📱🎛️

**Reklamsız, ücretsiz ve açık kaynak Android IR kumanda uygulaması.**

Telefonunda kızılötesi (IR) verici varsa (Xiaomi / Poco / Redmi, bazı Huawei, Honor, Vivo modelleri gibi), Tilafonmanda onu evdeki cihazlarının kumandasına çevirir: TV, klima, vantilatör, hava temizleyici, soundbar, projeksiyon, uydu kutusu ve daha fazlası.

Reklam yok, internet izni yok, hesap yok. Uygulama yalnızca IR sinyali gönderir.

## Özellikler

- **Birden fazla kumanda:** Her cihaz kendi sekmesinde. Sekmeye dokunarak ya da ekranı sağa sola kaydırarak geçiş yapılır.
- **Gerçek kumanda görünümü:** Büyük güç düğmesi, `Ses ±` / `Fan ±` gibi dikey çift düğmeler, yön tuşları ve OK, rakam tuş takımı.
- **Basılı tutunca tekrar:** Ses, fan hızı ve sıcaklık gibi düğmeler basılı tutulunca sürekli gönderir.
- **Dokunsal geri bildirim:** Her gönderimde titreşim ve ekranda IR ışığı.
- **Hazır kumanda kütüphanesi:** 13 kategoride yaklaşık 1.400 model, internetsiz çalışır. Her modelin yanındaki **⏻ Dene** düğmesiyle cihazının tepki verdiği modeli bulursun.
- **Kod tarayıcı:** Listede olmayan cihazlar için NEC, NEC-ext, Samsung32, Sony SIRC (12/15/20), Philips RC5/RC6 protokollerinde kodları sırayla dener. Tepki veren kodu kaydedip adlandırırsın.
- **Pronto Hex desteği:** İnternette bulduğun Pronto kodlarını yapıştırarak düğme ekleyebilirsin.
- **Düzenleme modu:** Düğmeleri yeniden adlandır, sırala, kopyala, sil, başka kumandaya taşı.
- **Yedekle / paylaş:** Bir kumandayı ya da hepsini metin olarak paylaş, başka telefona aktar.

Desteklenen protokoller: NEC, NECext, Samsung32, SIRC 12/15/20, RC5, RC5X, RC6, Kaseikyo (Panasonic), RCA, Pioneer ve ham (raw) sinyaller.

## Kurulum

1. [Releases](../../releases) sayfasından `tilafonmanda.apk` dosyasını indir.
2. Telefonda aç ve "bilinmeyen kaynaklardan yükleme" iznini ver.
3. Telefonun **üst kenarını** cihaza doğrultup kullan.

Android 5.0 (API 21) ve üstü, IR vericili bir telefon gerekir.

## Kaynaktan derleme

Gradle gerekmez. JDK 17+ ve Android SDK (`platforms;android-34`, `build-tools;36.0.0`) yeterli:

```bash
KEY_PASS='gizli-sifre' ANDROID_HOME=/yol/android-sdk ./build.sh
# çıktı: build/tilafonmanda.apk
```

İmza şifresi `KEY_PASS` ortam değişkeninden okunur, betikte hazır bir şifre yoktur. `key.jks` yoksa bu şifreyle yeni bir anahtar oluşturulur. Anahtar dosyasını (`*.jks`) depoya eklemeyin.

### GitHub Actions ile otomatik derleme

`.github/workflows/build.yml`, `main` dalına her gönderimde APK'yı derler ve indirilebilir dosya (artifact) olarak ekler. Bir Release yayınlandığında `tilafonmanda.apk` otomatik olarak o sürüme eklenir. Gerekli gizli değerler (Settings → Secrets and variables → Actions):

| Secret | İçerik |
|---|---|
| `KEYSTORE_BASE64` | `key.jks` dosyasının base64 hali (`base64 -w0 key.jks`) |
| `KEY_PASS` | Anahtarın şifresi |

Bu değerler yoksa (ör. başkasının açtığı PR'larda) derleme yalnızca test için geçici bir anahtarla imzalanır.

Hazır kumanda kütüphanesi (`assets/lib/`), [Flipper-IRDB](https://github.com/Lucaslhm/Flipper-IRDB) veritabanından `tools/conv.py` ile üretilir:

```bash
git clone --depth 1 https://github.com/Lucaslhm/Flipper-IRDB.git
python3 tools/conv.py Flipper-IRDB assets/lib
```

## Proje yapısı

| Dosya | Görevi |
|---|---|
| `src/.../IrCodec.java` | IR protokollerini mikro-saniye desenine çeviren kodlayıcılar |
| `src/.../MainActivity.java` | Kumanda ekranı, cihaz sekmeleri, düzenleme, içe/dışa aktarma |
| `src/.../Library.java` | Hazır kumanda kütüphanesi (kategori → marka → model) |
| `src/.../Scanner.java` | Kod tarayıcı ekranı |
| `src/.../Base.java` | Ortak görünüm yardımcıları |
| `tools/conv.py` | Flipper-IRDB → uygulama kütüphanesi dönüştürücü |

## Katkı

Hata bildirimi, yeni cihaz kodu ya da iyileştirme önerisi için Issue ya da Pull Request açabilirsin. Özellikle kod tarayıcıyla bulduğun ve listede olmayan cihaz kodlarını paylaşırsan başkalarının da işine yarar.

## Lisans

Uygulama kodu [MIT Lisansı](LICENSE) ile dağıtılır. Hazır kumanda kodları [Flipper-IRDB](https://github.com/Lucaslhm/Flipper-IRDB) projesinden alınmıştır (CC0 1.0).

---

*English: Tilafonmanda is a free, ad-free, open-source Android IR remote app. It has multiple remotes with swipe switching, about 1,400 built-in device profiles converted from Flipper-IRDB, a protocol code scanner, and Pronto import. It needs a phone with an IR blaster.*
