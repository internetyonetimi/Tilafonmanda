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
- **TV marka ailesi bulma:** Yan markalar çoğu zaman büyük bir markanın kumanda kodunu kullanır. Markayı yazarsın, uygulama hangi aileden olduğunu söyler (ör. "Viore aslında Samsung ailesinden") ve o ailenin kumandalarını açar. Marka listede yoksa **dene-bul** her ailenin güç kodunu sırayla gönderir; televizyon kapandığında ailesi bulunur ve bu telefonda o marka adıyla hatırlanır.
- **"Hangi aileden?" karşılaştırması:** Kod tarayıcıyla bulunan bir kodu ya da isimsiz bir kumandanın tüm düğmelerini hazır kumandalarla karşılaştırır, en çok düğmesi tutan aileleri gösterir.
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

Hazır kumanda kütüphanesi (`assets/lib/`), [Flipper-IRDB](https://github.com/Lucaslhm/Flipper-IRDB) veritabanından `tools/conv.py` ile üretilir:

```bash
git clone --depth 1 https://github.com/Lucaslhm/Flipper-IRDB.git
python3 tools/conv.py Flipper-IRDB assets/lib
python3 tools/families.py assets/lib
```

`tools/families.py`, TV marka ailelerini (`assets/lib/tv_families.json`) elle yazılmış bir liste olmadan, veritabanındaki gerçek kodlardan çıkarır: güç düğmesi aynı protokol, cihaz adresi ve komutu gönderen modeller aynı aileden sayılır. Ham (RAW) güç kodları karşılaştırılamadığı için ailelere katılmaz.

**"Hangi aileden?" nasıl karşılaştırır:** Her kod gönderilen bitlere göre tek biçime çevrilir (NEC ve NEC-ext aynı biçime gelir) ve hazır kumandaların düğmeleriyle protokol + adres + komut olarak karşılaştırılır. Komut eşleşmesi yoksa yalnızca aynı protokol ve adresi kullanan TV aileleri "kesin değil" diye gösterilir. Ham sinyaller ve Pronto kodlar karşılaştırılamaz. Telefonun IR'ı yalnızca gönderdiği için kumandanın kendisi okunamaz; karşılaştırma uygulamaya kaydedilmiş kodlarla yapılır.

### Otomatik derleme ve sürüm (GitHub Actions)

- `build.yml`: `main` dalına her gönderimde ve her PR'da APK'yı derler, indirilebilir dosya (artifact) olarak ekler.
- `release.yml`: `v` ile başlayan bir etiket gönderildiğinde (`git tag v2.2 && git push origin v2.2`) APK'yı derler, imzalar ve `tilafonmanda.apk` olarak Releases sayfasına ekler.

Bunun için depoda iki gizli değer (Settings → Secrets and variables → Actions) tanımlı olmalı:

| Gizli değer | İçerik |
|---|---|
| `KEYSTORE_BASE64` | `key.jks` dosyasının base64 hâli (`base64 -w0 key.jks`) |
| `KEY_PASS` | İmza anahtarının şifresi |

Bu değerler yoksa `build.yml` yalnızca test için geçici bir anahtarla imzalar; `release.yml` ise hata verip durur.

## Proje yapısı

| Dosya | Görevi |
|---|---|
| `src/.../IrCodec.java` | IR protokollerini mikro-saniye desenine çeviren kodlayıcılar |
| `src/.../MainActivity.java` | Kumanda ekranı, cihaz sekmeleri, düzenleme, içe/dışa aktarma |
| `src/.../Library.java` | Hazır kumanda kütüphanesi (kategori → marka → model) |
| `src/.../Scanner.java` | Kod tarayıcı ekranı |
| `src/.../Family.java` | TV marka ailesi bulma, dene-bul ve "hangi aileden?" karşılaştırması |
| `src/.../Base.java` | Ortak görünüm yardımcıları |
| `tools/conv.py` | Flipper-IRDB → uygulama kütüphanesi dönüştürücü |
| `tools/families.py` | Aynı güç kodunu kullanan TV markalarını ailelere ayırır |

## Katkı

Hata bildirimi, yeni cihaz kodu ya da iyileştirme önerisi için Issue ya da Pull Request açabilirsin. Özellikle kod tarayıcıyla bulduğun ve listede olmayan cihaz kodlarını paylaşırsan başkalarının da işine yarar.

## Lisans

Uygulama kodu [MIT Lisansı](LICENSE) ile dağıtılır. Hazır kumanda kodları [Flipper-IRDB](https://github.com/Lucaslhm/Flipper-IRDB) projesinden alınmıştır (CC0 1.0).

---

*English: Tilafonmanda is a free, ad-free, open-source Android IR remote app. It has multiple remotes with swipe switching, about 1,400 built-in device profiles converted from Flipper-IRDB, a protocol code scanner, and Pronto import. It needs a phone with an IR blaster.*
