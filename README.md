# Video Oynatıcı

Raspberry Pi üzerinde çalışan [Tesla Android](https://teslaandroid.com) için yazılmış, araç ekranında kullanılmak üzere tasarlanmış açık kaynaklı bir Android video oynatıcı.

Asıl amacı, Android'in medya oturumunu (başlık, süre, anlık konum, oynuyor/duraklatıldı bilgisi ve kapak resmi) eksiksiz yayınlamak. Böylece aracın medya kartı ile tabletteki çubuk her zaman videoyla aynı yerde durur. Sarma, duraklatma ve önceki/sonraki komutları araçtan da tabletten de doğrudan oynatıcıya gider. Bazı video oynatıcılar video modunda bu oturumu boş bıraktığı için bu mümkün olmuyordu.

> Tesla, Inc. veya Tesla Android projesiyle resmî bir bağı yoktur.

## Özellikler

- **Kitaplık:** klasörler ve videolar küçük resimli ızgarada. Küçük resim boyutu üç kademeli (Küçük / Orta / Büyük). Her videoda süre rozeti ve izlenen kısmı gösteren çizgi var.
- **Hafıza:** her videonun kaldığı yer 5 saniyede bir ve her duraklatmada kaydedilir. Son liste, listedeki yer, karışık sıra ve o turda çalınanlar da saklanır. Ana ekrandaki **Devam et** kartı tek dokunuşla kaldığın yerden sürdürür.
- **Oynatma:** oynat/duraklat, ±10 sn, önceki/sonraki ve sarma çubuğu. Tuşlar araç ekranında rahat dokunulacak büyüklükte, beyaz çizim ikonlar. Hız 0,5x ile 2x arasında.
- **Dokunma hareketleri:**
  - Yatay kaydırma ile sarma: hedef süre, atlama miktarı ve videonun bitmesine kalan süre görünür; parmağı bırakınca oraya gider.
  - Dikey kaydırma ile ses.
  - Kenarlara çift dokunuş ±10 sn sarar, ortaya çift dokunuş oynatır/duraklatır.
  - Kilit tuşu dokunuşları kapatır.
- **Liste paneli:** sağ kenardan kaydırarak açılır ve ekranın üçte biri genişliğindedir. Şimdi çalan ve sıradaki videolar işaretlidir.
  - **Karıştır:** sürekli karıştırır ve bir turda aynı video iki kez gelmez.
  - **Tekrar:** Kapalı / Liste / Tek.
  - **Baş/son 10 sn atla.**
  - **Mix geçiş:** iki oynatıcıyla 4 saniyelik görüntü ve ses geçişi yapar.
- **Tam ekran:** Android çubukları ve kontroller gizlenir; ekrana dokununca kontroller videonun üstünde açılır, sağ alttaki ikon tam ekrandan çıkarır.
- **Süre okuma:** parçalı (fragmented) MP4 dosyalarında MediaStore süreyi 0 gösterir. Oynatıcı bu süreyi dosyanın kendisinden okur (ör. YouTube indirmeleri).
- **Odak:** başka bir çalar başlarsa oynatıcı kendini duraklatır.

## Gereksinimler

- Android 14 (API 34)
- `READ_MEDIA_VIDEO` izni (ilk açılışta istenir)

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
| `MainActivity.java` | Açılış ekranı: Devam et kartı ve klasörler |
| `FolderActivity.java` | Klasördeki videolar |
| `PlayerActivity.java` | Oynatıcı, medya oturumu, mix, panel, hareketler |
| `VideoStore.java` | MediaStore sorguları |
| `Mp4Duration.java` | MP4 süresi: `mvhd` ve parçalı dosyalar için `moof`/`tfdt`/`trun` |
| `Thumbs.java` | Küçük resimler (arka planda, bellek önbellekli) |
| `Cards.java`, `Icon.java`, `Ui.java` | Görünüm parçaları, ikonlar, renkler ve kalıcı ayarlar |

---

## English

An open-source Android video player for [Tesla Android](https://teslaandroid.com) on a Raspberry Pi, built for use on the car's screen. It publishes a complete media session (title, duration, position, playback state, artwork), so the car's media card and other controllers stay in sync and can play, pause, seek and skip.

Features:
- Remembered positions, playlist and shuffle order
- Continuous shuffle that does not repeat a video within a round
- Repeat off / list / one
- Optional intro/outro skip
- Cross-fade ("mix") between videos
- Swipe to seek, swipe for volume, lock, speed control and a full-screen mode
- Reads the length of fragmented MP4 files from the file itself

To build, run `build.sh`. It needs Android SDK 34 and JDK 17; Gradle is not required.

Not affiliated with Tesla, Inc. or the Tesla Android project.

## Lisans

[MIT](LICENSE)
