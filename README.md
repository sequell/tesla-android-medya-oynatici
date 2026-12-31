# Medya Oynatıcı

Raspberry Pi üzerinde çalışan [Tesla Android](https://teslaandroid.com) için yazılmış, araç ekranında kullanılmak üzere tasarlanmış açık kaynaklı bir Android video ve müzik oynatıcı. Açılış ekranının üstündeki **Video | Müzik** seçicisiyle iki taraf arasında geçilir; uygulama son seçileni hatırlar.

Asıl amacı, Android'in medya oturumunu (başlık, süre, anlık konum, oynuyor/duraklatıldı bilgisi ve kapak resmi) eksiksiz yayınlamak. Böylece aracın medya kartı ile tabletteki çubuk her zaman videoyla aynı yerde durur. Sarma, duraklatma ve önceki/sonraki komutları araçtan da tabletten de doğrudan oynatıcıya gider. Bazı video oynatıcılar video modunda bu oturumu boş bıraktığı için bu mümkün olmuyordu.

> Tesla, Inc. veya Tesla Android projesiyle resmî bir bağı yoktur.

> **Video Oynatıcı'nın güncel sürümüdür.** Önceki sürüm (yalnızca video, 1.7) [tesla-android-video-oynatici](https://github.com/sequell/tesla-android-video-oynatici) deposunda olduğu gibi duruyor. Medya Oynatıcı 2.x ona müzik tarafını, ortak ekolayzırı, dosya yönetimini, renk temalarını ve aramayı ekler. Hazır APK: [Releases](../../releases).

## Özellikler

### Video

- **Karışık çal:** açılış ekranında **🔀 Karışık çal** bütün klasörlerdeki videoları karışık sırayla, rastgele bir videodan başlatır (müzikteki gibi).
- **Kitaplık:** başlıktaki **📁 Klasörler | 🎬 Tüm videolar** seçicisiyle iki görünüm arasında geçilir; seçim hatırlanır (müzik tarafının seçiminden ayrı).
  - **Klasörler:** klasörler (yanında klasör sayısı), klasörün içinde videolar.
  - **Tüm videolar:** bütün klasörlerdeki videolar ada göre (Türkçe alfabe sırası); yanında toplam video sayısı yazar. Bir videoya basınca liste o videodan başlayarak sırayla oynar. Her videoda süre rozeti ve izlenen kısmı gösteren çizgi var.
- **Arama:** üstteki **🔍 Ara** tuşu bir arama kutusu açar. Video sekmesinde bütün klasörlerdeki videolarda video adı ve klasör adına göre arar; yazdıkça sonuçlar süzülür. Birden çok kelime herhangi bir sırada eşleşir; Türkçe harfler sade hâlleriyle de bulunur ("sarki", "Şarkı"yı bulur). Bir sonuca basınca sonuç listesi o videodan başlayarak oynar. ✕ önce yazıyı siler, ikinci basışta aramayı kapatır; geri tuşu da kapatır.
- **Görünüm:** sağ üstteki **Görünüm** düğmesi sırayla **Küçük / Orta / Büyük / Liste** arasında geçer. İlk üçü küçük resimli ızgara, **Liste** yukarıdan aşağı satırlar (solda resim, ortada ad, sağda ⋮). Ayar tektir; video, müzik, klasörler, klasör içleri, Tüm şarkılar ve Tüm videolar aynı görünümü kullanır.
- **Dosya yönetimi:** videonun ⋮ düğmesi ya da basılı tutma ile **Adını değiştir** ve **Sil**. Silmeden önce **"Video silinsin mi?"** diye sorulur.
- **Klasör silme:** klasöre basılı tutunca seçilir, başka klasörler dokunarak eklenir. Üstteki çubukta **🗑 Sil** önce klasör adlarını ve silinecek dosya sayısını gösterip onay ister. Klasör boşalırsa kendisi de kaldırılır; içinde başka dosyalar kalırsa klasör durur ve bu söylenir.
- **Hafıza:** her videonun kaldığı yer 5 saniyede bir ve her duraklatmada kaydedilir. Son liste, listedeki yer, karışık sıra ve o turda çalınanlar da saklanır. Video sekmesinin altındaki **En son çalınan** şeridi (önizleme resmi, ad, kalınan süre, liste sırası) tek dokunuşla kaldığın yerden sürdürür.
- **Kesintiden sonra devam:** Android oynatıcı ekranını kapatıp yeniden kurarsa (ör. Tesla'da ses Bluetooth'a alınıp tarayıcıya geri verildiğinde) video, ekranın ilk açıldığı videoya dönmez; en son çalan videodan, kaldığı saniyeden ve aynı karışık sıradan devam eder. Giriş cihazı, klavye ve gece modu değişikliklerinde ekran zaten yeniden kurulmaz, video takılmadan sürer.
- **Oynatma:** oynat/duraklat, ±10 sn, önceki/sonraki ve sarma çubuğu. Sarma çubuğu müzikteki gibidir: parmakla tutulunca kalınlaşır ve parmağı izler, bırakılan yerden oynar ve tekrar incelir. Tuşlar araç ekranında rahat dokunulacak büyüklükte, beyaz çizim ikonlar. Hız 0,5x ile 2x arasında.
- **Sayaç:** üstte kaçıncı video olduğu yazar (**190 / 504**). Karışık oynarken önce bu turda kaçıncı oynatılan olduğu, parantez içinde de videonun listedeki yeri yazar: **23 (190/504)**.
- **Liste sonu:** listenin son videosundayken **sonraki**ye basılırsa (karıştırma ve tekrar kapalıyken) oynatma durur, **Liste bitti** yazar ve listenin ilk videosu duraklatılmış olarak gelir.
- **Dokunma hareketleri:**
  - Yatay kaydırma ile sarma: hedef süre, atlama miktarı ve videonun bitmesine kalan süre görünür; parmağı bırakınca oraya gider. Ekranın tam genişliği videonun tamamı kadardır (en az 3, en fazla 30 dakika).
  - Dikey kaydırma ile ses.
  - Kenarlara çift dokunuş ±10 sn sarar, ortaya çift dokunuş oynatır/duraklatır.
  - Kilit tuşu dokunuşları kapatır.
- **Liste paneli:** sağ kenardan kaydırarak açılır ve ekranın üçte biri genişliğindedir. 30 saniye ekrana dokunulmazsa kendiliğinden kapanır. Şimdi çalan ve sıradaki videolar işaretlidir.
  - **••• (her satırın sağ üstünde):** **Adını değiştir** ve **Sil**. Çalan videonun adı değişirse video yeni adıyla baştan başlar. Silmeden önce sorulur; video karttan silinir ve listeden çıkar. Çalan video silinirse sıradaki başlar. Listenin sonundaysa ve tekrar kapalıysa ilk video duraklatılmış olarak gelir; liste boşalırsa oynatıcı kapanır.
  - **Karıştır:** sürekli karıştırır ve bir turda aynı video iki kez gelmez.
  - **Tekrar:** Kapalı / Liste / Tek.
  - **Baş/son 10 sn atla.**
  - **Mix geçiş:** iki oynatıcıyla 4 saniyelik görüntü ve ses geçişi yapar.
- **Tam ekran:** Android çubukları ve kontroller gizlenir; ekrana dokununca kontroller videonun üstünde açılır, sağ alttaki ikon tam ekrandan çıkarır.
- **Süre okuma:** parçalı (fragmented) MP4 dosyalarında MediaStore süreyi 0 gösterir. Oynatıcı bu süreyi dosyanın kendisinden okur (ör. YouTube indirmeleri).
- **Ekolayzır:** oynatıcıdaki **🎛 Ekolayzır** düğmesi, müzikle ortak olan ekolayzırı açar. Ekolayzırdayken video duraklamaz.
- **Odak:** başka bir çalar başlarsa oynatıcı kendini duraklatır.

### Müzik

- **Kitaplık:** başlıktaki **📁 Klasörler | 🎵 Tüm şarkılar** seçicisiyle iki görünüm arasında geçilir; seçim hatırlanır.
  - **Klasörler:** klasörler albüm kapaklarıyla gösterilir. Klasörün içinde şarkılar dosya adı sırasıyla (çoğu albümde parça sırası) listelenir.
  - **Tüm şarkılar:** kitaplıktaki bütün şarkılar dosya adına göre (Türkçe alfabe sırası) yukarıdan aşağı. Bir şarkıya basınca o şarkıdan başlayarak liste sırayla çalar. Sağda hızlı kaydırma tutamacı var.
  - Her iki görünüm de klasör içleri de **Görünüm** ayarına uyar: Küçük / Orta / Büyük kare kapaklı kartlar, **Liste** satırlar.
  - **Şarkı adı dosya adıdır** (uzantısız). Altındaki satırda sanatçı görünür: dosya adındaki " - " işaretinden önceki kısım, yoksa dosyanın etiketi. Kapakta süre ve kaldığı yeri gösteren ince çizgi var; çalan şarkı yeşil ve **▶ Şimdi çalıyor** yazılı. Kapağı olmayan şarkıda ♪ görünür.
- **Arama:** **🔍 Ara** müzik sekmesinde bütün şarkılarda şarkı adı, sanatçı, albüm ve klasör adına göre arar. Video ve müzik aramaları birbirinden ayrıdır: sekme değiştirince her sekmenin kendi araması geri gelir. Sonuca basınca sonuç listesi o şarkıdan başlayarak sırayla çalar.
- **Klasör içinde arama:** video ve müzik klasörlerinin üst çubuğunda da **🔍 Ara** var ve yalnızca açık klasörde arar (videoda ad; müzikte ad, sanatçı, albüm). Yanında kaç sonuç olduğu yazar (ör. **3 / 25 şarkı**). Arama açıkken bir sonuca basmak, **▶ Sırayla çal** ve **🔀 Karışık başlat** yalnızca bulunanları çalar. ✕ ya da geri tuşu aramayı kapatıp klasörün tamamını geri getirir.
- **Dosya yönetimi:** şarkının ⋮ düğmesi ya da basılı tutma ile **Adını değiştir** ve **Sil** (önce **"Şarkı silinsin mi?"** diye sorulur). Kitaplıkta çalan şarkı silinemez; çalma listesi panelindeki **•••** ile silinebilir (oynatıcı sıradakine geçer). Klasörler de video tarafındaki gibi seçilip silinebilir; çalan şarkı seçilen klasördeyse silme başlamaz.
- **Başlatma:**
  - Klasörün içinde **▶ Sırayla çal** ve **🔀 Karışık başlat** (daha önce çalınmamış rastgele bir şarkıdan başlar).
  - Açılış ekranında **🔀 Karışık çal** (tüm şarkılar).
  - Bir klasöre basılı tutunca seçim açılır; birden çok klasör seçilip birlikte sırayla ya da karışık çalınabilir, ya da silinebilir.
- **Arka planda çalma:** müzik bir ön plan hizmetinde çalar; ekrandan çıkınca ya da başka bir uygulama açılınca durmaz. Uygulama son uygulamalar ekranından kapatılınca müzik durur, kaldığı yer kaydedilir ve bildirim kalkar.
- **Çalma ekranı:**
  - Büyük kapak, şarkı adı, sanatçı ve albüm. Geniş ekranda kapak yanda, dar ekranda üstte durur. Basık ekranda (araç ekranı) yazılar kesilmeden sığar, tuşların boyu kalan yere göre ayarlanır.
  - Kaçıncı şarkı olduğu görünür: **Şarkı 3 / 25** (klasörde, seçilen klasörlerde ve tüm şarkılarda). Karışık çalarken önce bu turda kaçıncı çalınan olduğu, parantez içinde de şarkının listedeki (ada göre) yeri yazar: **Şarkı 23 (190/504)**. Video oynatıcının sayacı, alt çubuk ve "En son çalınan" şeridi de aynı biçimi kullanır.
  - Winamp tarzı **frekans çubukları** şarkıyla birlikte oynar; mikrofon izni gerekmez. Şarkı arka planda parça parça taranır: çubuklar şarkının bütünü beklenmeden, çalan yerden birkaç saniye içinde başlar; kaldığı yerden devam edilen şarkıda da öyle. Tarama sonucu saklanır. Basık ekranda çubuklar kapağın üstünde durur.
  - Büyük tuşlar: önceki, −10 sn, oynat/duraklat, +10 sn, sonraki.
  - **İlerleme çubuğu:** parmakla tutulunca kalınlaşır ve parmağı izler; bırakılan yerden çalar ve tekrar incelir.
  - **Liste sonu:** son şarkıdayken **sonraki**ye basılırsa (karıştırma ve tekrar kapalıyken) müzik durur, **Liste bitti** yazar ve listenin ilk şarkısı duraklatılmış olarak gelir.
  - **Elle sarma:** ekranda yatay kaydırınca hedef süre, atlama miktarı ve kalan süre görünür; parmak kalkınca oraya gider.
- **Liste paneli:** sağ kenardan kaydırarak ya da **☰ Liste** tuşuyla açılır, ekranın tam üçte biri genişliğindedir. Tuşları video panelindekiyle aynı boydadır. 30 saniye ekrana dokunulmazsa kendiliğinden kapanır. Şimdi çalan, sıradaki ve çalınmış şarkılar işaretlidir; dokunulan şarkı çalar.
  - **Karıştır:** her basışta kalan şarkıları yeniden karıştırır; bir turda aynı şarkı iki kez gelmez. **Sırayla** listenin kendi sırasına döner.
  - **Tekrar:** Kapalı / Liste / Tek.
  - **Mix geçiş:** iki oynatıcıyla 4 saniyelik ses geçişi.
  - **Baş/son 10 sn atla** (40 saniyeden kısa şarkılar baştan sona çalar).
  - **Sessizi atla:** şarkının başındaki (0,5 sn'den uzun), ortasındaki (2 sn'den uzun) ve sonundaki sessizlik atlanır. Her şarkı bir kez taranır, sonuç saklanır; 20 dakikadan uzun dosyalar taranmaz.
  - **••• (her satırın sağ üstünde):** **Adını değiştir** ve **Sil**, çalan şarkı için de. Çalan şarkının adı değişirse şarkı yeni adıyla baştan başlar. Silmeden önce sorulur; şarkı karttan silinir ve listeden çıkar. Çalan şarkı silinirse sıradaki başlar.
  - **Çalınanlar:** çalınan şarkılar, aynı liste yeniden açılsa da **Temizle**'ye basılana kadar (ya da her şarkı çalınana kadar) kayıtlı kalır; karıştırma onları getirmez.
- **Alt çubuk:** müzik çalarken kitaplık ekranlarının altında kapak, şarkı adı, sıra (3 / 25), oynat/duraklat ve sonraki tuşu görünür. Kapağın üstünde 3 küçük çubuk rastgele inip kalkar ve şarkının çaldığını gösterir; müzik duraklayınca kaybolur. Uygulama kapanmışsa ya da müzik durmuşsa yarım kalan şarkı burada **Kaldığın yerden devam** olarak çıkar; tek dokunuşla sürer.
- **Her sekmenin kendi şeridi:** Müzik sekmesinin altında son şarkı, Video sekmesinin altında son video durur; birini başlatmak ötekinin şeridini silmez. Video sekmesindeyken müzik çalıyorsa alt kısım ikiye bölünür: solda **En son çalınan** (son video), sağda **Şuan çalan** (müzik). Sol tarafa basılırsa müzik durur ve video başlar; videodan çıkınca müzik durmuş kalır.
- **Hafıza:** son liste, listedeki yer, karışık sıra, çalınanlar ve çalan şarkının kaldığı yer saklanır. Müzik ayarları videonunkilerden ayrıdır.
- **Medya oturumu:** başlık, sanatçı, albüm, süre, konum ve kapak yayınlanır; araçtan gelen komutlar doğrudan oynatıcıya gider.
- **Tek oturum:** video ve müzik aynı anda çalmaz. Biri başlayınca öteki duraklar ve oturumunu kapatır, böylece aracın kartı hep çalanı gösterir.

### Açılışta tarama (ortak)

- Uygulama açılınca liste hemen gelir; arkada cihazın belleği, SD kart ve takılı USB bellekler yeniden taranır. Eklenen, silinen, adı değişen ve başka klasöre taşınan dosyalar bulunursa liste kendiliğinden yenilenir ve kısaca bildirilir (ör. **Kitaplık güncellendi: 3 yeni, 1 silinen**).
- Uygulama dışında adı ya da yeri değişen dosyanın kaldığı yer ve son listedeki sırası korunur (dosya boyutu ve tarihinden tanınır). Silinen dosyalar son listeden çıkar.
- Takılı olmayan kartın dosyaları silinmiş sayılmaz.

### Ekolayzır (ortak)

- **Tek ayar, iki taraf:** müzik ve video aynı ekolayzır ayarını kullanır; birinde yapılan değişiklik ötekinde de anında geçerlidir (Mix geçişte de).
- **Aç/kapat** düğmesi üst çubukta. Kapalıyken hazır ayarlar, Bass/Tiz ve bantlar soluk görünür ve değiştirilemez.
- **Hazır ayarlar** açılır listeden seçilir: Normal, Pop, Rock, Caz, Klasik, Dans, Hip Hop, Heavy Metal, Halk, Düz. Bir bant elle değiştirilince **Özel** ayara geçilir; **Sıfırla** düz ayara döner.
- **Bass** ve **Tiz** yatay sürgülerdir; ortası 0, sola eksi, sağa artı.
- **Hz bantları** dikey sürgülerdir: ortada 0, yukarı artı, aşağı eksi; her bandın değeri dB olarak üstünde yazar.
- Ayarlar saklanır.

### Ayarlar

- Üst çubuktaki **⚙ Ayarlar** düğmesi (açılış ekranında ve klasörlerde) ayarlar ekranını açar.
- **Dil:** **Türkçe** ya da **English**. Bütün ekranlar, uyarılar, onay pencereleri ve müzik bildirimindeki tuşlar seçilen dilde yazar; seçim saklanır. Ayarlar ekranı hemen, arkadaki ekranlar geri dönüldüğünde yeni dille yeniden çizilir. Dosya ve klasör adları olduğu gibi kalır.
- **Görünüm ve renkler:** **🎨 Tema** tema ekranını açar (aşağıda).
- **Hakkında:** sürüm numarası, kısa tanıtım ve projenin GitHub bağlantısı (dokununca tarayıcıda açılır; tarayıcı yoksa adres ekranda yazılı kalır).

### Tema

- **⚙ Ayarlar → 🎨 Tema** tema ekranını açar.
- **Hazır temalar:** Turkuaz (varsayılan), Okyanus, Mor, Gün batımı, Yakut, Orman, Gece (tam siyah), Grafit.
- **Renkler tek tek:** vurgu rengi (seçili yazılar, ilerleme çizgisi), buton rengi (büyük düğmeler, etkin sekme), tuş rengi (oynat, duraklat, önceki, sonraki, ±10), arka plan, üst çubuk ve paneller, kartlar.
- **Köşeler:** Keskin / Az / Normal / Yuvarlak.
- Yandaki önizleme her değişikliği anında gösterir; **Varsayılana dön** ilk temaya döndürür. Seçim saklanır, açık ekranlar geri dönüldüğünde yeni renklerle yeniden çizilir.
- Arka plan seçenekleri koyu tonlardır (yazılar açık renk). Frekans çubuklarının ve silme düğmelerinin renkleri sabittir.

## Gereksinimler

- Android 10 (API 29) veya üstü; Tesla Android Pi üzerinde Android 14
- Android 13 ve üstünde `READ_MEDIA_VIDEO` ve `READ_MEDIA_AUDIO`, öncesinde `READ_EXTERNAL_STORAGE` izni (ilk açılışta istenir)
- Müzik için ön plan hizmeti ve ekolayzır izinleri (`FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `MODIFY_AUDIO_SETTINGS`); kullanıcıya sorulmaz
- Dosya silme ve yeniden adlandırma için **Tüm dosyalara erişim** (`MANAGE_EXTERNAL_STORAGE`). İzin yoksa ilk denemede ayar ekranı önerilir. SD karttaki dosyalar MediaStore üzerinden yeniden adlandırılamadığı için doğrudan dosya üzerinden yeniden adlandırılıp yeniden taranır.

## Derleme

Gradle gerekmez; derleme doğrudan Android SDK araçlarıyla yapılır.

Gerekenler:
- Android SDK, `build-tools` 34 ve `platforms/android-34`
- JDK 17

```sh
ANDROID_SDK=/yol/Android/Sdk sh build.sh        # build/oynatici.apk
sh build.sh kur                                 # derler ve adb ile kurar
```

İlk derlemede yerel bir imza anahtarı (`imza.keystore`) oluşturulur. Bu anahtar depoya eklenmez. Güncellemeleri kurabilmek için aynı anahtarı saklaman gerekir.

## Kod yapısı

| Dosya | Görev |
|---|---|
| `MainActivity.java` | Açılış ekranı: Video / Müzik seçici, Klasörler / Tüm şarkılar / Tüm videolar, arama, En son çalınan şeridi, çoklu klasör seçimi (çal / sil), karışık çal |
| `FolderActivity.java` | Klasördeki videolar ya da şarkılar (Görünüm'e göre kart ya da satır; Sırayla çal / Karışık başlat; klasör içinde arama) |
| `Arama.java` | Ortak arama: 🔍 Ara tuşu, arama kutusu ve Türkçe harfsiz eşleştirme |
| `Dosya.java` | Dosya yönetimi: adını değiştir, sil (onaylı), klasör silme, erişim izni |
| `PlayerActivity.java` | Video oynatıcı, medya oturumu, mix, panel, hareketler |
| `MusicService.java` | Müzik çalar: ön plan hizmeti, medya oturumu, mix, atlamalar, bildirim |
| `MusicActivity.java` | Müzik çalma ekranı, kaydırma hareketleri ve sağdan açılan liste paneli |
| `EqActivity.java`, `Ekolayzir.java` | Ortak ekolayzır ekranı ve ayarı; açılır listeden hazır ayarlar, Bass/Tiz ve dikey bantlar |
| `Surgu.java` | Ortası 0 olan dikey/yatay sürgü (ekolayzır) |
| `Sessiz.java` | Şarkıyı parça parça çözüp sessiz yerleri ve frekans çubuklarını çıkarır (çalan yerden başlar, önbellekli) |
| `Spektrum.java` | Winamp tarzı frekans çubukları |
| `Cubuk.java` | Tutulunca kalınlaşan ilerleme çubuğu |
| `MiniBar.java` | Kitaplık ekranlarının altındaki çalan / yarım kalan şarkı çubuğu ("Şuan çalan") |
| `Dans.java` | Alt çubukta kapağın üstündeki 3 oynayan çubuk |
| `Sira.java` | Müzik için çalma sırası: karıştır, tekrar ve çalınanlar |
| `Oturum.java` | Video ile müzik arasında medya oturumu devri |
| `VideoStore.java`, `MusicStore.java` | MediaStore sorguları |
| `Tarama.java` | Açılışta tarama: yeni, silinen, adı/yeri değişen dosyalar; hafızayı yeni kayda taşır |
| `Mp4Duration.java` | MP4 süresi: `mvhd` ve parçalı dosyalar için `moof`/`tfdt`/`trun` |
| `Thumbs.java` | Küçük resimler ve albüm kapakları (arka planda, bellek önbellekli) |
| `AyarlarActivity.java` | Ayarlar ekranı: dil, tema, hakkında (GitHub bağlantısı) |
| `Dil.java` | Dil seçimi ve Türkçe → İngilizce çeviri tablosu; sayılar için tekil/çoğul ("1 song", "5 songs") |
| `Tema.java`, `TemaActivity.java`, `Uygulama.java` | Renk teması: hazır temalar, renk seçenekleri, köşeler, tema ekranı; açılışta kayıtlı temayı ve dili yükler |
| `Cards.java`, `Icon.java`, `Ui.java` | Kartlar ve liste satırları, Görünüm düğmesi, ikonlar, renkler ve kalıcı ayarlar |

---

## English

The current version of [Video Oynatıcı](https://github.com/sequell/tesla-android-video-oynatici) (video only, 1.7), now with music, a shared equalizer, file management, colour themes and search. A ready-made APK is under [Releases](../../releases).

An open-source Android video and music player for [Tesla Android](https://teslaandroid.com) on a Raspberry Pi, built for use on the car's screen. It publishes a complete media session (title, duration, position, playback state, artwork), so the car's media card and other controllers stay in sync and can play, pause, seek and skip.

Features:
- Turkish or English interface, chosen under ⚙ Ayarlar / Settings, which also holds the colour theme and an About section with this repository's link
- Remembered positions, playlist and shuffle order; when Android rebuilds the player screen (e.g. the car's audio switched to Bluetooth and back) the video continues from the last one played, not the one the screen was first opened with
- Search: one for videos and one for songs (name, artist, album, folder), each kept separately, and inside each folder; any word order, and Turkish letters also match their plain form
- Continuous shuffle that does not repeat a video within a round; "Karışık çal" shuffles every video (or song) from a random one
- Folders / all videos (and folders / all songs) views, with the total count
- Rename or delete straight from the play list panel ("•••"), also the item playing: a renamed item restarts under its new name, a deleted one is skipped to the next
- "Next" on the last item of a list that does not repeat stops, says "Liste bitti" and shows the first item paused
- Shuffled counter "23 (190/504)": played this round, then the place in the list
- Progress line that grows thick while held, for videos and songs
- Repeat off / list / one
- Optional intro/outro skip
- Cross-fade ("mix") between videos
- Swipe to seek, swipe for volume, lock, speed control and a full-screen mode
- Reads the length of fragmented MP4 files from the file itself
- Music: album covers, background playback in a foreground service, play a folder in order or shuffled, several folders together, or all songs shuffled
- Music screen with large buttons, "song 3 / 25", Winamp-style frequency bars (from a scan of the file that starts where the song plays, so they appear within seconds; no microphone permission), a progress line that thickens while held, and swipe to seek
- Music library as folders or as one list of all songs; song names are the file names, with the artist below
- View switch for every list: small / medium / large cards or a list
- The storage is checked each time the app is opened: added, deleted, renamed and moved files are picked up, and a renamed or moved file keeps its position
- Closing the app from the recent apps ends the music and removes its notification
- Rename and delete songs and videos (with confirmation); delete chosen folders
- Right-edge list panel (a third of the screen, closes itself after 30 s without a touch): reshuffle on every press, repeat, cross-fade, intro/outro skip, silence skip, and played songs kept until cleared
- One equalizer shared by music and video: on/off (everything locked while off), presets from a drop-down list, bass and treble, vertical per-band sliders with zero in the middle
- Colour themes: ready-made themes, or pick the accent, button, key, background, bar and card colours one by one, and the corners (sharp to round), with a live preview
- Bottom strips: the last video on the video tab, the last song on the music tab; while music plays on the video tab, "last played" and "now playing" side by side, with three bouncing bars on the cover
- One media session shared with the video side: only one of them plays at a time

Runs on Android 10 and later (Android 14 on the Pi). To build, run `build.sh`. It needs Android SDK 34 and JDK 17; Gradle is not required.

Not affiliated with Tesla, Inc. or the Tesla Android project.

## Lisans

[MIT](LICENSE)
