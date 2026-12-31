package com.teslaandroid.oynatici;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.media.MediaScannerConnection;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.util.AtomicFile;
import android.util.Log;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/**
 * The check when the app is opened: Android looks through the storage again
 * (MediaStore only knows what it was told), and the files are compared with
 * those of the last check (kitaplik.tsv). New and deleted files come and go
 * with MediaStore. A file renamed or moved outside the app gets a new id
 * there, so what is remembered under its old id (the position, its place in the
 * last list, the scanned silence and bars) is carried over to the new one.
 */
final class Tarama {
  private Tarama() {}

  interface Listener {
    /** Files came, went or moved: read the list again. */
    void onLibraryChanged();
  }

  private static final String TAG = "Tarama";
  private static final Handler MAIN = new Handler(Looper.getMainLooper());
  private static final List<Listener> LISTENERS = new ArrayList<>();   // main thread only
  private static boolean running;                                      // main thread only

  /** Checked at least once since the app's process started. Main thread only. */
  static boolean started;

  static void listen(Listener l) {
    if (!LISTENERS.contains(l)) LISTENERS.add(l);
  }

  static void unlisten(Listener l) {
    LISTENERS.remove(l);
  }

  /** One file as remembered between two checks. */
  private static final class Item {
    long id, size, modified;
    boolean audio;
    String path;

    String name() {
      return path.substring(path.lastIndexOf('/') + 1);
    }
  }

  /** What the comparison found. */
  private static final class Diff {
    final Map<Long, Item> before = new HashMap<>();     // every file of the last check
    final Map<Long, Item> moved = new LinkedHashMap<>();   // old id -> the file under its new id
    final List<Item> gone = new ArrayList<>();
    final List<Item> next = new ArrayList<>();          // to remember for the next check
    int added, renamed;
  }

  /** Main thread. One check at a time; the screens are told when something changed. */
  static void start(Context c) {
    if (running) return;
    running = true;
    started = true;
    final Context app = c.getApplicationContext();
    new Thread(() -> {
      Diff d = null;
      try {
        d = check(app);
      } catch (Exception e) {
        Log.w(TAG, "check failed", e);
      }
      final Diff found = d;
      MAIN.post(() -> {
        running = false;
        if (found != null) finish(app, found);
      });
    }, "tarama").start();
  }

  // --- off the UI thread --------------------------------------------------------------

  private static Diff check(Context c) throws Exception {
    boolean video = allowed(c, false), audio = allowed(c, true);
    if (!video && !audio) return null;
    List<Item> before = read(c);
    if (before == null) before = known(c, video, audio);   // the first check ever
    List<String> roots = roots(c);
    scan(c, roots);
    return compare(before, known(c, video, audio), roots, video, audio);
  }

  private static boolean allowed(Context c, boolean audio) {
    String p = Build.VERSION.SDK_INT < 33 ? Manifest.permission.READ_EXTERNAL_STORAGE
        : audio ? Manifest.permission.READ_MEDIA_AUDIO : Manifest.permission.READ_MEDIA_VIDEO;
    return c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED;
  }

  /** The storages in place now: the device's own, the card, USB sticks. */
  private static List<String> roots(Context c) {
    List<String> out = new ArrayList<>();
    if (Build.VERSION.SDK_INT >= 30) {
      for (StorageVolume v : c.getSystemService(StorageManager.class).getStorageVolumes()) {
        String state = v.getState();
        boolean in = Environment.MEDIA_MOUNTED.equals(state)
            || Environment.MEDIA_MOUNTED_READ_ONLY.equals(state);
        if (in && v.getDirectory() != null) out.add(v.getDirectory().getAbsolutePath());
      }
    } else {
      // Android 10: the app's own folder on each storage, up to its root.
      for (File f : c.getExternalFilesDirs(null)) {
        int at = f == null ? -1 : f.getAbsolutePath().indexOf("/Android/");
        if (at > 0) out.add(f.getAbsolutePath().substring(0, at));
      }
    }
    return out;
  }

  /**
   * Android's own scan of whole storages: unchanged files are passed over
   * quickly, and files that are no longer there are forgotten. Waits for it.
   */
  private static void scan(Context c, List<String> roots) throws InterruptedException {
    if (roots.isEmpty()) return;
    CountDownLatch left = new CountDownLatch(roots.size());
    MediaScannerConnection.scanFile(c, roots.toArray(new String[0]), null,
        (path, uri) -> left.countDown());
    if (!left.await(10, TimeUnit.MINUTES)) Log.w(TAG, "scan still running");
  }

  /** Every video and song MediaStore has now. */
  private static List<Item> known(Context c, boolean video, boolean audio) {
    List<VideoStore.Video> all = new ArrayList<>();
    if (video) all.addAll(VideoStore.query(c, null, null));
    if (audio) all.addAll(MusicStore.query(c, null, null));
    List<Item> out = new ArrayList<>();
    for (VideoStore.Video v : all) {
      if (v.path == null) continue;
      Item i = new Item();
      i.id = v.id;
      i.audio = v.audio;
      i.size = v.size;
      i.modified = v.modified;
      i.path = v.path;
      out.add(i);
    }
    return out;
  }

