package com.teslaandroid.oynatici;

import android.content.Context;
import java.util.HashMap;
import java.util.Locale;

/**
 * The app's language: Turkish (as written in the code) or English, chosen
 * under ⚙ Ayarlar / Settings. Every text on the screen goes through t():
 * the Turkish text is the key, and in English its translation is returned
 * (a text missing from the table stays Turkish rather than empty). Texts with
 * numbers or names in them use a format with %s / %d (f()), counts use n().
 * Loaded when the app starts (Uygulama); a change builds the screens again.
 */
final class Dil {
  private Dil() {}

  private static final String KEY = "dil";
  static boolean en;

  static void load(Context c) {
    en = "en".equals(c.getSharedPreferences("hafiza", Context.MODE_PRIVATE).getString(KEY, "tr"));
  }

  static void set(Context c, boolean english) {
    en = english;
    c.getSharedPreferences("hafiza", Context.MODE_PRIVATE).edit()
        .putString(KEY, english ? "en" : "tr").apply();
  }

  /** The text in the chosen language. */
  static String t(String tr) {
    if (!en || tr == null) return tr;
    String e = EN.get(tr);
    return e == null ? tr : e;
  }

  /** A text with numbers or names: the Turkish format is the key. */
  static String f(String trFormat, Object... args) {
    return String.format(Locale.ROOT, t(trFormat), args);
  }

  /** "5 şarkı" / "5 songs", "1 song": `noun` is şarkı, video or klasör. */
  static String n(long count, String noun) {
    if (!en) return count + " " + noun;
    String one, many;
    switch (noun) {
      case "şarkı": one = "song"; many = "songs"; break;
      case "video": one = "video"; many = "videos"; break;
      case "klasör": one = "folder"; many = "folders"; break;
      default: return count + " " + t(noun);
    }
    return count + " " + (count == 1 ? one : many);
  }

  /**
   * A list's name as saved ("Tüm şarkılar", "Arama: aşk", "3 klasör", or a folder's
   * own name), in the chosen language. A folder's name is left as it is.
   */
  static String list(String name) {
    if (!en || name == null) return name;
    if (name.equals("Tüm şarkılar") || name.equals("Tüm videolar")) return t(name);
    if (name.startsWith("Arama: ")) return "Search: " + name.substring(7);
    if (name.matches("\\d+ klasör")) return n(Long.parseLong(name.substring(0, name.indexOf(' '))), "klasör");
    return name;
  }

  private static final HashMap<String, String> EN = new HashMap<>();

  private static void e(String tr, String en) {
    EN.put(tr, en);
  }

