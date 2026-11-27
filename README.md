# Fiyat Ajanı (Android)

Yurt içi alışveriş sitelerinde ürün arar, en uygun fiyatı bulur ve takip eder. Fiyat hedefin altına inince ya da düşünce telefona bildirim gönderir. Yapay zekâ kullanmaz, kurallarla çalışır. Sunucu gerekmez, her şey telefonda çalışır.

## Özellikler
- **Arama:** Akakçe, Cimri, Trendyol, Hepsiburada, n11, Amazon TR ve PttAVM aynı anda (paralel) taranır. Teknosa ve MediaMarkt ayarlardan açılabilir. Sonuçlar ucuzdan pahalıya sıralanır.
- **Kural tabanlı filtre:** min/max fiyat, "tüm kelimeler başlıkta geçsin", hariç tutulacak kelimeler (kılıf, yenilenmiş…).
- **Ürün takibi:** Herhangi bir ürün linki eklenebilir. Fiyat JSON-LD, meta etiketleri ve bilinen CSS seçicileriyle okunur.
- **Arama takibi:** "iphone 15 128gb" gibi bir arama kaydedilir; her kontrolde tüm sitelerde filtreye uyan en ucuz sonuç bulunur.
- **Bildirim:** Hedef fiyata inince 🎯, her düşüşte 📉 (bu ikincisi kapatılabilir). Bildirime dokununca ürün sayfası açılır.
- **Paylaş menüsü:** Trendyol/Hepsiburada uygulamasında Paylaş → Fiyat Ajanı dediğinde link doğrudan takibe eklenir.
- **Fiyat geçmişi:** Mini grafik, en düşük fiyat ve son kontrol zamanı.
- **Site ekleme:** Ayarlar → "+ Site ekle". Arama linkini `{q}` ile girersin; CSS seçicileri isteğe bağlıdır.

## APK'yı derleme

### Yol 1: GitHub (bilgisayara bir şey kurmadan)
1. GitHub'da yeni bir repo aç ve bu klasörün içeriğini yükle.
2. **Actions** sekmesinde "APK Derle" otomatik başlar (yaklaşık 5 dakika).
3. Bitince çalıştırmanın sayfasında **Artifacts → FiyatAjani-apk** indir, zip'ten `app-debug.apk` çıkar.
4. Telefona at ve kur ("bilinmeyen kaynaklar" izni gerekir).

### Yol 2: Android Studio
1. Android Studio → **Open** → `FiyatAjani` klasörü.
2. Gradle senkronizasyonunu bekle → **Build → Build APK(s)** veya telefonu bağlayıp ▶ Run.

Gereksinimler: Android 8.0+ telefon; derleme için JDK 17.

## Nasıl çalışır
| Dosya | Görev |
|---|---|
| `net/SearchEngine.kt` | Kaynak listesi, paralel arama. Sırasıyla CSS seçici → JSON-LD ItemList → sezgisel ayrıştırma dener |
| `net/ProductFetcher.kt` | Ürün sayfasından fiyat okur |
| `net/PriceParser.kt` | "1.234,56 TL" biçimindeki metni sayıya çevirir |
| `work/Checker.kt` | Fiyatı kontrol eder, kaydeder, bildirim kuralları burada |
| `work/Background.kt` | WorkManager periyodik görevi ve bildirimler |
| `ui/*` | Ara / Takip / Ayarlar ekranları (Jetpack Compose) |

## Bilinmesi gerekenler
- Siteler HTML yapısını değiştirdikçe ayrıştırma bozulabilir. Uygulama her kaynak için kaç sonuç bulduğunu ya da hangi hatayı aldığını gösterir. Bozulan bir kaynağın seçicileri `Sources.builtin` içinde güncellenebilir, ya da yerine Ayarlar'dan yeni kaynak eklenebilir.
- Bazı siteler (özellikle Hepsiburada) bot koruması kullanır ve **403** döndürebilir. Akakçe ve Cimri zaten yüzlerce mağazayı topladığı için asıl kapsamı bu ikisi sağlar.
- Android arka plan işlerini en sık 15 dakikada bir çalıştırır. Xiaomi/Huawei/Samsung'da pil optimizasyonunu kapatmazsan kontroller gecikebilir.
- Sitelere yüklenmemek için kontrol aralığını makul tut (1 saat önerilir).
