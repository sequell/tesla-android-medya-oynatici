package com.teslaandroid.oynatici;

import android.app.Activity;
import android.app.Dialog;
import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;

/**
 * Managing a song or a video file: a new name, or deleting it (always asked
 * first). Both need "Tüm dosyalara erişim" (Android 11+): the files are on the
 * card and were not made by this app. With it, MediaStore renames and deletes
 * the file itself, and a renamed file keeps its id (and so its place, the
 * remembered position, the scanned bars).
 */
final class Dosya {
  private Dosya() {}

  private static final String BAD = "\\/:*?\"<>|";

  /** The choices for `v`; `changed` runs after a rename or a delete (to read the list again). */
  static void manage(Activity a, VideoStore.Video v, Runnable changed) {
    menu(a, v, () -> rename(a, v, path -> changed.run()),
        () -> confirmDelete(a, v, changed, false));
  }

  /** What the player's list panel is told after its "•••". */
  interface InList {
    /** The new name took; `now` is the file as MediaStore has it now (its id may be new). */
    void renamed(VideoStore.Video now);

    /** The file is gone from the card. */
    void deleted();
  }

  /**
   * The same choices from the player's list panel. Here the playing file may be
   * deleted too: the player moves on to the next one itself.
   */
  static void manageInList(Activity a, VideoStore.Video v, InList list) {
    menu(a, v, () -> rename(a, v, path -> reread(a, v, path, list)),
        () -> confirmDelete(a, v, list::deleted, true));
  }

  private static void menu(Activity a, VideoStore.Video v, Runnable rename, Runnable delete) {
    if (v.id < 0 || v.path == null) {
      Toast.makeText(a, "Bu dosya yönetilemiyor.", Toast.LENGTH_SHORT).show();
      return;
    }
    Dialog d = dialog(a);
    LinearLayout box = box(a, d);
    box.addView(heading(a, fileName(v)));
    box.addView(button(a, "✏  Adını değiştir", Ui.CARD, x -> {
      d.dismiss();
      if (allowed(a)) rename.run();
    }));
    box.addView(button(a, "🗑  Sil", Ui.CARD, x -> {
      d.dismiss();
      if (allowed(a)) delete.run();
    }));
    box.addView(button(a, "Vazgeç", Ui.SURFACE, x -> d.dismiss()));
    d.show();
  }

  /** The renamed file as MediaStore has it at `path`; a copy with the new name if it is not there. */
  private static void reread(Activity a, VideoStore.Video v, String path, InList list) {
    new Thread(() -> {
      java.util.List<VideoStore.Video> found = v.audio
          ? MusicStore.query(a, MediaStore.MediaColumns.DATA + "=?", new String[] {path})
          : VideoStore.query(a, MediaStore.MediaColumns.DATA + "=?", new String[] {path});
      VideoStore.Video now;
      if (!found.isEmpty()) {
        now = found.get(0);
      } else {
        now = copy(v);
        now.path = path;
        now.title = VideoStore.stripExtension(new File(path).getName());
      }
      a.runOnUiThread(() -> {
        if (!a.isDestroyed()) list.renamed(now);
      });
    }).start();
  }

  private static VideoStore.Video copy(VideoStore.Video v) {
    VideoStore.Video c = new VideoStore.Video();
    c.id = v.id;
    c.audio = v.audio;
    c.artist = v.artist;
    c.album = v.album;
    c.title = v.title;
    c.path = v.path;
    c.duration = v.duration;
    c.size = v.size;
    c.folder = v.folder;
    c.bucket = v.bucket;
    c.modified = v.modified;
    c.raw = v.raw;
    return c;
  }

  // --- the permission ------------------------------------------------------------

  /** True when the files may be changed; else says why and offers the setting. */
  private static boolean allowed(Activity a) {
    if (Environment.isExternalStorageManager()) return true;
    Dialog d = dialog(a);
    LinearLayout box = box(a, d);
    box.addView(heading(a, "İzin gerekiyor"));
    box.addView(text(a, "Dosyaları silmek ve adlarını değiştirmek için uygulamaya "
        + "\"Tüm dosyalara erişim\" izni verilmeli. Açılan ayarda izni açıp geri dönün."));
    box.addView(button(a, "İzin ayarını aç", Ui.ACCENT_DIM, x -> {
      d.dismiss();
      try {
        a.startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:" + a.getPackageName())));
      } catch (Exception e) {
        a.startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
      }
    }));
    box.addView(button(a, "Vazgeç", Ui.SURFACE, x -> d.dismiss()));
    d.show();
    return false;
  }