  static {
    // Settings and about
    e("⚙  Ayarlar", "⚙  Settings");
    e("Ayarlar", "Settings");
    e("Dil", "Language");
    e("Uygulamanın yazıları", "The app's texts");
    e("Görünüm ve renkler", "Look and colours");
    e("Renkler ve köşeler", "Colours and corners");
    e("Hakkında", "About");
    e("Sürüm %s", "Version %s");
    e("Tesla Android için açık kaynaklı video ve müzik oynatıcı. Başlık, süre, konum ve kapağı "
        + "Tesla'nın medya kartına eksiksiz verir.",
        "An open-source video and music player for Tesla Android. It gives the title, length, "
        + "position and cover to the Tesla media card in full.");
    e("Kaynak kod ve yeni sürümler (GitHub):", "Source code and new versions (GitHub):");
    e("Bağlantı açılamadı. Adres yukarıda yazılı.", "The link could not be opened. The address is written above.");
    e("Lisans: MIT. Tesla, Inc. veya Tesla Android projesiyle resmî bir bağı yoktur.",
        "Licence: MIT. Not affiliated with Tesla, Inc. or the Tesla Android project.");

    // Top bar, tabs, library
    e("🔍  Ara", "🔍  Search");
    e("🎨  Tema", "🎨  Theme");
    e("Görünüm: %s", "View: %s");
    e("Küçük", "Small");
    e("Orta", "Medium");
    e("Büyük", "Large");
    e("Liste", "List");
    e("Klasörler", "Folders");
    e("📁  Klasörler", "📁  Folders");
    e("🎵  Tüm şarkılar", "🎵  All songs");
    e("🎬  Tüm videolar", "🎬  All videos");
    e("Tüm şarkılar", "All songs");
    e("Tüm videolar", "All videos");
    e("🎬  Video", "🎬  Video");
    e("🎵  Müzik", "🎵  Music");
    e("Birden çok klasör için basılı tutun", "Hold to choose several folders");
    e("Silmek için klasöre basılı tutun", "Hold a folder to delete it");
    e("🔀  Karışık çal", "🔀  Shuffle all");
    e("▶  Sırayla çal", "▶  Play in order");
    e("🔀  Karışık başlat", "🔀  Shuffle");
    e("🗑  Sil", "🗑  Delete");
    e("✓  Seçildi  ·  %s", "✓  Chosen  ·  %s");
    e("%s  ·  %s", "%s  ·  %s");
    e("▶  Şimdi çalıyor", "▶  Now playing");
    e("▶  Şimdi oynuyor", "▶  Now playing");
    e("Şarkıları göstermek için izin gerekiyor.", "Permission is needed to show the songs.");
    e("Videoları göstermek için izin gerekiyor.", "Permission is needed to show the videos.");
    e("Hiç şarkı bulunamadı.", "No songs found.");
    e("Hiç video bulunamadı.", "No videos found.");
    e("Şarkı, sanatçı, albüm ya da klasör ara", "Search songs, artists, albums or folders");
    e("Video ya da klasör ara", "Search videos or folders");
    e("Bu klasörde şarkı, sanatçı ya da albüm ara", "Search songs, artists or albums in this folder");
    e("Bu klasörde video ara", "Search videos in this folder");
    e("En son çalınan", "Last played");
    e("Şuan çalan", "Now playing");
    e("▶  Kaldığın yerden devam", "▶  Continue where you left off");

    // The check at opening
    e("Kitaplık güncellendi: %s", "Library updated: %s");
    e("%s yeni", "%s new");
    e("%s silinen", "%s deleted");
    e("%s adı/yeri değişen", "%s renamed or moved");

    // Files
    e("Bu dosya yönetilemiyor.", "This file cannot be managed.");
    e("✏  Adını değiştir", "✏  Rename");
    e("Vazgeç", "Cancel");
    e("İzin gerekiyor", "Permission needed");
    e("Dosyaları silmek ve adlarını değiştirmek için uygulamaya \"Tüm dosyalara erişim\" izni "
        + "verilmeli. Açılan ayarda izni açıp geri dönün.",
        "To delete and rename files the app needs the \"All files access\" permission. "
        + "Turn it on in the setting that opens, then come back.");
    e("İzin ayarını aç", "Open the permission setting");
    e("Çalan şarkı silinemez. Önce başka bir şarkıya geçin.",
        "The song playing cannot be deleted. Switch to another song first.");
    e("Şarkı silinsin mi?", "Delete the song?");
    e("Video silinsin mi?", "Delete the video?");
    e("\"%s\" karttan kalıcı olarak silinecek. Bu geri alınamaz.",
        "\"%s\" will be deleted from the card for good. This cannot be undone.");
    e("🗑  Evet, sil", "🗑  Yes, delete");
    e("Silindi.", "Deleted.");
    e("Silinemedi.", "Could not be deleted.");
    e("Çalan şarkı \"%s\" klasöründe. Önce başka bir şarkıya geçin.",
        "The song playing is in the \"%s\" folder. Switch to another song first.");
    e("•  … ve %s daha", "•  … and %s more");
    e("Klasör silinsin mi?", "Delete the folder?");
    e("%s silinsin mi?", "Delete %s?");
    e("İçlerindeki %s karttan kalıcı olarak silinecek. Bu geri alınamaz.",
        "The %s in them will be deleted from the card for good. This cannot be undone.");
    e("🗑  Evet, %s sil", "🗑  Yes, delete %s");
    e("Siliniyor…", "Deleting…");
    e("Silindi", "Deleted");
    e("Bir kısmı silinemedi", "Some could not be deleted");
    e("%s silindi.", "%s deleted.");
    e("%s silinemedi.", "%s could not be deleted.");
    e("Şu klasörlerde başka dosyalar kaldığı için klasörün kendisi silinmedi: %s.",
        "Other files are left in these folders, so the folders themselves were kept: %s.");
    e("Tamam", "OK");
    e("Yeni ad", "New name");
    e("Uzantı aynı kalır: %s", "The extension stays: %s");
    e("Adı değiştirildi.", "Renamed.");
    e("Kaydet", "Save");
    e("Ad boş olamaz.", "The name cannot be empty.");
    e("Ad şu işaretleri içeremez:  \\ / : * ? \" < > |", "The name cannot contain:  \\ / : * ? \" < > |");
    e("Ad nokta ile başlayamaz.", "The name cannot start with a dot.");
    e("Ad çok uzun.", "The name is too long.");
    e("Bu adda bir dosya zaten var.", "A file with this name already exists.");
    e("Adı değiştirilemedi.", "Could not be renamed.");

    // Players
    e("Yükleniyor…", "Loading…");
    e("Çalan şarkı yok", "No song playing");
    e("Liste bitti", "End of list");
    e("Şarkı %s", "Song %s");
    e("Şarkı %s  ·  karışık", "Song %s  ·  shuffled");
    e("🔀  Karıştır", "🔀  Shuffle");
    e("➡  Sırayla", "➡  In order");
    e("🎚  Mix geçiş", "🎚  Crossfade");
    e("⏭  Baş/son 10 sn atla", "⏭  Skip first/last 10 s");
    e("🔇  Sessizi atla", "🔇  Skip silence");
    e("Çalınan: %d / %d", "Played: %d / %d");
    e("Karıştırıldı", "Shuffled");
    e("🎛  Ekolayzır", "🎛  Equalizer");
    e("☰  Liste", "☰  List");
    e("Kalan %s", "Left %s");
    e("Çalma listesi", "Play list");
    e("Oynatma listesi", "Play list");
    e("Temizle", "Clear");
    e("Çalınanlar temizlendi", "Played list cleared");
    e("Sıradaki", "Up next");
    e("✓ Çalındı", "✓ Played");
    e("Tekrar: Kapalı", "Repeat: Off");
    e("Tekrar: Liste", "Repeat: All");
    e("Tekrar: Tek", "Repeat: One");
    e("Müzik", "Music");
    e("Şarkı bulunamadı", "Song not found");
    e("Şarkı", "Song");
    e("Çalınamadı: %s", "Could not play: %s");
    e("Önceki", "Previous");
    e("Duraklat", "Pause");
    e("Oynat", "Play");
    e("Sonraki", "Next");
    e("Video bulunamadı", "Video not found");
    e("Oynatılamadı: %s", "Could not play: %s");
    e("Karıştır açık", "Shuffle on");
    e("Karıştır kapalı", "Shuffle off");
    e("Baş/son 10 sn atlanır", "First/last 10 s skipped");
    e("Baş/son atlama kapalı", "First/last skip off");
    e("Mix geçiş açık", "Crossfade on");
    e("Mix geçiş kapalı", "Crossfade off");
    e("Hız %s", "Speed %s");
    e("🔒  Kilitli · açmak için dokun", "🔒  Locked · tap to unlock");
    e("−10 sn", "−10 s");
    e("+10 sn", "+10 s");
    e("Ses  %s / %s", "Volume  %s / %s");

    // Equalizer
    e("Ekolayzır", "Equalizer");
    e("Sıfırla", "Reset");
    e("Bu cihaz ekolayzırı desteklemiyor.", "This device does not support the equalizer.");
    e("Hazır ayar", "Preset");
    e("Ton", "Tone");
    e("Bass", "Bass");
    e("Tiz", "Treble");
    e("Bantlar  ·  elle oynatınca \"Özel\" olur", "Bands  ·  moved by hand it becomes \"Custom\"");
    e("✎  Özel", "✎  Custom");
    e("●  Açık", "●  On");
    e("○  Kapalı", "○  Off");

    // Theme
    e("Vurgu rengi", "Accent colour");
    e("Buton rengi", "Button colour");
    e("Tuş rengi", "Key colour");
    e("Arka plan", "Background");
    e("Üst çubuk ve paneller", "Top bar and panels");
    e("Kartlar", "Cards");
    e("Seçili yazılar, ilerleme çizgisi, etkin öğeler", "Selected texts, progress line, active items");
    e("Büyük düğmeler, etkin sekme", "Big buttons, active tab");
    e("Oynat, duraklat, önceki, sonraki simgeleri", "Play, pause, previous, next icons");
    e("Ekranların zemini", "The screens' background");
    e("Üst çubuk, alt çubuk, açılır paneller", "Top bar, bottom bar, sliding panels");
    e("Klasör, şarkı ve video kartları", "Folder, song and video cards");
    e("Turkuaz", "Turquoise");
    e("Okyanus", "Ocean");
    e("Mor", "Purple");
    e("Gün batımı", "Sunset");
    e("Yakut", "Ruby");
    e("Orman", "Forest");
    e("Gece", "Night");
    e("Grafit", "Graphite");
    e("Keskin", "Sharp");
    e("Az", "Slight");
    e("Normal", "Normal");
    e("Yuvarlak", "Round");
    e("Hazır temalar", "Ready-made themes");
    e("Köşeler", "Corners");
    e("Düğmelerin, kartların ve panellerin yuvarlaklığı", "How round buttons, cards and panels are");
    e("Varsayılana dön", "Back to default");
    e("Önizleme", "Preview");
    e("🎬 Video", "🎬 Video");
    e("🎵 Müzik", "🎵 Music");
    e("Görünüm", "View");
    e("Şarkı adı", "Song name");
  }
}
