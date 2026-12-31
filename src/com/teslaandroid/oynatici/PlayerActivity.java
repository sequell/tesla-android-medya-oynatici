package com.teslaandroid.oynatici;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.SurfaceTexture;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.MediaPlayer;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Full-screen player. The part that matters for the car and the tablet is the
 * media session: title, length, position (with its timestamp), speed and a
 * cover are published on every change, and play/pause/seek/next/previous
 * coming from outside act on the player directly.
 *
 * Two decks (MediaPlayer + TextureView) make the mix: near the end of a video
 * the next one is prepared on the idle deck, then both play while the picture
 * and the sound cross-fade. Without mix only one deck is in use.
 */
public class PlayerActivity extends Activity implements Oturum.Owner {
  private static final long SKIP_MS = 10_000;
  private static final long HIDE_AFTER_MS = 3500;
  private static final long EDGE_MS = 10_000;           // intro / outro skipped
  private static final long EDGE_MIN_LENGTH = 40_000;   // shorter clips play whole
  private static final long MIX_MS = 4000;              // cross-fade length
  private static final long PRELOAD_MS = 6000;          // next video prepared this early
  private static final int TICK_MS = 100;
  private static final float[] SPEEDS = {0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f};
  private static final String[] REPEAT_LABEL = {"Tekrar: Kapalı", "Tekrar: Liste", "Tekrar: Tek"};
  private static final AudioAttributes MOVIE = new AudioAttributes.Builder()
      .setUsage(AudioAttributes.USAGE_MEDIA)
      .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build();

  private final Handler ui = new Handler(Looper.getMainLooper());
  private final Random random = new Random();

  // --- playlist and play order ---------------------------------------------
  private final List<VideoStore.Video> playlist = new ArrayList<>();
  // Playlist indexes opened in this round, in order; shuffle never repeats them.
  private final java.util.LinkedHashSet<Integer> played = new java.util.LinkedHashSet<>();
  private String listName = "";
  private int index;                 // playlist index of the active deck
  private int[] order = new int[0];  // play order (shuffled or 0..n-1)
  private int orderPos;
  private int[] nextRound;           // the order after this one ends (shuffle / repeat)

  // --- settings (remembered) -----------------------------------------------
  private boolean shuffle, skipEdges, mix;
  private int repeat;                // 0 off, 1 list, 2 one
  private float speed = 1f;

  // --- playback --------------------------------------------------------------
  private Deck deckA, deckB;
  private Deck active;               // the video on the card
  private Deck incoming;             // prepared for the mix, not started yet
  private Deck outgoing;             // fading out during a mix
  private long mixElapsed;
  private boolean wantPlaying = true;
  private boolean pausedByFocus;
  private boolean preloadFailed;
  private long lastTick;

  // --- views -----------------------------------------------------------------
  private FrameLayout root, stage;
  private LinearLayout controls, panel, middle;
  private int middleWidth;   // root width the middle buttons were last sized for
  private Icon playButton;
  private Icon fullButton;  // bottom bar: enter, or leave while in full screen
  private Icon exitFull;     // the only control left on the picture in full screen
  private boolean fullscreen;
  private TextView title, counter, timeNow, timeTotal, flash, speedButton, lockPill;
  private TextView shuffleChip, repeatChip, edgeChip, mixChip, panelCount;
  private ListView queue;
  private BaseAdapter queueAdapter;
  private Cubuk seek;   // the music's line: thick while held, thin again when let go
  private boolean dragging;          // the bar or the screen is being dragged
  private boolean locked;
  private boolean panelOpen;

  private MediaSession session;
  private AudioManager audio;
  private AudioFocusRequest focus;
  private Bitmap cover;
  private int audioSession;   // both players share it, so one equalizer covers the mix
  private Ekolayzir eq;       // the same settings as the music's
  private boolean toEq;       // gone to the equalizer: keep playing, so a change is heard
  private static java.lang.ref.WeakReference<PlayerActivity> atEq;

  /** The equalizer screen was left for somewhere else, not back here: the video pauses as usual. */
  static void eqLeftElsewhere() {
    PlayerActivity p = atEq == null ? null : atEq.get();
    atEq = null;
    if (p == null || !p.toEq || p.isDestroyed()) return;
    p.toEq = false;
    if (p.active.playing()) p.pause();
    p.savePosition();
  }

  /** One MediaPlayer with its own picture. */
  private final class Deck implements TextureView.SurfaceTextureListener {
    final TextureView view = new TextureView(PlayerActivity.this);
    Surface surface;
    MediaPlayer mp;
    VideoStore.Video video;
    int listIndex = -1;
    boolean prepared;
    boolean done;        // watched to the end (or the outro): no position kept
    boolean fromStart;   // no remembered position, so the intro may be skipped
    long startAt;
    long duration;
    int vw, vh;

    Deck() {
      view.setSurfaceTextureListener(this);
      view.setAlpha(0f);
    }

    void load(VideoStore.Video v, int i) {
      release();
      video = v;
      listIndex = i;
      done = false;
      duration = v.duration;
      long saved = v.id >= 0 ? Ui.position(PlayerActivity.this, v.id) : 0;
      fromStart = saved <= 0;
      startAt = saved;
      vw = vh = 0;
      if (duration <= 0 && v.id >= 0) {
        // Fragmented MP4: MediaStore has 0, the file knows (off the UI thread).
        new Thread(() -> {
          long d = VideoStore.duration(PlayerActivity.this, v);
          ui.post(() -> {
            if (video == v && duration <= 0 && d > 0) {
              duration = d;
              onDurationKnown(this);
            }
          });
        }).start();
      }
      final MediaPlayer m = new MediaPlayer();
      mp = m;
      m.setAudioAttributes(MOVIE);
      if (audioSession != 0) m.setAudioSessionId(audioSession);
      try {
        m.setDataSource(PlayerActivity.this, uriOf(v));
      } catch (Exception e) {
        ui.post(() -> { if (mp == m) onDeckFailed(this); });
        return;
      }
      if (surface != null) m.setSurface(surface);
      m.setOnPreparedListener(x -> { if (mp == m) onDeckPrepared(this); });
      m.setOnCompletionListener(x -> { if (mp == m) onDeckCompleted(this); });
      m.setOnErrorListener((x, what, extra) -> {
        if (mp == m) onDeckFailed(this);
        return true;
      });
      m.setOnSeekCompleteListener(x -> { if (mp == m && this == active) publishState(); });
      m.setOnVideoSizeChangedListener((x, w, h) -> {
        if (mp != m) return;
        vw = w;
        vh = h;
        fit(this);
      });
      m.prepareAsync();
    }

    void release() {
      if (mp != null) {
        try { mp.release(); } catch (Exception ignored) { }
      }
      mp = null;
      prepared = false;
      video = null;
      listIndex = -1;
    }

    boolean playing() {
      return mp != null && prepared && mp.isPlaying();
    }

    long position() {
      return mp != null && prepared ? mp.getCurrentPosition() : Math.max(0, startAt);
    }

    void start() {
      if (mp == null || !prepared) return;
      mp.start();
      applySpeed();
    }

    /** Only while playing: setting a speed on a paused MediaPlayer starts it. */
    void applySpeed() {
      if (!playing()) return;
      try {
        mp.setPlaybackParams(mp.getPlaybackParams().setSpeed(speed));
      } catch (Exception ignored) {
        // a stream that cannot change speed keeps playing at 1x
      }
    }

    void pause() {
      if (playing()) mp.pause();
    }