  // --- delete ------------------------------------------------------------------------

  /** `playingToo`: from the player's own list, which moves on when the playing file goes. */
  private static void confirmDelete(Activity a, VideoStore.Video v, Runnable changed,
      boolean playingToo) {
    MusicService s = MusicService.instance;
    if (!playingToo && s != null && s.song() != null && s.song().id == v.id) {
      Toast.makeText(a, "Çalan şarkı silinemez. Önce başka bir şarkıya geçin.", Toast.LENGTH_LONG).show();
      return;
    }
    Dialog d = dialog(a);
    LinearLayout box = box(a, d);
    box.addView(heading(a, (v.audio ? "Şarkı" : "Video") + " silinsin mi?"));
    box.addView(text(a, "\"" + fileName(v) + "\" karttan kalıcı olarak silinecek. Bu geri alınamaz."));
    box.addView(button(a, "🗑  Evet, sil", 0xFFB91C1C, x -> {
      d.dismiss();
      boolean ok = delete(a, v);
      Toast.makeText(a, ok ? "Silindi." : "Silinemedi.", Toast.LENGTH_SHORT).show();
      if (ok) changed.run();
    }));
    box.addView(button(a, "Vazgeç", Ui.SURFACE, x -> d.dismiss()));
    d.show();
  }

  private static boolean delete(Activity a, VideoStore.Video v) {
    File f = new File(v.path);
    try {
      a.getContentResolver().delete(v.uri(), null, null);
    } catch (Exception ignored) {
      // the file itself is tried below
    }
    if (f.exists()) {
      if (!f.delete()) return false;
      // Deleted by hand: MediaStore forgets it once it looks again.
      android.media.MediaScannerConnection.scanFile(a.getApplicationContext(),
          new String[] {f.getAbsolutePath()}, null, null);
    }
    Ui.prefs(a).edit().remove("sessiz_" + v.id + "_" + v.modified).apply();
    return !f.exists();
  }

  // --- delete folders -------------------------------------------------------------

  /**
   * The chosen folders with their songs or videos, after one question that
   * names them and says how many files go. A folder left empty is removed too;
   * one with other files in it (pictures, subtitles) stays, and this is said.
   */
  static void deleteFolders(Activity a, java.util.List<VideoStore.Folder> list, boolean music,
      Runnable done) {
    if (list.isEmpty() || !allowed(a)) return;
    int files = 0;
    for (VideoStore.Folder f : list) files += f.videos.size();
    MusicService s = MusicService.instance;
    if (s != null && s.song() != null) {
      for (VideoStore.Folder f : list) {
        for (VideoStore.Video v : f.videos) {
          if (v.id == s.song().id) {
            Toast.makeText(a, "Çalan şarkı \"" + f.name + "\" klasöründe. Önce başka bir şarkıya geçin.",
                Toast.LENGTH_LONG).show();
            return;
          }
        }
      }
    }
    String kind = music ? "şarkı" : "video";
    StringBuilder names = new StringBuilder();
    for (int i = 0; i < list.size() && i < 5; i++) {
      names.append("•  ").append(list.get(i).name).append("  (").append(list.get(i).videos.size())
          .append(' ').append(kind).append(")\n");
    }
    if (list.size() > 5) names.append("•  … ve ").append(list.size() - 5).append(" klasör daha\n");
    Dialog d = dialog(a);
    LinearLayout box = box(a, d);
    box.addView(heading(a, list.size() == 1 ? "Klasör silinsin mi?" : list.size() + " klasör silinsin mi?"));
    TextView which = text(a, names.toString().trim());
    which.setTextColor(Ui.TEXT);
    box.addView(which);
    box.addView(text(a, "İçlerindeki " + files + " " + kind + " karttan kalıcı olarak silinecek. Bu geri alınamaz."));
    box.addView(button(a, "🗑  Evet, " + files + " " + kind + " sil", 0xFFB91C1C, x -> {
      d.dismiss();
      runFolderDelete(a, list, kind, done);
    }));
    box.addView(button(a, "Vazgeç", Ui.SURFACE, x -> d.dismiss()));
    d.show();
  }