  private static Diff compare(List<Item> before, List<Item> now, List<String> roots,
      boolean video, boolean audio) {
    Diff d = new Diff();
    Map<Long, Item> nowById = new HashMap<>();
    for (Item i : now) nowById.put(i.id, i);
    List<Item> missing = new ArrayList<>();
    for (Item i : before) {
      d.before.put(i.id, i);
      Item same = nowById.get(i.id);
      if (same != null) {
        if (!same.path.equals(i.path)) d.renamed++;   // MediaStore kept its id
      } else if (!(i.audio ? audio : video) || !mounted(i.path, roots)) {
        d.next.add(i);   // a card taken out, or no permission: not deleted, only not seen
      } else {
        missing.add(i);
      }
    }
    List<Item> fresh = new ArrayList<>();
    for (Item i : now) if (!d.before.containsKey(i.id)) fresh.add(i);

    // The same file under a new name or in another folder: the surest sign first.
    match(missing, fresh, d, i -> i.size + "|" + i.modified + "|" + i.name());
    match(missing, fresh, d, i -> i.size + "|" + i.modified);
    match(missing, fresh, d, i -> i.size + "|" + i.name());   // moved by a copy: a new date
    d.renamed += d.moved.size();
    d.added = fresh.size();
    for (Item i : missing) {
      if (new File(i.path).exists()) d.next.add(i);   // still there: MediaStore is behind
      else d.gone.add(i);
    }
    d.next.addAll(now);
    return d;
  }

  private static boolean mounted(String path, List<String> roots) {
    for (String r : roots) if (path.startsWith(r + "/")) return true;
    return false;
  }

  /** Pairs with the same key, when it names one file on each side; they leave both lists. */
  private static void match(List<Item> missing, List<Item> fresh, Diff d, Function<Item, String> key) {
    Map<String, Item> from = unique(missing, key), to = unique(fresh, key);
    for (Map.Entry<String, Item> e : from.entrySet()) {
      Item old = e.getValue(), now = to.get(e.getKey());
      if (old == null || now == null) continue;
      d.moved.put(old.id, now);
      missing.remove(old);
      fresh.remove(now);
    }
  }

  /** By key; null for a key that several files share. */
  private static Map<String, Item> unique(List<Item> list, Function<Item, String> key) {
    Map<String, Item> out = new LinkedHashMap<>();
    for (Item i : list) {
      if (i.size <= 0) continue;
      String k = i.audio + "|" + key.apply(i);
      out.put(k, out.containsKey(k) ? null : i);
    }
    return out;
  }

  // --- on the main thread: the players write the same memory there -----------------------

  private static void finish(Context c, Diff d) {
    if (!d.moved.isEmpty()) moveMemory(c, d);
    // A player that is open holds its list and saves it again itself: then this
    // is left for the next check, which compares with the same old files.
    MusicService m = MusicService.instance;
    boolean later = false;
    if (touched(c, "", d)) {
      if (PlayerActivity.open > 0) later = true;
      else fixList(c, "", d);
    }
    if (touched(c, Ui.MUSIC, d)) {
      if (m != null && m.song() != null) later = true;
      else fixList(c, Ui.MUSIC, d);
    }
    if (!later) new Thread(() -> write(c, d.next)).start();

    int changes = d.added + d.gone.size() + d.renamed;
    Log.i(TAG, "added " + d.added + ", gone " + d.gone.size() + ", renamed or moved " + d.renamed
        + ", files " + d.next.size() + (later ? ", list left for later" : ""));
    if (changes == 0) return;
    // Told only when a library screen is there to see it.
    if (!LISTENERS.isEmpty()) {
      List<String> parts = new ArrayList<>();
      if (d.added > 0) parts.add(Dil.f("%s yeni", d.added));
      if (d.gone.size() > 0) parts.add(Dil.f("%s silinen", d.gone.size()));
      if (d.renamed > 0) parts.add(Dil.f("%s adı/yeri değişen", d.renamed));
      Toast.makeText(c, Dil.f("Kitaplık güncellendi: %s", String.join(", ", parts)),
          Toast.LENGTH_LONG).show();
    }
    for (Listener l : new ArrayList<>(LISTENERS)) l.onLibraryChanged();
  }

