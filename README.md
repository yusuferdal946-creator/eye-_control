# EYE CONTROL Android 0.7.0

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

## 0.5.1 gaze estimation

- Uses MediaPipe Face Landmarker iris and eyelid landmarks in its normalized 3D face coordinate space.
- Projects iris movement onto each eye's local horizontal and vertical axes, so head roll and camera framing have less influence than raw image X/Y ratios.
- Aligns the left and right eye coordinate directions before binocular fusion.
- Rejects closed-eye/blink frames and reduces confidence when the two eyes disagree.
- Keeps processing on-device after the bundled Face Landmarker model is installed; no conversational AI model or network request is used during tracking.

**Accuracy note:** this is a camera-only, monocular RGB estimate using MediaPipe's predicted 3D landmarks, not a dedicated depth sensor or medical-grade eye tracker. Lighting, glasses reflections, camera placement, head movement, and individual eye geometry still affect accuracy. Recalibrate while wearing the glasses and keep the phone in a fixed position.


## 0.5.1 estimator refinement

- Uses an orthonormal per-eye coordinate frame (Gram-Schmidt) derived from eye corners and eyelids.
- Estimates iris offset relative to the eye center in 3D, reducing sensitivity to head roll.
- Combines both eyes with disagreement-based confidence and adapts cursor smoothing to frame confidence.
- Adds synthetic head-roll invariance tests.

Synthetic tests verify geometry only; actual gaze accuracy still requires calibration and testing on the target phone.


## 0.6.0 temporal gaze stabilization

- Applies a rolling median to the last five valid gaze estimates before cursor mapping.
- Suppresses isolated landmark jumps while allowing sustained intentional eye movement through the filter window.
- Clears temporal history between calibration targets so samples from the previous target cannot leak into the next target.
- Adds unit tests for single-frame outlier suppression and sustained movement response.

This improves cursor stability but does not turn a single RGB camera into a physical depth sensor. Gaze direction remains an estimate from MediaPipe face landmarks and requires calibration on the target phone.


## 0.7.0 adaptive gaze stabilization

- Adds a confidence-aware One Euro filter after the five-sample temporal median.
- Keeps steady gaze points stable while allowing the filter cutoff to rise during faster intentional eye movements.
- Reduces cursor responsiveness when landmark confidence is low, instead of allowing weak frames to pull the cursor abruptly.
- Resets both filters between calibration targets and when calibration is reset.
- Adds unit tests for smoothing, confidence behavior, invalid samples and filter reset.

The L2CS-Net implementation in Gaze Control was reviewed as a possible optional engine. Its repository contains a roughly 95 MB external ONNX weights data file in addition to the model graph. That large model asset is not bundled in this release because its separate model-weight licensing and provenance have not been independently verified. The current build remains based on the bundled MediaPipe Face Landmarker model and on-device processing.


## 0.13.0 — EYE LINK görüntü paylaşımı

- Tanılama ekranı artık canlı ön kamera önizlemesinden kullanıcı tarafından istenen tek kareyi yakalayabilir.
- Yakalanan JPEG yalnızca uygulamanın özel cache alanına yazılır ve Android paylaşım menüsüyle kullanıcının seçtiği uygulamaya gönderilir.
- ChatGPT otomatik seçilmez; kullanıcı paylaşım menüsünden ChatGPT'yi seçip görseli göndermeyi onaylar.
- Kareler arka planda veya otomatik olarak sunucuya aktarılmaz. Bu sürüm sürekli video akışı ya da mevcut ChatGPT sohbetine otomatik bağlantı sağlamaz.
- Paylaşım için FileProvider kullanılır; dosya yolu dışarıya açılmaz.