  /** Off the UI thread, with the count shown; the list is read again at the end. */
  private static void runFolderDelete(Activity a, java.util.List<VideoStore.Folder> list, String kind,
      Runnable done) {
    int total = 0;
    for (VideoStore.Folder f : list) total += f.videos.size();
    final int all = total;
    Dialog d = dialog(a);
    d.setCancelable(false);
    LinearLayout box = box(a, d);
    box.addView(heading(a, "Siliniyor…"));
    TextView count = text(a, "0 / " + all);
    box.addView(count);
    d.show();
    new Thread(() -> {
      int gone = 0, failed = 0;
      java.util.List<String> kept = new java.util.ArrayList<>();
      for (VideoStore.Folder f : list) {
        File dir = null;
        for (VideoStore.Video v : f.videos) {
          if (v.path == null) {
            failed++;
            continue;
          }
          if (dir == null) dir = new File(v.path).getParentFile();
          if (delete(a, v)) gone++;
          else failed++;
          final int n = gone + failed;
          if (n % 5 == 0 || n == all) a.runOnUiThread(() -> count.setText(n + " / " + all));
        }
        // The folder itself, when nothing is left in it.
        if (dir != null && dir.isDirectory()) {
          String[] left = dir.list();
          if (left != null && left.length == 0 && dir.delete()) {
            android.media.MediaScannerConnection.scanFile(a.getApplicationContext(),
                new String[] {dir.getAbsolutePath()}, null, null);
          } else {
            kept.add(f.name);
          }
        }
      }
      final int ok = gone, bad = failed;
      a.runOnUiThread(() -> {
        if (a.isFinishing() || a.isDestroyed()) return;   // the screen was closed meanwhile
        d.dismiss();
        Dialog r = dialog(a);
        LinearLayout rb = box(a, r);
        rb.addView(heading(a, bad == 0 ? "Silindi" : "Bir kısmı silinemedi"));
        String msg = ok + " " + kind + " silindi.";
        if (bad > 0) msg += "\n" + bad + " " + kind + " silinemedi.";
        if (!kept.isEmpty()) {
          msg += "\nŞu klasörlerde başka dosyalar kaldığı için klasörün kendisi silinmedi: "
              + android.text.TextUtils.join(", ", kept) + ".";
        }
        rb.addView(text(a, msg));
        rb.addView(button(a, "Tamam", Ui.ACCENT_DIM, x -> r.dismiss()));
        r.show();
        done.run();
      });
    }).start();
  }

  // --- rename ------------------------------------------------------------------------