  /** What is kept per file: the position, and (for the same file date) silence, length, bars. */
  private static void moveMemory(Context c, Diff d) {
    SharedPreferences p = Ui.prefs(c);
    SharedPreferences.Editor e = p.edit();
    File bars = new File(c.getCacheDir(), "spektrum");
    long song = p.getLong(Ui.MUSIC + "konum_id", -1);
    for (Map.Entry<Long, Item> m : d.moved.entrySet()) {
      Item old = d.before.get(m.getKey()), now = m.getValue();
      long at = p.getLong("konum_" + old.id, 0);
      if (at > 0) {
        if (!p.contains("konum_" + now.id)) e.putLong("konum_" + now.id, at);
        e.remove("konum_" + old.id);
      }
      if (song == old.id) e.putLong(Ui.MUSIC + "konum_id", now.id);
      if (old.modified != now.modified) continue;
      String a = old.id + "_" + old.modified, b = now.id + "_" + now.modified;
      String silence = p.getString("sessiz_" + a, null);
      if (silence != null) e.putString("sessiz_" + b, silence).remove("sessiz_" + a);
      long length = p.getLong("sure_" + a, -1);
      if (length >= 0) e.putLong("sure_" + b, length).remove("sure_" + a);
      File scanned = new File(bars, a + ".bin");
      if (scanned.isFile() && !scanned.renameTo(new File(bars, b + ".bin"))) {
        Log.w(TAG, "bars not moved: " + a);   // scanned again when it plays
      }
    }
    e.commit();
  }

  private static boolean touched(Context c, String p, Diff d) {
    LinkedHashSet<Long> gone = ids(d.gone);
    for (long id : Ui.lastIds(c, p)) if (d.moved.containsKey(id) || gone.contains(id)) return true;
    return false;
  }

  private static LinkedHashSet<Long> ids(List<Item> list) {
    LinkedHashSet<Long> out = new LinkedHashSet<>();
    for (Item i : list) out.add(i.id);
    return out;
  }

  /**
   * The last list ("Kaldığın yerden devam", "En son çalınan"): moved files under
   * their new id, deleted ones taken out, with the place in the list and the
   * shuffled order still at the same file (or the next one, when it is gone).
   */
  private static void fixList(Context c, String p, Diff d) {
    long[] old = Ui.lastIds(c, p);
    LinkedHashSet<Long> gone = ids(d.gone);
    int index = Ui.lastIndex(c, p);
    int[] order = Ui.lastOrder(c, p);
    int pos = Ui.lastOrderPos(c, p);
    boolean ordered = order.length == old.length && pos >= 0 && pos < order.length;
    boolean currentGone = index >= 0 && index < old.length && gone.contains(old[index]);
    LinkedHashSet<Integer> played = new LinkedHashSet<>();
    for (int i : Ui.lastPlayed(c, p)) played.add(i);

    List<Long> list = new ArrayList<>();
    for (long id : old) list.add(d.moved.containsKey(id) ? d.moved.get(id).id : id);
    for (int i = old.length - 1; i >= 0; i--) {
      if (!gone.contains(old[i])) continue;
      list.remove(i);
      if (ordered) {
        int at = Sira.placeOf(order, i);
        order = Sira.without(order, i);
        if (at >= 0 && at < pos) pos--;
      }
      Sira.shift(played, i);
      if (i < index) index--;
    }
    int n = list.size();
    if (ordered && n > 0) {
      pos = Math.min(pos, order.length - 1);
      if (currentGone) index = order[pos];   // the next one in the order it played in
    }
    index = Math.max(0, Math.min(index, n - 1));
    long[] now = new long[n];
    for (int i = 0; i < n; i++) now[i] = list.get(i);
    Ui.saveSession(c, p, now, index, Ui.lastName(c, p));
    if (ordered) Ui.saveOrder(c, p, order, pos, played);
  }

  // --- the files of the last check ---------------------------------------------------------

  private static AtomicFile file(Context c) {
    return new AtomicFile(new File(c.getFilesDir(), "kitaplik.tsv"));
  }

  /** Null when there is none yet, or it cannot be read. */
  private static List<Item> read(Context c) {
    try {
      List<Item> out = new ArrayList<>();
      for (String line : new String(file(c).readFully(), StandardCharsets.UTF_8).split("\n")) {
        if (line.isEmpty()) continue;
        String[] f = line.split("\t", 5);
        Item i = new Item();
        i.id = Long.parseLong(f[0]);
        i.audio = "1".equals(f[1]);
        i.size = Long.parseLong(f[2]);
        i.modified = Long.parseLong(f[3]);
        i.path = f[4];
        out.add(i);
      }
      return out;
    } catch (Exception e) {
      return null;
    }
  }

  /** Whole or not at all: the Pi can lose power at any moment. */
  private static synchronized void write(Context c, List<Item> list) {
    StringBuilder b = new StringBuilder();
    for (Item i : list) {
      if (i.path.indexOf('\n') >= 0) continue;
      b.append(i.id).append('\t').append(i.audio ? 1 : 0).append('\t').append(i.size).append('\t')
          .append(i.modified).append('\t').append(i.path).append('\n');
    }
    AtomicFile f = file(c);
    FileOutputStream out = null;
    try {
      out = f.startWrite();
      out.write(b.toString().getBytes(StandardCharsets.UTF_8));
      f.finishWrite(out);
    } catch (Exception e) {
      Log.w(TAG, "not saved", e);
      if (out != null) f.failWrite(out);
    }
  }
}
