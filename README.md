# EYE CONTROL Android 0.4.0

Bağımsız Android göz takip prototipi. NEXORA'dan bağımsızdır.

## Bu sürümde

- Ön kamera ve MediaPipe Face Landmarker ile cihaz üzerinde yüz/iris noktası algılama.
- 5 yerine **9 hedefli kalibrasyon**. Hedefler uygulama ekranında görünür.
- Her hedefte önceki hedefin görüntü örnekleri temizlenir; yeni örnekler yalnızca kararlı göz verisinden alınır.
- Kalibrasyon hedefleri gerçek ekran koordinatlarından ölçülür; sistem çubuklarından kaynaklanan kaymalar azaltılır.
- Normalize edilmiş kalibrasyon modeli ve hata kontrolü kullanılır.
- Dokuz noktadan iki boyutlu ikinci derece polinom eşlemesi hesaplanır.
- Kalibrasyon katsayıları ve yumuşatma ayarı cihazda saklanır.
- İmleç, şeffaf PNG halka olarak çizilir: iç alan %95, kenar %65 saydamdır.
- Dairenin arka planı yoktur; imleç dokunmaları engellemez.
- İmleç boyutu ve kenar rengi ayarlanabilir; hareket yumuşatma seviyesi değiştirilebilir.
- Dokunulamayan overlay imleci diğer uygulamaların üzerinde gösterilir.
- Kamera foreground service ile açıkça çalışan ve kalıcı bildirimden durdurulabilen takip.
- Kamera görüntüsü cihazda işlenir. Uygulama çalışırken görüntüleri sunucuya göndermez.

## İlk kullanım

1. Uygulamayı aç ve kamera iznini ver.
2. Android ayarlarından "Diğer uygulamaların üzerinde göster" iznini ver.
3. Gözlüğünü tak. Telefonu sabit bir konumda tut ve yüzünü yeterince aydınlat.
4. "9 noktalı kalibrasyonu başlat" düğmesine bas.
5. Her sarı hedefe yaklaşık bir saniye bakıp "Bu noktayı kaydet" düğmesine bas.
6. Kalibrasyon bitince göz takibini başlat. Ana ekrana veya başka uygulamaya geçebilirsin.
7. Takibi uygulamadaki düğmeden veya kalıcı bildirimden durdur.

## Kişiselleştirme

- İmleç boyutu: 14-52 dp.
- İmleç rengi: beş hazır renk.
- Hareket yumuşatma: daha hızlı tepki ile daha az titreme arasında ayar.

Varsayılan imleç şeffaf dairedir. `app/src/main/res/drawable-nodpi/eye_cursor.png` dosyasında iç alan yaklaşık %95, halka yaklaşık %65 saydamlıkta hazırlanmıştır. İmleç rengi uygulama içinden değiştirilebilir.

## Çevrimdışı çalışma ve model

MediaPipe modeli Android APK'sına derleme sırasında eklenir. Model dosyası yaklaşık 3.8 MB'tır ve SHA-256 ile doğrulanır. Bu kaynak ZIP'inden ilk APK'yı üretmek için derleme anında internet gerekir. **APK bir kez üretildikten ve kurulduktan sonra göz takibi/model çıkarımı internet gerektirmez.** Kamera görüntüsü cihazda işlenir.

Model kaynağı ve lisans bilgisi `app/src/main/java/com/eyecontrol/app/THIRD_PARTY_NOTICES.md` dosyasındadır.

## Derleme

Gereksinimler: JDK 17, Android SDK 35, Gradle 8.9 ve ilk derleme sırasında internet.

```bash
gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`

## Güvenlik ve gizlilik

- Kamera yalnızca kullanıcı takibi başlattığında açılır.
- Kamera kullanılırken Android'in foreground service bildirimi gösterilir.
- Diğer uygulamaların üzerinde gösterme izni kullanıcı tarafından açıkça verilir.
- İmleç `FLAG_NOT_TOUCHABLE` kullanır; ekrana dokunma veya tıklama göndermez.
- Gözle tıklama, kaydırma, çift kırpma veya telefon kontrolü bu sürümde bulunmaz.
- Kamera kareleri sunucuya gönderilmez.

## Bilinen sınırlamalar

- Bu, iPhone'un sistem düzeyindeki göz takibiyle aynı doğrulukta olduğu iddia edilen bir ürün değildir. Tek ön kamera ve iris oranlarıyla çalışan deneysel bir tahmindir.
- Gözlük camı yansıması, çerçeve, ortam ışığı, kamera açısı ve baş hareketi doğruluğu etkiler.
- Dokuz noktalı kalibrasyon, kararlılık kontrolü ve ekran koordinatı eşlemesi iyileştirilmiştir; gerçek doğruluk ancak cihaz üzerinde ölçülebilir.
- Android üretici pil yönetimi uzun süreli kamera hizmetini kısıtlayabilir.
- Android 16 / Infinix cihazında gerçek cihaz testi henüz yapılmadı. Kaynak incelemesi ve birim testleri gerçek cihaz testinin yerine geçmez.