  /** `changed` gets the new path, once MediaStore knows the file under it. */
  private static void rename(Activity a, VideoStore.Video v,
      java.util.function.Consumer<String> changed) {
    String old = fileName(v);
    String ext = extension(old);
    Dialog d = dialog(a);
    LinearLayout box = box(a, d);
    box.addView(heading(a, "Yeni ad"));
    EditText field = new EditText(a);
    field.setText(old.substring(0, old.length() - ext.length()));
    field.setSelectAllOnFocus(true);
    field.setSingleLine(true);
    field.setTextSize(20);
    field.setTextColor(Ui.TEXT);
    field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
    field.setImeOptions(EditorInfo.IME_ACTION_DONE);
    LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, -2);
    fp.setMargins(0, 0, 0, Ui.dp(a, 6));
    box.addView(field, fp);
    if (!ext.isEmpty()) box.addView(text(a, "Uzantı aynı kalır: " + ext));
    TextView error = text(a, "");
    error.setTextColor(0xFFF87171);
    error.setVisibility(View.GONE);
    box.addView(error);
    Runnable save = () -> {
      String msg = rename(a, v, field.getText().toString(), ext, changed);
      if (msg == null) {
        d.dismiss();
        Toast.makeText(a, "Adı değiştirildi.", Toast.LENGTH_SHORT).show();
      } else {
        error.setText(msg);
        error.setVisibility(View.VISIBLE);
      }
    };
    field.setOnEditorActionListener((t, action, e) -> {
      save.run();
      return true;
    });
    box.addView(button(a, "Kaydet", Ui.ACCENT_DIM, x -> save.run()));
    box.addView(button(a, "Vazgeç", Ui.SURFACE, x -> d.dismiss()));
    d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
    d.show();
    field.requestFocus();
  }

  /**
   * Null when done, else what is wrong (shown under the field). `changed` gets the
   * new path: at once when MediaStore moved the file, after its scan when it was
   * moved by hand; not at all when the name stayed the same.
   */
  private static String rename(Activity a, VideoStore.Video v, String typed, String ext,
      java.util.function.Consumer<String> changed) {
    String name = typed.trim();
    if (name.isEmpty()) return "Ad boş olamaz.";
    for (char ch : name.toCharArray()) {
      if (BAD.indexOf(ch) >= 0 || ch < 32) return "Ad şu işaretleri içeremez:  \\ / : * ? \" < > |";
    }
    if (name.startsWith(".")) return "Ad nokta ile başlayamaz.";
    if ((name + ext).getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 250) return "Ad çok uzun.";
    File old = new File(v.path);
    File to = new File(old.getParentFile(), name + ext);
    if (to.getName().equals(old.getName())) return null;
    // The card does not tell "a.mp3" from "A.mp3": only another file is in the way.
    if (to.exists() && !to.getName().equalsIgnoreCase(old.getName())) return "Bu adda bir dosya zaten var.";
    ContentValues cv = new ContentValues();
    cv.put(MediaStore.MediaColumns.DISPLAY_NAME, name + ext);
    try {
      a.getContentResolver().update(v.uri(), cv, null, null);
    } catch (Exception ignored) {
      // tried by hand below
    }
    final String target = to.getAbsolutePath();
    if (!there(to) || there(old)) {
      // MediaStore did not move it: by hand, then MediaStore is told about both names.
      if (!old.renameTo(to)) return "Adı değiştirilemedi.";
      // The list is read again once MediaStore knows the new name.
      android.media.MediaScannerConnection.scanFile(a.getApplicationContext(),
          new String[] {old.getAbsolutePath(), target}, null, (path, uri) -> {
            if (target.equals(path)) a.runOnUiThread(() -> changed.accept(target));
          });
      return null;
    }
    changed.accept(target);
    return null;
  }

  /** The file is there under exactly this name (the card ignores letter case). */
  private static boolean there(File f) {
    String[] names = f.getParentFile() == null ? null : f.getParentFile().list();
    if (names == null) return f.exists();
    for (String n : names) if (n.equals(f.getName())) return true;
    return false;
  }

  static String fileName(VideoStore.Video v) {
    return v.path == null ? v.title : new File(v.path).getName();
  }

  private static String extension(String name) {
    int dot = name.lastIndexOf('.');
    return dot > 0 ? name.substring(dot) : "";
  }

  // --- the dialogs: large, for the car screen --------------------------------------------

  private static Dialog dialog(Activity a) {
    Dialog d = new Dialog(a);
    d.requestWindowFeature(Window.FEATURE_NO_TITLE);
    return d;
  }

  private static LinearLayout box(Activity a, Dialog d) {
    LinearLayout box = new LinearLayout(a);
    box.setOrientation(LinearLayout.VERTICAL);
    int p = Ui.dp(a, 20);
    box.setPadding(p, p, p, Ui.dp(a, 12));
    Ui.rounded(box, Ui.SURFACE, 18);
    android.widget.ScrollView scroll = new android.widget.ScrollView(a);
    scroll.addView(box);
    d.setContentView(scroll);
    Window w = d.getWindow();
    w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
    int width = Math.min(Ui.dp(a, 520), Math.round(a.getResources().getDisplayMetrics().widthPixels * 0.9f));
    w.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
    return box;
  }

  private static TextView heading(Activity a, String s) {
    TextView t = Ui.text(a, s, 20, Ui.TEXT, true);
    t.setMaxLines(2);
    t.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
    t.setPadding(0, 0, 0, Ui.dp(a, 12));
    return t;
  }

  private static TextView text(Activity a, String s) {
    TextView t = Ui.text(a, s, 16, Ui.SUBTEXT, false);
    t.setPadding(0, 0, 0, Ui.dp(a, 12));
    return t;
  }

  private static TextView button(Activity a, String label, int color, View.OnClickListener click) {
    TextView t = Ui.text(a, label, 18, Ui.TEXT, true);
    t.setGravity(Gravity.CENTER);
    t.setPadding(Ui.dp(a, 16), Ui.dp(a, 14), Ui.dp(a, 16), Ui.dp(a, 14));
    Ui.rounded(t, color, 14);
    t.setOnClickListener(click);
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
    lp.setMargins(0, Ui.dp(a, 4), 0, Ui.dp(a, 4));
    t.setLayoutParams(lp);
    return t;
  }
}