    void volume(float v) {
      if (mp != null) mp.setVolume(v, v);
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
      surface = new Surface(st);
      if (mp != null) mp.setSurface(surface);
    }

    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) { }

    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
      try {
        if (mp != null) mp.setSurface(null);
      } catch (Exception ignored) {
        // a released or failed player has no surface to drop
      }
      if (surface != null) surface.release();
      surface = null;
      return true;
    }

    @Override public void onSurfaceTextureUpdated(SurfaceTexture st) { }
  }

  // --- lifecycle ------------------------------------------------------------

  /** Player screens alive (Tarama leaves the last list to them). Main thread only. */
  static int open;

  @Override protected void onCreate(Bundle saved) {
    super.onCreate(saved);
    open++;
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    shuffle = Ui.flag(this, "karistir", false);
    skipEdges = Ui.flag(this, "atla", false);
    mix = Ui.flag(this, "mix", false);
    repeat = Math.max(0, Math.min(2, Ui.number(this, "tekrar", 0)));
    speed = Ui.speed(this);
    buildViews();
    audio = getSystemService(AudioManager.class);
    audioSession = audio.generateAudioSessionId();
    if (audioSession <= 0) audioSession = 0;
    else eq = new Ekolayzir(this, audioSession);
    setupSession();
    // Built again by the system (a setting changed, or the app was closed in the
    // background): the intent is still the one the screen was first opened with, so
    // it would start the first video at its old place, skipping what played since.
    // Continue the last list where it was instead.
    if (saved != null) setIntent(lastSession(getIntent()));
    readIntent(getIntent());
    ui.removeCallbacks(ticker);
    ui.post(ticker);
  }

  @Override protected void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    setIntent(intent);
    savePosition();
    readIntent(intent);
  }

  @Override protected void onResume() {
    super.onResume();
    toEq = false;
    immersive();
  }

  @Override protected void onStop() {
    super.onStop();
    // Leaving the screen pauses (not for the equalizer); the position is kept.
    if (active.playing() && !toEq) pause();
    savePosition();
  }

  @Override protected void onDestroy() {
    super.onDestroy();
    open--;
    savePosition();
    ui.removeCallbacksAndMessages(null);
    deckA.release();
    deckB.release();
    if (eq != null) eq.release();
    if (focus != null) audio.abandonAudioFocusRequest(focus);
    if (session != null) {
      session.setActive(false);
      session.release();
    }
    Oturum.release(this);
  }

  /** Music started: pause, and leave the car's card to the music session. */
  @Override public void yieldSession() {
    pausedByFocus = false;
    if (active.playing()) pause();
    else wantPlaying = false;
    session.setActive(false);
  }

  @Override public void onBackPressed() {
    if (panelOpen) {
      closePanel();
      return;
    }
    if (fullscreen) {
      setFullscreen(false);
      return;
    }
    super.onBackPressed();
  }

  // --- playlist -------------------------------------------------------------

  private void readIntent(Intent in) {
    playlist.clear();
    long[] ids = in.getLongArrayExtra("ids");
    if (ids != null) {
      playlist.addAll(VideoStore.byIds(this, ids));
      index = in.getIntExtra("index", 0);
      listName = in.getStringExtra("name") == null ? "" : in.getStringExtra("name");
    } else if (in.getData() != null) {
      VideoStore.Video v = fromUri(in.getData());
      if (v != null) playlist.add(v);
      index = 0;
      listName = "";
    }
    if (playlist.isEmpty()) {
      Toast.makeText(this, Dil.t("Video bulunamadı"), Toast.LENGTH_SHORT).show();
      finish();
      return;
    }
    index = Math.max(0, Math.min(index, playlist.size() - 1));
    // "Devam et" continues the round: what was played stays played and the
    // shuffled order is kept. A video picked in a folder starts afresh.
    played.clear();
    boolean resume = in.getBooleanExtra("devam", false) && sameListAsLastTime();
    if (resume) {
      for (int p : Ui.lastPlayed(this)) {
        if (p >= 0 && p < playlist.size()) played.add(p);
      }
    } else if (in.getIntExtra("nasil", MusicService.AS_SET) == MusicService.SHUFFLED) {
      // "Karışık çal" on the video side: shuffle on, from a random video.
      shuffle = true;
      Ui.setFlag(this, "karistir", true);
      index = random.nextInt(playlist.size());
    }
    if (!(resume && restoreOrder())) buildOrder();
    open(index, orderPos);
  }

  /** The last list, its video and its round as saved while playing; `in` when there is none. */
  private Intent lastSession(Intent in) {
    // Only a list of ours: a file opened from another app that MediaStore does not
    // know saves no list, and the last one saved would be some other list.
    if (in.getLongArrayExtra("ids") == null) return in;
    long[] ids = Ui.lastIds(this);
    if (ids.length == 0) return in;
    Intent last = new Intent(in).putExtra("ids", ids).putExtra("index", Ui.lastIndex(this))
        .putExtra("name", Ui.lastName(this)).putExtra("devam", true);
    last.removeExtra("nasil");   // a "Karışık çal" start is not drawn again: it continues
    return last;
  }

  private boolean sameListAsLastTime() {
    long[] savedIds = Ui.lastIds(this);
    if (savedIds.length != playlist.size()) return false;
    for (int i = 0; i < savedIds.length; i++) {
      if (playlist.get(i).id != savedIds[i]) return false;
    }
    return true;
  }

  /**
   * Resuming with shuffle on: keep last time's shuffled order and continue at
   * this video's place in it, instead of drawing a new order that starts with
   * it ("30 / 462" came back as "1 / 462"). Anything that does not match
   * exactly draws a new order.
   */
  private boolean restoreOrder() {
    if (!shuffle) return false;
    int n = playlist.size();
    int[] saved = Ui.lastOrder(this);
    if (saved.length != n) return false;
    boolean[] seen = new boolean[n];
    int at = -1;
    for (int i = 0; i < n; i++) {
      int v = saved[i];
      if (v < 0 || v >= n || seen[v]) return false;
      seen[v] = true;
      if (v == index) at = i;
    }
    order = saved;
    orderPos = at;
    nextRound = null;
    return true;
  }

  /** A file opened from another app: its MediaStore row if there is one. */
  private VideoStore.Video fromUri(Uri uri) {
    if ("content".equals(uri.getScheme()) && "media".equals(uri.getAuthority())) {
      try {
        long id = Long.parseLong(uri.getLastPathSegment());
        List<VideoStore.Video> found = VideoStore.byIds(this, new long[] {id});
        if (!found.isEmpty()) return found.get(0);
      } catch (NumberFormatException ignored) {
        // not a plain item uri
      }
    }
    String path = "file".equals(uri.getScheme()) ? uri.getPath() : null;
    if (path != null) {
      List<VideoStore.Video> found = VideoStore.query(this,
          MediaStore.Video.Media.DATA + "=?", new String[] {path});
      if (!found.isEmpty()) return found.get(0);
    }
    // Not in MediaStore: playable, but nothing is remembered for it.
    VideoStore.Video v = new VideoStore.Video();
    v.id = -1;
    v.path = path;
    v.title = VideoStore.stripExtension(displayName(uri));
    v.folder = "";
    return v;
  }

  private String displayName(Uri uri) {
    try (Cursor c = getContentResolver().query(uri,
        new String[] {MediaStore.MediaColumns.DISPLAY_NAME}, null, null, null)) {
      if (c != null && c.moveToFirst() && c.getString(0) != null) return c.getString(0);
    } catch (Exception ignored) {
      // fall through to the path
    }
    String last = uri.getLastPathSegment();
    return last == null ? "Video" : last;
  }

  private Uri uriOf(VideoStore.Video v) {
    if (v.id >= 0) return v.uri();
    return getIntent().getData();
  }

  // --- play order -------------------------------------------------------------
  // Shuffle is continuous: when the shuffled round ends a new one is drawn,
  // so the list keeps mixing for as long as it plays. Within a round nothing
  // comes twice: a shuffle drawn mid-round (turned on, or a resume) puts the
  // videos already played first, as history, then the current one, then only
  // the ones not played yet, in random order.

  private void buildOrder() {
    int n = playlist.size();
    nextRound = null;
    if (shuffle) {
      List<Integer> head = new ArrayList<>();
      for (int p : played) if (p != index && p < n) head.add(p);
      List<Integer> rest = new ArrayList<>();
      for (int i = 0; i < n; i++) if (i != index && !played.contains(i)) rest.add(i);
      Collections.shuffle(rest, random);
      order = new int[n];
      int k = 0;
      for (int p : head) order[k++] = p;
      orderPos = k;
      order[k++] = index;
      for (int p : rest) order[k++] = p;
    } else {
      order = new int[n];
      for (int i = 0; i < n; i++) order[i] = i;
      orderPos = index;
    }
  }

  private int[] nextRound() {
    if (nextRound != null) return nextRound;
    int n = playlist.size();
    int[] o = new int[n];
    for (int i = 0; i < n; i++) o[i] = i;
    if (shuffle) {
      for (int i = n - 1; i > 0; i--) {
        int j = random.nextInt(i + 1);
        int t = o[i];
        o[i] = o[j];
        o[j] = t;
      }
      // The new round does not open with the video that just ended.
      if (n > 1 && o[0] == index) {
        o[0] = o[1];
        o[1] = index;
      }
    }
    nextRound = o;
    return o;
  }

  /** The playlist index that follows, or -1. `manual`: the next button. */
  private int nextIndex(boolean manual) {
    if (playlist.isEmpty()) return -1;
    if (repeat == 2 && !manual) return index;
    if (orderPos + 1 < order.length) return order[orderPos + 1];
    if (shuffle || repeat == 1) return nextRound()[0];
    return -1;
  }

  /** Moves the order position to what nextIndex(manual) returned. */
  private void commitNext(boolean manual) {
    if (repeat == 2 && !manual) return;
    if (orderPos + 1 < order.length) {
      orderPos++;
    } else {
      order = nextRound();
      nextRound = null;
      orderPos = 0;
      played.clear();   // a new round: everything may come again
    }
  }

  /**
   * A video picked from the list. With shuffle it is moved right after the
   * current one and played from there, so the unplayed videos it jumped
   * over stay ahead instead of being skipped for this round.
   */
  private void pickFromQueue(int i) {
    if (i == orderPos) return;
    if (!shuffle) {
      open(order[i], i);
      return;
    }
    int picked = order[i];
    List<Integer> rest = new ArrayList<>();
    for (int k = 0; k < order.length; k++) if (k != i) rest.add(order[k]);
    int at = i < orderPos ? orderPos : orderPos + 1;   // a removed earlier entry shifts the current one
    rest.add(at, picked);
    for (int k = 0; k < order.length; k++) order[k] = rest.get(k);
    nextRound = null;
    open(picked, at);
  }

  // --- a video renamed or deleted from the list panel ("•••") -------------------

  private void manageInList(VideoStore.Video v) {
    panelTouched();
    Dosya.manageInList(this, v, new Dosya.InList() {
      @Override public void renamed(VideoStore.Video now) { onRenamed(v, now); }
      @Override public void deleted() { onDeleted(v); }
    });
  }

  /**
   * `old` got a new name; `now` is the file under it. The list shows the new name;
   * the playing video starts again from the top, under its new name (asked for).
   */
  private void onRenamed(VideoStore.Video old, VideoStore.Video now) {
    int p = playlist.indexOf(old);
    if (p < 0 || isDestroyed()) return;
    playlist.set(p, now);
    if (p == index) {
      if (old.id >= 0) Ui.savePosition(this, old.id, 0, 0);
      if (now.id >= 0) Ui.savePosition(this, now.id, 0, 0);
      active.done = true;   // open() keeps no position for the old name
      open(p, orderPos);
      return;
    }
    if (incoming != null && incoming.listIndex == p) cancelIncoming();   // still the old file
    preloadFailed = false;
    saveList();
    refreshPanel();
  }

  /**
   * `old` was deleted from the card: it leaves the list. When it was playing,
   * the next video plays in its place; at the end of a list that does not
   * repeat the first video is shown, paused. Nothing left: the player closes.
   */
  private void onDeleted(VideoStore.Video old) {
    int p = playlist.indexOf(old);
    if (p < 0 || isDestroyed()) return;
    boolean current = p == index;
    playlist.remove(p);
    int at = Sira.placeOf(order, p);
    order = Sira.without(order, p);
    Sira.shift(played, p);
    nextRound = null;
    if (at >= 0 && at < orderPos) orderPos--;
    // The decks hold list indexes; the prepared next video may be the deleted one.
    cancelIncoming();
    preloadFailed = false;
    if (playlist.isEmpty()) {
      active.done = true;
      active.pause();
      Ui.saveSession(this, new long[0], 0, listName);   // no "En son çalınan" for a deleted video
      Ui.saveOrder(this, new int[0], 0, played);
      finish();
      return;
    }
    if (!current) {
      if (index > p) index--;
      active.listIndex = index;
      saveList();
      updateCounter();
      refreshPanel();
      publishState();
      return;
    }
    active.done = true;   // its position is not saved under the deleted file's id
    if (orderPos >= order.length) {
      // It was the last of the order: a new round with shuffle or repeat list, else the end.
      if (!(shuffle || repeat == 1)) {
        listEnded();
        return;
      }
      index = -1;   // nothing to keep off the new round's first place
      order = nextRound();
      nextRound = null;
      played.clear();
      orderPos = 0;
    }
    open(order[orderPos], orderPos);
  }

  /**
   * The list is over: playback stops, "Liste bitti" is shown and the first video
   * of the list waits, paused. Play starts the list again from there.
   */
  private void listEnded() {
    played.clear();
    nextRound = null;
    open(order[0], 0);
    wantPlaying = false;
    active.pause();
    playButton.setKind(Icon.PLAY);
    publishState();
    showFlash(Dil.t("Liste bitti"), 1500);
  }

  /** The list and the play order as they are now, for "Devam et". */
  private void saveList() {
    VideoStore.Video v = active.video;
    if (v == null || v.id < 0) return;
    long[] ids = new long[playlist.size()];
    for (int k = 0; k < ids.length; k++) ids[k] = playlist.get(k).id;
    Ui.saveSession(this, ids, index, listName);
    Ui.saveOrder(this, order, orderPos, played);
  }

  // --- opening and the end of a video ---------------------------------------

  /** Hard cut to playlist item `i` at order position `pos`. */
  private void open(int i, int pos) {
    savePosition();
    endMix();
    cancelIncoming();
    index = i;
    orderPos = pos;
    preloadFailed = false;
    wantPlaying = true;
    Deck other = active == deckA ? deckB : deckA;
    other.view.setAlpha(0f);
    active.load(playlist.get(i), i);
    active.view.setAlpha(1f);
    active.volume(1f);
    active.view.bringToFront();
    onTrackChanged(true);
  }

  private void onDeckPrepared(Deck d) {
    d.prepared = true;
    int len = d.mp.getDuration();
    // The player's own length wins when it has one (fragmented files: -1).
    if (len > 0) d.duration = len;
    long at = d.startAt;
    if (d.fromStart) at = introStart(d);
    if (at > 0 && (d.duration <= 0 || at < d.duration - 5000)) {
      d.mp.seekTo(at, MediaPlayer.SEEK_CLOSEST);
      d.startAt = at;
    } else {
      d.startAt = 0;
    }
    if (d == active) {
      onDurationKnown(d);
      if (wantPlaying) play();
      else publishState();
    }
    // An incoming deck waits, paused, for the mix to start.
  }

  private void onDurationKnown(Deck d) {
    if (d != active) return;
    timeTotal.setText(Ui.time(d.duration));
    seek.setMax((int) Math.max(1, d.duration));
    publishMetadata();
    publishState();
  }

  private long introStart(Deck d) {
    return skipEdges && d.duration >= EDGE_MIN_LENGTH ? EDGE_MS : 0;
  }

  private void onDeckCompleted(Deck d) {
    if (d == outgoing) {
      endMix();
    } else if (d == active) {
      advance();
    }
  }

  private void onDeckFailed(Deck d) {
    if (d == incoming) {
      // No mix into a broken file: the hard cut at the end reports it.
      cancelIncoming();
      preloadFailed = true;
      return;
    }
    if (d == outgoing) {
      endMix();
      return;
    }
    if (d != active) return;
    final VideoStore.Video bad = d.video;
    Toast.makeText(this, Dil.f("Oynatılamadı: %s", bad == null ? "" : bad.title),
        Toast.LENGTH_SHORT).show();
    d.prepared = false;
    d.done = true;
    publishState();
    int n = nextIndex(false);
    if (n >= 0 && n != index) {
      ui.postDelayed(() -> { if (active.video == bad) advance(); }, 1500);
    }
  }

  /** The active video is over: its position is forgotten. */
  private void markWatched(Deck d) {
    if (d.video != null && d.video.id >= 0) Ui.savePosition(this, d.video.id, 0, d.duration);
    d.done = true;
  }

  /** Hard cut to the next video, or stop at the end of the list. */
  private void advance() {
    markWatched(active);
    int n = nextIndex(false);
    if (n < 0) {
      wantPlaying = false;
      active.pause();
      playButton.setKind(Icon.PLAY);
      publishState();
      showControls();
      return;
    }
    commitNext(false);
    open(n, orderPos);
  }

  /** Every tick while playing: preload, start the mix, or skip the outro. */
  private void checkTransition(long at) {
    long d = active.duration;
    if (d <= 0 || active.done) return;
    long end = skipEdges && d >= EDGE_MIN_LENGTH ? d - EDGE_MS : d;
    int n = nextIndex(false);
    if (mix && n >= 0 && d >= EDGE_MIN_LENGTH && !preloadFailed) {
      if (incoming == null && at >= end - MIX_MS - PRELOAD_MS) preload(n);
      if (incoming != null && incoming.prepared && at >= end - MIX_MS) {
        startMix();
        return;
      }
    }
    // Outro skipped (also the fallback when the next video was not ready).
    if (end < d && at >= end) advance();
  }

  private void preload(int n) {
    incoming = active == deckA ? deckB : deckA;
    incoming.load(playlist.get(n), n);
    if (n == index) {
      // Repeat one: the copy starts from the top, not from the position
      // saved a few seconds before the end of this very video.
      incoming.startAt = 0;
      incoming.fromStart = true;
    }
    incoming.view.setAlpha(0f);
    incoming.volume(0f);
  }

  private void cancelIncoming() {
    if (incoming == null) return;
    incoming.release();
    incoming.view.setAlpha(0f);
    incoming = null;
  }

  private void startMix() {
    markWatched(active);
    outgoing = active;
    active = incoming;
    incoming = null;
    commitNext(false);
    index = active.listIndex;
    mixElapsed = 0;
    active.view.bringToFront();
    active.view.setAlpha(0f);
    active.volume(0f);
    if (wantPlaying) active.start();
    onTrackChanged(false);
    showFlash(active.video.title, 1800);
  }

  /** Equal-power cross-fade, driven by the time the new video has played. */
  private void stepMix() {
    if (outgoing == null) return;
    float p = Math.min(1f, mixElapsed / (float) MIX_MS);
    active.view.setAlpha(p);
    active.volume((float) Math.sin(p * Math.PI / 2));
    outgoing.volume((float) Math.cos(p * Math.PI / 2));
    if (p >= 1f) endMix();
  }

  private void endMix() {
    if (outgoing == null) return;
    outgoing.release();
    outgoing.view.setAlpha(0f);
    outgoing = null;
    active.view.setAlpha(1f);
    active.volume(1f);
  }

  private void onTrackChanged(boolean hard) {
    VideoStore.Video v = active.video;
    title.setText(v.title);
    updateCounter();
    timeNow.setText(Ui.clock(active.startAt));
    timeTotal.setText(Ui.time(active.duration));
    seek.setMax((int) Math.max(1, active.duration));
    seek.setProgress(0);

    // Remembered like Pulsar: the list, where in it, which folder.
    if (v.id >= 0) {
      played.add(index);
      saveList();
    }

    cover = null;
    new Thread(() -> {
      Bitmap b = v.id >= 0 ? Thumbs.make(this, v, 512) : null;
      ui.post(() -> {
        if (active.video != v) return;
        cover = b;
        publishMetadata();
      });
    }).start();

    publishMetadata();
    publishState();
    if (hard) showControls();
    refreshPanel();
  }

  private void updateCounter() {
    String s = order.length > 1 ? Sira.place(orderPos, index, order.length, shuffle) : "";
    if (shuffle) s += "  🔀";
    if (repeat == 1) s += "  🔁";
    if (repeat == 2) s += "  🔂";
    counter.setText(s);
  }

  // --- transport ------------------------------------------------------------

  private void play() {
    wantPlaying = true;
    if (!requestFocus()) return;
    // The music stops and takes its session off; this one is the card's again.
    Oturum.claim(this);
    if (!session.isActive()) session.setActive(true);
    if (active.done && active.prepared) {
      // Play at the end of the list: from the top again.
      active.done = false;
      active.mp.seekTo(introStart(active), MediaPlayer.SEEK_CLOSEST);
    }
    active.start();
    if (outgoing != null) outgoing.start();
    playButton.setKind(Icon.PAUSE);
    publishState();
    scheduleHide();
  }

  private void pause() {
    wantPlaying = false;
    active.pause();
    if (outgoing != null) outgoing.pause();
    playButton.setKind(Icon.PLAY);
    savePosition();
    publishState();
    showControls();
  }

  private void toggle() {
    if (active.playing()) pause();
    else play();
  }

  private void seekTo(long ms) {
    endMix();
    long d = active.duration;
    if (d > 0) ms = Math.min(ms, d - 500);
    ms = Math.max(0, ms);
    if (active.prepared) {
      active.done = false;
      active.mp.seekTo(ms, MediaPlayer.SEEK_CLOSEST);
      timeNow.setText(Ui.clock(ms));
      seek.setProgress((int) ms);
      // Published right away with the target; refined on seek completion.
      publishState(ms);
    } else {
      active.startAt = ms;
      active.fromStart = false;
    }
  }

  private long position() {
    return active.position();
  }

  private void next() {
    int n = nextIndex(true);
    if (n < 0) {
      // The last video, no repeat or shuffle: the list is over (asked for).
      markWatched(active);
      listEnded();
      return;
    }
    markWatched(active);
    commitNext(true);
    open(n, orderPos);
  }

  private void previous() {
    // Like music players: past 3 s, back to the start of this video first.
    if (position() > 3000 || orderPos == 0) {
      seekTo(0);
    } else {
      open(order[orderPos - 1], orderPos - 1);
    }
  }

  private void savePosition() {
    Deck d = active;
    if (d == null || d.video == null || d.video.id < 0 || !d.prepared || d.done) return;
    Ui.savePosition(this, d.video.id, d.position(), d.duration);
  }

  private final Runnable ticker = new Runnable() {
    private int ticks;

    @Override public void run() {
      long now = SystemClock.uptimeMillis();
      long dt = lastTick == 0 ? 0 : now - lastTick;
      lastTick = now;
      if (active.prepared) {
        long at = active.position();
        if (!dragging) {
          seek.setProgress((int) at);
          timeNow.setText(Ui.clock(at));
        }
        // Every 5 s: the Pi can lose power with the car at any moment.
        if (++ticks % 50 == 0 && active.playing()) savePosition();
        if (outgoing == null && active.playing()) checkTransition(at);
      }
      if (outgoing != null) {
        if (active.playing()) mixElapsed += dt;
        stepMix();
      }
      ui.postDelayed(this, TICK_MS);
    }
  };

  // --- settings ---------------------------------------------------------------

  private void setShuffle(boolean on) {
    shuffle = on;
    Ui.setFlag(this, "karistir", on);
    buildOrder();
    if (active.video != null && active.video.id >= 0) Ui.saveOrder(this, order, orderPos, played);
    cancelIncoming();   // the next video may have changed
    preloadFailed = false;
    updateCounter();
    refreshPanel();
    publishState();
    showFlash(on ? Dil.t("Karıştır açık") : Dil.t("Karıştır kapalı"), 900);
  }

  private void cycleRepeat() {
    repeat = (repeat + 1) % 3;
    Ui.setNumber(this, "tekrar", repeat);
    nextRound = null;
    cancelIncoming();
    preloadFailed = false;
    updateCounter();
    refreshPanel();
    publishState();
    showFlash(Dil.t(REPEAT_LABEL[repeat]), 900);
  }

  private void setSkipEdges(boolean on) {
    skipEdges = on;
    Ui.setFlag(this, "atla", on);
    refreshPanel();
    showFlash(on ? Dil.t("Baş/son 10 sn atlanır") : Dil.t("Baş/son atlama kapalı"), 900);
  }

  private void setMix(boolean on) {
    mix = on;
    Ui.setFlag(this, "mix", on);
    if (!on) cancelIncoming();
    refreshPanel();
    showFlash(on ? Dil.t("Mix geçiş açık") : Dil.t("Mix geçiş kapalı"), 900);
  }

  private void cycleSpeed() {
    int at = 2;
    for (int i = 0; i < SPEEDS.length; i++) if (SPEEDS[i] == speed) at = i;
    speed = SPEEDS[(at + 1) % SPEEDS.length];
    Ui.setSpeed(this, speed);
    active.applySpeed();
    if (outgoing != null) outgoing.applySpeed();
    speedButton.setText(speedLabel());
    publishState();
    showFlash(Dil.f("Hız %s", speedLabel()), 900);
    scheduleHide();
  }

  private String speedLabel() {
    return new java.math.BigDecimal(Float.toString(speed)).stripTrailingZeros().toPlainString()
        .replace('.', ',') + "x";
  }

  // --- audio focus ----------------------------------------------------------

  private boolean requestFocus() {
    if (focus == null) {
      focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
          .setAudioAttributes(MOVIE)
          .setOnAudioFocusChangeListener(change -> {
            if (change == AudioManager.AUDIOFOCUS_LOSS
                || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
              // Another player started (Pulsar...): step aside.
              if (active.playing()) {
                pausedByFocus = change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT;
                pause();
              }
            } else if (change == AudioManager.AUDIOFOCUS_GAIN && pausedByFocus) {
              pausedByFocus = false;
              play();
            }
          }).build();
    }
    return audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
  }

  // --- media session --------------------------------------------------------

  private void setupSession() {
    session = new MediaSession(this, "VideoOynatici");
    session.setCallback(new MediaSession.Callback() {
      @Override public void onPlay() { play(); }
      @Override public void onPause() { pause(); }
      @Override public void onStop() { pause(); }
      @Override public void onSeekTo(long pos) { seekTo(pos); }
      @Override public void onSkipToNext() { next(); }
      @Override public void onSkipToPrevious() { previous(); }
      @Override public void onFastForward() { seekTo(position() + SKIP_MS); }
      @Override public void onRewind() { seekTo(position() - SKIP_MS); }
    });
    session.setActive(true);
  }

  private void publishMetadata() {
    if (session == null || active == null || active.video == null) return;
    VideoStore.Video v = active.video;
    MediaMetadata.Builder b = new MediaMetadata.Builder()
        .putString(MediaMetadata.METADATA_KEY_TITLE, v.title)
        .putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, v.title)
        .putString(MediaMetadata.METADATA_KEY_ALBUM, v.folder == null ? "" : v.folder)
        .putLong(MediaMetadata.METADATA_KEY_DURATION, Math.max(0, active.duration))
        .putLong(MediaMetadata.METADATA_KEY_TRACK_NUMBER, orderPos + 1)
        .putLong(MediaMetadata.METADATA_KEY_NUM_TRACKS, order.length);
    if (cover != null) b.putBitmap(MediaMetadata.METADATA_KEY_ART, cover);
    session.setMetadata(b.build());
  }

  private void publishState() {
    publishState(position());
  }

  /** Position plus its timestamp: readers extrapolate while PLAYING. */
  private void publishState(long at) {
    if (session == null || active == null) return;
    boolean playing = active.playing();
    int state;
    if (playing) state = PlaybackState.STATE_PLAYING;
    else if (active.mp != null && !active.prepared && wantPlaying) state = PlaybackState.STATE_BUFFERING;
    else state = PlaybackState.STATE_PAUSED;
    long actions = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE
        | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SEEK_TO
        | PlaybackState.ACTION_FAST_FORWARD | PlaybackState.ACTION_REWIND
        | PlaybackState.ACTION_STOP | PlaybackState.ACTION_SKIP_TO_PREVIOUS;
    if (nextIndex(true) >= 0) actions |= PlaybackState.ACTION_SKIP_TO_NEXT;
    session.setPlaybackState(new PlaybackState.Builder()
        .setActions(actions)
        .setState(state, Math.max(0, at), playing ? speed : 0f)
        .build());
  }

  // --- views ----------------------------------------------------------------

  private void buildViews() {
    root = new FrameLayout(this);
    root.setBackgroundColor(0xFF000000);

    // The two pictures; the one coming in is brought to the front.
    stage = new FrameLayout(this);
    deckA = new Deck();
    deckB = new Deck();
    stage.addView(deckA.view, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
    stage.addView(deckB.view, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
    active = deckA;
    root.addView(stage, new FrameLayout.LayoutParams(-1, -1));
    root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
      fit(deckA);
      fit(deckB);
      root.post(this::sizeMiddle);   // not inside the layout pass
      if (panelOpen) sizePanel();
    });

    // Big centred feedback ("+10 sn", the drag target, the volume).
    flash = Ui.text(this, "", 26, Ui.TEXT, true);
    flash.setGravity(Gravity.CENTER);
    flash.setPadding(Ui.dp(this, 20), Ui.dp(this, 10), Ui.dp(this, 20), Ui.dp(this, 10));
    Ui.rounded(flash, Ui.OVERLAY, 14);
    flash.setVisibility(View.GONE);
    root.addView(flash, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

    controls = new LinearLayout(this);
    controls.setOrientation(LinearLayout.VERTICAL);

    // Top: back, title, position in the list, lock, list.
    LinearLayout top = new LinearLayout(this);
    top.setGravity(Gravity.CENTER_VERTICAL);
    top.setBackgroundColor(Ui.OVERLAY);
    int p = Ui.dp(this, 12);
    top.setPadding(p, p, p, p);
    TextView back = Ui.text(this, "‹", 30, Ui.TEXT, true);
    back.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 18), 0);
    back.setOnClickListener(v -> finish());
    top.addView(back);
    title = Ui.text(this, "", 18, Ui.TEXT, true);
    title.setSingleLine(true);
    title.setEllipsize(android.text.TextUtils.TruncateAt.END);
    top.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
    counter = Ui.text(this, "", 14, Ui.SUBTEXT, false);
    counter.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
    top.addView(counter);
    top.addView(pill(Dil.t("🎛  Ekolayzır"), v -> {
      toEq = true;
      atEq = new java.lang.ref.WeakReference<>(this);
      startActivity(new Intent(this, EqActivity.class));
    }));
    top.addView(pill("🔒", v -> lock()));
    top.addView(pill(Dil.t("☰  Liste"), v -> openPanel()));
    controls.addView(top, new LinearLayout.LayoutParams(-1, -2));

    // Middle: previous, -10, play/pause, +10, next.
    middle = new LinearLayout(this);
    middle.setGravity(Gravity.CENTER);
    // Large white shapes, sized to be hit easily on the car screen.
    middle.addView(icon(Icon.PREVIOUS, 104, 0.5f, v -> previous()));
    middle.addView(button("−10", v -> { seekTo(position() - SKIP_MS); scheduleHide(); }));
    playButton = icon(Icon.PAUSE, 132, 0.5f, v -> toggle());
    middle.addView(playButton);
    middle.addView(button("+10", v -> { seekTo(position() + SKIP_MS); scheduleHide(); }));
    middle.addView(icon(Icon.NEXT, 104, 0.5f, v -> next()));
    controls.addView(middle, new LinearLayout.LayoutParams(-1, 0, 1));

    // Bottom: elapsed, bar, length, speed.
    LinearLayout bottom = new LinearLayout(this);
    bottom.setGravity(Gravity.CENTER_VERTICAL);
    bottom.setBackgroundColor(Ui.OVERLAY);
    bottom.setPadding(p, p, p, p);
    timeNow = Ui.text(this, "0:00", 15, Ui.TEXT, true);
    bottom.addView(timeNow);
    // As in the music (asked for): held, the line grows thick and follows the
    // finger; let go, the video continues from there and the line thins again.
    seek = new Cubuk(this);
    seek.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 8), 0);
    seek.setListener(new Cubuk.Listener() {
      @Override public void onDrag(long at) {
        dragging = true;
        ui.removeCallbacks(hide);
        timeNow.setText(Ui.clock(at));
      }
      @Override public void onRelease(long at) {
        dragging = false;
        seekTo(at);
        scheduleHide();
      }
      @Override public void onCancel() {
        dragging = false;
        scheduleHide();
      }
    });
    bottom.addView(seek, new LinearLayout.LayoutParams(0, -2, 1));
    timeTotal = Ui.text(this, "--:--", 15, Ui.TEXT, true);
    bottom.addView(timeTotal);
    speedButton = pill(speedLabel(), v -> cycleSpeed());
    bottom.addView(speedButton);
    fullButton = new Icon(this, Icon.FULLSCREEN, 0.5f);
    fullButton.setOnClickListener(v -> setFullscreen(!fullscreen));
    bottom.addView(fullButton, new LinearLayout.LayoutParams(Ui.dp(this, 52), Ui.dp(this, 52)));
    controls.addView(bottom, new LinearLayout.LayoutParams(-1, -2));

    root.addView(controls, new FrameLayout.LayoutParams(-1, -1));

    buildPanel();

    // Locked: every touch is ignored except this pill.
    lockPill = Ui.text(this, Dil.t("🔒  Kilitli · açmak için dokun"), 15, Ui.TEXT, true);
    lockPill.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 10));
    Ui.rounded(lockPill, Ui.OVERLAY, 20);
    lockPill.setVisibility(View.GONE);
    lockPill.setOnClickListener(v -> unlock());
    FrameLayout.LayoutParams lockLp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
    lockLp.setMargins(0, Ui.dp(this, 16), Ui.dp(this, 16), 0);
    root.addView(lockPill, lockLp);

    // Full screen: bars and controls are gone, only this stays, bottom right.
    exitFull = new Icon(this, Icon.EXIT_FULLSCREEN, 0.45f).withBackdrop();
    exitFull.setOnClickListener(v -> setFullscreen(false));
    exitFull.setVisibility(View.GONE);
    FrameLayout.LayoutParams exitLp = new FrameLayout.LayoutParams(
        Ui.dp(this, 56), Ui.dp(this, 56), Gravity.BOTTOM | Gravity.END);
    exitLp.setMargins(0, 0, Ui.dp(this, 16), Ui.dp(this, 16));
    root.addView(exitFull, exitLp);

    taps = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
      @Override public boolean onDown(MotionEvent e) { return true; }

      @Override public boolean onSingleTapConfirmed(MotionEvent e) {
        if (controls.getVisibility() == View.VISIBLE) hideControls();
        else showControls();
        return true;
      }

      // Double tap on the left/right third: -10/+10; in the middle: play/pause.
      @Override public boolean onDoubleTap(MotionEvent e) {
        float x = e.getX() / root.getWidth();
        if (x < 0.35f) {
          seekTo(position() - SKIP_MS);
          showFlash(Dil.t("−10 sn"), 700);
        } else if (x > 0.65f) {
          seekTo(position() + SKIP_MS);
          showFlash(Dil.t("+10 sn"), 700);
        } else {
          toggle();
        }
        return true;
      }
    });
    slop = ViewConfiguration.get(this).getScaledTouchSlop() * 2;
    root.setOnTouchListener((v, e) -> onScreenTouch(e));
    controls.setOnTouchListener((v, e) -> onScreenTouch(e));
    setContentView(root);
  }

  /** The −10 / +10 buttons: text in the same 104 dp round touch area. */
  private TextView button(String label, View.OnClickListener click) {
    TextView b = Ui.text(this, label, 34, Ui.ICON, true);   // a key, like the icons
    b.setGravity(Gravity.CENTER);
    b.setBackground(new android.graphics.drawable.RippleDrawable(
        android.content.res.ColorStateList.valueOf(0x40FFFFFF), null,
        new android.graphics.drawable.ShapeDrawable(new android.graphics.drawable.shapes.OvalShape())));
    b.setLayoutParams(middleParams(104));
    b.setOnClickListener(click);
    return b;
  }

  private Icon icon(int kind, int sizeDp, float scale, View.OnClickListener click) {
    Icon i = new Icon(this, kind, scale);
    i.setLayoutParams(middleParams(sizeDp));
    i.setOnClickListener(click);
    return i;
  }

  /**
   * The buttons are designed for 104/132 dp, but the Pi's screen can be
   * narrow (measured 640 px at 200 dpi = 512 dp). When the row does not fit
   * it is scaled down as a whole, keeping the proportions; never up.
   */
  private void sizeMiddle() {
    int width = root.getWidth();
    if (width == 0 || width == middleWidth || middle == null) return;
    middleWidth = width;
    float need = 0;
    for (int i = 0; i < middle.getChildCount(); i++) {
      View c = middle.getChildAt(i);
      Object base = c.getTag(R_BASE);
      if (base == null) {
        c.setTag(R_BASE, c.getLayoutParams().width);
        base = c.getLayoutParams().width;
      }
      need += (Integer) base + Ui.dp(this, 16);
    }
    float scale = Math.min(1f, (width - Ui.dp(this, 16)) / need);
    for (int i = 0; i < middle.getChildCount(); i++) {
      View c = middle.getChildAt(i);
      int size = Math.round((Integer) c.getTag(R_BASE) * scale);
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
      int m = Math.round(Ui.dp(this, 8) * scale);
      lp.setMargins(m, 0, m, 0);
      c.setLayoutParams(lp);
      if (c instanceof TextView) {
        ((TextView) c).setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 34 * scale);
      }
    }
  }

  /** View tag key for a middle button's designed size (any id-like int works). */
  private static final int R_BASE = 0x7f0a0001;

  private LinearLayout.LayoutParams middleParams(int sizeDp) {
    int size = Ui.dp(this, sizeDp);
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
    lp.setMargins(Ui.dp(this, 8), 0, Ui.dp(this, 8), 0);
    return lp;
  }

  private TextView pill(String label, View.OnClickListener click) {
    TextView t = Ui.text(this, label, 15, Ui.TEXT, true);
    t.setGravity(Gravity.CENTER);
    t.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
    Ui.rounded(t, Ui.CARD, 18);
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
    lp.setMargins(Ui.dp(this, 6), 0, Ui.dp(this, 6), 0);
    t.setLayoutParams(lp);
    t.setOnClickListener(click);
    return t;
  }

  // --- gestures ----------------------------------------------------------------
  // Horizontal drag anywhere: the target time is shown while dragging and the
  // video jumps there when the finger lifts. Vertical drag: volume. A drag
  // that starts at the right edge towards the left opens the list.

  private static final int DRAG_NONE = 0, DRAG_SEEK = 1, DRAG_VOLUME = 2, DRAG_EDGE = 3,
      DRAG_SWALLOW = 4;
  private GestureDetector taps;
  private int slop;
  private int dragMode;
  private float downX, downY;
  private boolean edgeStart;
  private long dragBase, dragTarget;
  private int volumeBase;

  private boolean onScreenTouch(MotionEvent e) {
    if (locked) return true;
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        downX = e.getX();
        downY = e.getY();
        dragMode = DRAG_NONE;
        edgeStart = downX > root.getWidth() - Ui.dp(this, 36);
        if (panelOpen) {
          // A touch beside the list closes it and does nothing else.
          closePanel();
          dragMode = DRAG_SWALLOW;
          return true;
        }
        break;
      case MotionEvent.ACTION_MOVE: {
        float dx = e.getX() - downX, dy = e.getY() - downY;
        if (dragMode == DRAG_NONE && Math.hypot(dx, dy) > slop) {
          if (edgeStart && dx < 0 && Math.abs(dx) > Math.abs(dy)) {
            dragMode = DRAG_EDGE;
          } else if (Math.abs(dx) > Math.abs(dy)) {
            if (active.prepared && active.duration > 0) {
              dragMode = DRAG_SEEK;
              dragBase = position();
              dragTarget = dragBase;
              dragging = true;
              ui.removeCallbacks(hide);
            } else {
              dragMode = DRAG_SWALLOW;
            }
          } else {
            dragMode = DRAG_VOLUME;
            volumeBase = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
          }
          MotionEvent cancel = MotionEvent.obtain(e);
          cancel.setAction(MotionEvent.ACTION_CANCEL);
          taps.onTouchEvent(cancel);
          cancel.recycle();
        }
        if (dragMode == DRAG_SEEK) dragSeek(dx);
        else if (dragMode == DRAG_VOLUME) dragVolume(dy);
        else if (dragMode == DRAG_EDGE && dx < -Ui.dp(this, 48)) {
          openPanel();
          dragMode = DRAG_SWALLOW;
        }
        break;
      }
      case MotionEvent.ACTION_UP:
      case MotionEvent.ACTION_CANCEL: {
        int mode = dragMode;
        dragMode = DRAG_NONE;
        if (mode == DRAG_SEEK) {
          dragging = false;
          if (e.getActionMasked() == MotionEvent.ACTION_UP) seekTo(dragTarget);
          hideFlashSoon();
          scheduleHide();
        } else if (mode == DRAG_VOLUME) {
          hideFlashSoon();
        }
        if (mode != DRAG_NONE) return true;
        break;
      }
      default:
        break;
    }
    if (dragMode == DRAG_NONE) taps.onTouchEvent(e);
    return true;
  }

  /**
   * The whole screen width covers the whole video, between 3 and 30 minutes.
   * (Was half the video, 1-10 minutes: a drag to the screen edge moved only
   * 15-20 s on short videos, 8 Dec 2026.)
   */
  private void dragSeek(float dx) {
    long d = active.duration;
    long span = Math.max(180_000, Math.min(1_800_000, d));
    long target = dragBase + (long) (dx / Math.max(1, root.getWidth()) * span);
    target = Math.max(0, Math.min(target, d - 500));
    dragTarget = target;
    seek.setProgress((int) target);
    timeNow.setText(Ui.clock(target));
    long diff = target - dragBase;
    // Target, the jump, and what is left of the video from there.
    showFlash(Ui.clock(target) + "\n" + (diff < 0 ? "−" : "+") + Ui.clock(Math.abs(diff))
        + "\n" + Dil.f("Kalan %s", Ui.clock(d - target)), 0);
  }

  /** 70 % of the screen height covers the whole volume range. */
  private void dragVolume(float dy) {
    int max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
    int v = volumeBase + Math.round(-dy / (root.getHeight() * 0.7f) * max);
    v = Math.max(0, Math.min(max, v));
    if (v != audio.getStreamVolume(AudioManager.STREAM_MUSIC)) {
      audio.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0);
    }
    showFlash(Dil.f("Ses  %s / %s", v, max), 0);
  }

  // --- lock -------------------------------------------------------------------

  private void lock() {
    locked = true;
    closePanel();
    controls.setVisibility(View.GONE);
    exitFull.setVisibility(View.GONE);
    lockPill.setVisibility(View.VISIBLE);
    immersive();
  }

  private void unlock() {
    locked = false;
    lockPill.setVisibility(View.GONE);
    if (fullscreen) exitFull.setVisibility(View.VISIBLE);
    showControls();
  }

  /**
   * Full screen hides Android's bars and this player's controls; only the
   * exit icon stays, bottom right. A tap shows the controls over the picture
   * (bars stay hidden) and the exit icon makes room for them. Leaving full
   * screen brings everything back as before.
   */
  private void setFullscreen(boolean on) {
    fullscreen = on;
    fullButton.setKind(on ? Icon.EXIT_FULLSCREEN : Icon.FULLSCREEN);
    if (on) {
      closePanel();
      ui.removeCallbacks(hide);
      controls.setVisibility(View.GONE);
      exitFull.setVisibility(View.VISIBLE);
    } else {
      exitFull.setVisibility(View.GONE);
    }
    immersive();
    if (!on) showControls();
  }

  // --- list panel -------------------------------------------------------------
  // A third of the screen from the right: the toggles, then the play order
  // with the current video marked and the following ones under it.

  private void buildPanel() {
    panel = new LinearLayout(this);
    panel.setOrientation(LinearLayout.VERTICAL);
    panel.setBackgroundColor(Ui.panel());
    panel.setClickable(true);   // touches on the panel stay on the panel
    int p = Ui.dp(this, 12);
    panel.setPadding(p, p, p, 0);

    LinearLayout head = new LinearLayout(this);
    head.setGravity(Gravity.CENTER_VERTICAL);
    TextView h = Ui.text(this, Dil.t("Oynatma listesi"), 18, Ui.TEXT, true);
    head.addView(h, new LinearLayout.LayoutParams(0, -2, 1));
    panelCount = Ui.text(this, "", 13, Ui.SUBTEXT, false);
    panelCount.setPadding(0, 0, Ui.dp(this, 10), 0);
    head.addView(panelCount);
    TextView close = Ui.text(this, "✕", 20, Ui.TEXT, true);
    close.setPadding(Ui.dp(this, 10), Ui.dp(this, 4), Ui.dp(this, 6), Ui.dp(this, 4));
    close.setOnClickListener(v -> closePanel());
    head.addView(close);
    panel.addView(head);

    LinearLayout row1 = new LinearLayout(this);
    row1.setPadding(0, Ui.dp(this, 10), 0, 0);
    shuffleChip = chip(v -> setShuffle(!shuffle));
    repeatChip = chip(v -> cycleRepeat());
    row1.addView(shuffleChip, new LinearLayout.LayoutParams(0, -2, 1));
    row1.addView(repeatChip, new LinearLayout.LayoutParams(0, -2, 1));
    panel.addView(row1);

    LinearLayout row2 = new LinearLayout(this);
    row2.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 10));
    edgeChip = chip(v -> setSkipEdges(!skipEdges));
    mixChip = chip(v -> setMix(!mix));
    row2.addView(edgeChip, new LinearLayout.LayoutParams(0, -2, 1));
    row2.addView(mixChip, new LinearLayout.LayoutParams(0, -2, 1));
    panel.addView(row2);

    queue = new ListView(this);
    queue.setDivider(null);
    queue.setSelector(new android.graphics.drawable.ColorDrawable(0));
    queueAdapter = new BaseAdapter() {
      @Override public int getCount() { return order.length; }
      @Override public Object getItem(int i) { return playlist.get(order[i]); }
      @Override public long getItemId(int i) { return i; }

      @Override public View getView(int i, View convert, ViewGroup parent) {
        Row r = convert == null ? new Row() : (Row) convert.getTag();
        VideoStore.Video v = playlist.get(order[i]);
        r.title.setText(v.title);
        String label;
        if (i == orderPos) label = Dil.t("▶  Şimdi oynuyor");
        else if (i == orderPos + 1) label = Dil.t("Sıradaki") + (v.duration > 0 ? "  ·  " + Ui.time(v.duration) : "");
        else label = v.duration > 0 ? Ui.time(v.duration) : "";
        r.sub.setText(label);
        r.sub.setTextColor(i == orderPos ? Ui.ACCENT : Ui.SUBTEXT);
        Ui.rounded(r.root, i == orderPos ? Ui.ACCENT_DIM : 0x00000000, 10);
        r.root.setAlpha(i < orderPos ? 0.55f : 1f);   // already played in this round
        Thumbs.load(PlayerActivity.this, v, r.thumb);
        // "•••" at the top right: new name or delete, also for the video playing.
        r.more.setOnClickListener(x -> manageInList(v));
        return r.root;
      }
    };
    queue.setAdapter(queueAdapter);
    queue.setOnItemClickListener((parent, view, i, id) -> pickFromQueue(i));
    panel.addView(queue, new LinearLayout.LayoutParams(-1, 0, 1));

    panel.setVisibility(View.GONE);
    root.addView(panel, new FrameLayout.LayoutParams(Ui.dp(this, 320), -1, Gravity.END));
  }

  private final class Row {
    final LinearLayout root = new LinearLayout(PlayerActivity.this);
    final ImageView thumb = new ImageView(PlayerActivity.this);
    final TextView title = Ui.text(PlayerActivity.this, "", 14, Ui.TEXT, true);
    final TextView sub = Ui.text(PlayerActivity.this, "", 12, Ui.SUBTEXT, false);
    final TextView more = Ui.text(PlayerActivity.this, "", 14, Ui.TEXT, true);

    Row() {
      int p = Ui.dp(PlayerActivity.this, 6);
      root.setPadding(p, p, p, p);
      root.setGravity(Gravity.CENTER_VERTICAL);
      thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
      thumb.setClipToOutline(true);
      Ui.rounded(thumb, Ui.CARD, 6);
      root.addView(thumb, new LinearLayout.LayoutParams(
          Ui.dp(PlayerActivity.this, 112), Ui.dp(PlayerActivity.this, 63)));
      LinearLayout texts = new LinearLayout(PlayerActivity.this);
      texts.setOrientation(LinearLayout.VERTICAL);
      texts.setPadding(Ui.dp(PlayerActivity.this, 10), 0, 0, 0);
      title.setMaxLines(2);
      title.setEllipsize(android.text.TextUtils.TruncateAt.END);
      texts.addView(title);
      texts.addView(sub);
      root.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
      // Top right of the row, as the song rows' (MusicActivity.inListMenu).
      more.setText("•••");
      more.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP);
      int edge = Ui.dp(PlayerActivity.this, 40);
      LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(edge, edge);
      mp.gravity = Gravity.TOP;
      root.addView(more, mp);
      root.setTag(this);
    }
  }

  private TextView chip(View.OnClickListener click) {
    TextView t = Ui.text(this, "", 13, Ui.TEXT, true);
    t.setGravity(Gravity.CENTER);
    t.setSingleLine(true);
    t.setEllipsize(android.text.TextUtils.TruncateAt.END);
    t.setPadding(Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10));
    t.setOnClickListener(click);
    return t;
  }

  private void styleChip(TextView chip, String label, boolean on) {
    chip.setText(label);
    Ui.rounded(chip, on ? Ui.ACCENT_DIM : Ui.CARD, 16);
    ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) chip.getLayoutParams();
    if (lp != null) {
      lp.setMargins(Ui.dp(this, 3), 0, Ui.dp(this, 3), 0);
      chip.setLayoutParams(lp);
    }
  }

  private void refreshPanel() {
    if (panel == null) return;
    styleChip(shuffleChip, Dil.t("🔀  Karıştır"), shuffle);
    styleChip(repeatChip, (repeat == 2 ? "🔂  " : "🔁  ") + Dil.t(REPEAT_LABEL[repeat]).substring(8), repeat != 0);
    styleChip(edgeChip, Dil.t("⏭  Baş/son 10 sn atla"), skipEdges);
    styleChip(mixChip, Dil.t("🎚  Mix geçiş"), mix);
    panelCount.setText(Dil.n(order.length, "video"));
    queueAdapter.notifyDataSetChanged();
  }

  private void sizePanel() {
    ViewGroup.LayoutParams lp = panel.getLayoutParams();
    int w = Math.max(Ui.dp(this, 300), root.getWidth() / 3);
    if (lp.width != w) {
      lp.width = w;
      panel.setLayoutParams(lp);
    }
  }

  // --- the list panel closes itself after 30 s without a touch ----------------------

  private static final long PANEL_IDLE_MS = 30_000;
  private final Runnable panelIdle = this::closePanel;

  /** A touch while the list is open: the 30 s start again. */
  private void panelTouched() {
    ui.removeCallbacks(panelIdle);
    if (panelOpen) ui.postDelayed(panelIdle, PANEL_IDLE_MS);
  }

  @Override public boolean dispatchTouchEvent(MotionEvent e) {
    if (panelOpen) panelTouched();
    return super.dispatchTouchEvent(e);
  }

  private void openPanel() {
    if (panelOpen) return;
    panelOpen = true;
    sizePanel();
    refreshPanel();
    controls.setVisibility(View.GONE);
    exitFull.setVisibility(View.GONE);   // would sit on the list's corner
    panel.setVisibility(View.VISIBLE);
    panel.setTranslationX(panel.getLayoutParams().width);
    panel.animate().translationX(0).setDuration(180).start();
    queue.setSelection(Math.max(0, orderPos - 1));
    panelTouched();
  }

  private void closePanel() {
    ui.removeCallbacks(panelIdle);
    if (!panelOpen) return;
    panelOpen = false;
    if (fullscreen && !locked) exitFull.setVisibility(View.VISIBLE);
    panel.animate().translationX(panel.getWidth()).setDuration(160)
        .withEndAction(() -> { if (!panelOpen) panel.setVisibility(View.GONE); }).start();
    immersive();
  }

  // --- overlay helpers ------------------------------------------------------------

  /** `ms` 0: stays until hideFlashSoon(). */
  private void showFlash(String s, long ms) {
    flash.setText(s);
    flash.setVisibility(View.VISIBLE);
    ui.removeCallbacks(hideFlash);
    if (ms > 0) ui.postDelayed(hideFlash, ms);
  }

  private void hideFlashSoon() {
    ui.removeCallbacks(hideFlash);
    ui.postDelayed(hideFlash, 500);
  }

  private final Runnable hideFlash = () -> flash.setVisibility(View.GONE);
  private final Runnable hide = this::hideControls;

  private void showControls() {
    if (locked || panelOpen) return;
    // In full screen a tap brings the controls over the picture too; Android's
    // bars stay hidden, and the bottom bar's own button leaves full screen.
    controls.setVisibility(View.VISIBLE);
    exitFull.setVisibility(View.GONE);
    scheduleHide();
  }

  private void hideControls() {
    if (dragging) return;
    controls.setVisibility(View.GONE);
    if (fullscreen && !locked && !panelOpen) exitFull.setVisibility(View.VISIBLE);
    immersive();
  }

  private void scheduleHide() {
    ui.removeCallbacks(hide);
    if (active.playing()) ui.postDelayed(hide, HIDE_AFTER_MS);
  }

  /**
   * Normally not full screen (asked for on 2 Dec 2026): the status bar and
   * Android's own back/home/recents buttons stay visible, in black, and the
   * video is laid out between them. The full screen button hides them.
   */
  private void immersive() {
    getWindow().setStatusBarColor(0xFF000000);
    getWindow().setNavigationBarColor(0xFF000000);
    if (android.os.Build.VERSION.SDK_INT < 30) {
      immersiveOld();
      return;
    }
    WindowInsetsController c = getWindow().getInsetsController();
    if (c == null) return;
    if (fullscreen) {
      c.hide(WindowInsets.Type.systemBars());
      c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
    } else {
      c.show(WindowInsets.Type.systemBars());
      c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_DEFAULT);
    }
  }

  /** Android 10 (a test tablet): the same with the older flags. */
  @SuppressWarnings("deprecation")
  private void immersiveOld() {
    View d = getWindow().getDecorView();
    d.setSystemUiVisibility(fullscreen
        ? View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        : View.SYSTEM_UI_FLAG_VISIBLE);
  }

  /** Letterboxes a picture inside the screen at the video's own ratio. */
  private void fit(Deck d) {
    int w = root.getWidth(), h = root.getHeight();
    if (w == 0 || h == 0 || d.vw == 0 || d.vh == 0) return;
    float scale = Math.min((float) w / d.vw, (float) h / d.vh);
    d.view.setLayoutParams(new FrameLayout.LayoutParams(
        Math.round(d.vw * scale), Math.round(d.vh * scale), Gravity.CENTER));
  }
}
