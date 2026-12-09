package com.teslaandroid.oynatici;

import android.app.Activity;
import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The strip at the bottom of the library screens: the music playing (cover,
 * song, "3 / 25", play/pause, next), or, when the app was closed or the
 * music stopped, the unfinished song of the last list: play continues it
 * where it stopped. A tap opens the music screen. Hidden when there is
 * neither.
 */
final class MiniBar implements MusicService.Listener {
  final LinearLayout view;
  private final ImageView thumb;
  private final TextView title, sub, caption;
  private final Dans dans;
  private final Icon play;
  private long shownSong = Long.MIN_VALUE;
  private android.graphics.Bitmap shownCover;
  private final Activity activity;
  private VideoStore.Video saved;   // the last list's song while no music runs
  private int loads;
  private boolean onlyPlaying;      // the library's video side: shown only while music plays

  MiniBar(Activity a) {
    activity = a;
    view = new LinearLayout(a);
    view.setGravity(Gravity.CENTER_VERTICAL);
    view.setBackgroundColor(Ui.SURFACE);
    int p = Ui.dp(a, 8);
    view.setPadding(p, p, p, p);
    thumb = new ImageView(a);
    thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
    thumb.setClipToOutline(true);
    Ui.rounded(thumb, Ui.CARD, 6);
    int edge = Ui.dp(a, 52);
    // The cover, with three bars jumping over it while the music plays.
    android.widget.FrameLayout art = new android.widget.FrameLayout(a);
    art.setClipToOutline(true);
    Ui.rounded(art, Ui.CARD, 6);
    art.addView(thumb, new android.widget.FrameLayout.LayoutParams(-1, -1));
    dans = new Dans(a);
    art.addView(dans, new android.widget.FrameLayout.LayoutParams(-1, -1));
    view.addView(art, new LinearLayout.LayoutParams(edge, edge));

    LinearLayout texts = new LinearLayout(a);
    texts.setOrientation(LinearLayout.VERTICAL);
    texts.setPadding(Ui.dp(a, 12), 0, Ui.dp(a, 8), 0);
    title = Ui.text(a, "", 15, Ui.TEXT, true);
    title.setSingleLine(true);
    title.setEllipsize(android.text.TextUtils.TruncateAt.END);
    sub = Ui.text(a, "", 12, Ui.SUBTEXT, false);
    sub.setSingleLine(true);
    sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
    // "Şuan çalan" on the library's video side, beside the last video.
    caption = Ui.text(a, Dil.t("Şuan çalan"), 11, Ui.ACCENT, true);
    caption.setVisibility(View.GONE);
    texts.addView(caption);
    texts.addView(title);
    texts.addView(sub);
    view.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));

    play = new Icon(a, Icon.PLAY, 0.5f);
    play.setOnClickListener(v -> {
      MusicService s = MusicService.instance;
      if (s != null && s.song() != null) s.toggle();
      else if (saved != null) MusicService.open(a, Ui.lastIds(a, Ui.MUSIC),
          Ui.lastIndex(a, Ui.MUSIC), Ui.lastName(a, Ui.MUSIC), true);
    });
    int button = Ui.dp(a, 60);
    view.addView(play, new LinearLayout.LayoutParams(button, button));
    Icon next = new Icon(a, Icon.NEXT, 0.45f);
    next.setOnClickListener(v -> {
      MusicService s = MusicService.instance;
      if (s != null && s.song() != null) s.next();
    });
    view.addView(next, new LinearLayout.LayoutParams(button, button));

    view.setOnClickListener(v -> {
      MusicService s = MusicService.instance;
      Intent in = new Intent(a, MusicActivity.class);
      if ((s == null || s.song() == null) && saved != null) {
        // Continue the last list where it stopped.
        in.putExtra("ids", Ui.lastIds(a, Ui.MUSIC)).putExtra("index", Ui.lastIndex(a, Ui.MUSIC))
            .putExtra("name", Ui.lastName(a, Ui.MUSIC)).putExtra("devam", true);
      }
      a.startActivity(in);
    });
    view.setVisibility(View.GONE);
  }

  /** From the screen's onResume. */
  void start() {
    MusicService.listen(this);
    onMusicChanged();
    loadSaved();
  }

  /** The last music list's current song, read off the UI thread. */
  private void loadSaved() {
    final int load = ++loads;
    new Thread(() -> {
      long[] ids = Ui.lastIds(activity, Ui.MUSIC);
      int i = Ui.lastIndex(activity, Ui.MUSIC);
      VideoStore.Video v = null;
      if (i >= 0 && i < ids.length) {
        java.util.List<VideoStore.Video> found = MusicStore.byIds(activity, new long[] {ids[i]});
        if (!found.isEmpty()) v = found.get(0);
      }
      final VideoStore.Video got = v;
      activity.runOnUiThread(() -> {
        if (load != loads) return;
        saved = got;
        onMusicChanged();
      });
    }).start();
  }

  /**
   * On the library's video side: shown only while music plays, as "Şu an
   * çalıyor" beside the last video; paused or stopped, it goes and the last
   * video has the whole strip.
   */
  void onlyWhilePlaying(boolean only) {
    if (only == onlyPlaying) return;
    onlyPlaying = only;
    onMusicChanged();
  }

  /** From the screen's onPause. */
  void stop() {
    MusicService.unlisten(this);
    dans.setPlaying(false);
  }

  @Override public void onMusicChanged() {
    MusicService s = MusicService.instance;
    VideoStore.Video v = s == null ? null : s.song();
    if (v == null) {
      showSaved();
      return;
    }
    if (onlyPlaying && !s.playing()) {
      view.setVisibility(View.GONE);
      dans.setPlaying(false);
      return;
    }
    view.setVisibility(View.VISIBLE);
    caption.setVisibility(onlyPlaying ? View.VISIBLE : View.GONE);
    dans.setPlaying(s.playing());
    title.setText(v.title);
    String by = MusicStore.byline(v);
    String place = Sira.place(s.sira.pos, s.sira.index, s.sira.order.length, s.sira.shuffle);
    sub.setText(place + "  ·  " + (by.isEmpty() ? v.folder : by));
    play.setKind(s.playing() ? Icon.PAUSE : Icon.PLAY);
    if (v.id != shownSong || s.cover() != shownCover) {
      shownSong = v.id;
      shownCover = s.cover();
      thumb.setImageBitmap(shownCover != null ? shownCover : Thumbs.note());
    }
  }

  /** No music running: the unfinished song, ready to continue. */
  private void showSaved() {
    view.setVisibility(saved == null || onlyPlaying ? View.GONE : View.VISIBLE);
    caption.setVisibility(View.GONE);
    dans.setPlaying(false);
    if (saved == null || onlyPlaying) return;
    title.setText(saved.title);
    long at = Ui.songPosition(activity, saved.id);
    String by = MusicStore.byline(saved);
    sub.setText(Dil.t("▶  Kaldığın yerden devam") + (at > 0 ? "  ·  " + Ui.time(at) : "")
        + (by.isEmpty() ? "" : "  ·  " + by));
    play.setKind(Icon.PLAY);
    shownSong = Long.MIN_VALUE;
    shownCover = null;
    Thumbs.load(activity, saved, thumb);
  }
}
