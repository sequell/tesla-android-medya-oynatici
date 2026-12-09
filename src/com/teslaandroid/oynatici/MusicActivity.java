package com.teslaandroid.oynatici;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

/**
 * The music screen: cover, song, bar, big buttons, and the list that opens
 * from the right edge like the video player's. It only shows MusicService
 * and sends it the taps; leaving the screen does not stop the music.
 */
public class MusicActivity extends Activity implements MusicService.Listener {
  private final Handler ui = new Handler(Looper.getMainLooper());
  private FrameLayout root;
  private LinearLayout body, info, panel;
  private ImageView cover;
  private FrameLayout art;          // the cover, and on a squat screen the bars over its lower part
  private Spektrum artBars;
  private LinearLayout buttons;
  private boolean squat;            // wide but low (the car's browser window): everything made to fit
  private String placeText = "", listText = "";
  private TextView title, byline, counter, place, timeNow, timeTotal, empty, flash;
  private TextView shuffleChip, orderChip, repeatChip;
  private TextView pShuffle, pOrder, pRepeat, pMix, pEdges, pSilence, playedCount, panelCount;
  private Icon playButton;
  private Cubuk seek;
  private Spektrum spektrum;
  private ListView queue;
  private BaseAdapter queueAdapter;
  private boolean dragging;
  private boolean panelOpen;
  private int coverSize;
  private long shownSong = Long.MIN_VALUE;
  private android.graphics.Bitmap shownCover;

  /** The theme this screen was built with; a newer one builds it again (see onResume). */
  private int themeSeen = Ui.themeVersion;

  @Override protected void onCreate(Bundle saved) {
    super.onCreate(saved);
    getWindow().setStatusBarColor(Ui.BG);
    getWindow().setNavigationBarColor(Ui.BG);
    slop = ViewConfiguration.get(this).getScaledTouchSlop() * 2;
    buildViews();
    if (saved == null) startFrom(getIntent());
  }

  @Override protected void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    setIntent(intent);
    startFrom(intent);
  }

  /** A list from a folder, the bottom bar or a shuffle button, or a file from another app. */
  private void startFrom(Intent in) {
    long[] ids = in.getLongArrayExtra("ids");
    // Until the service has the song, "Çalan şarkı yok" would be wrong.
    if (ids != null || in.getData() != null) empty.setText(Dil.t("Yükleniyor…"));
    if (ids != null) {
      MusicService.open(this, ids, in.getIntExtra("index", 0), in.getStringExtra("name"),
          in.getBooleanExtra("devam", false), in.getIntExtra("nasil", MusicService.AS_SET));
    } else if (in.getData() != null) {
      MusicService.open(this, in.getData());
    }
  }

  @Override protected void onResume() {
    super.onResume();
    if (themeSeen != Ui.themeVersion) {
      recreate();
      return;
    }
    MusicService.listen(this);
    onMusicChanged();
    ui.post(ticker);
    spektrum.run(true);
    artBars.run(true);
  }

  @Override protected void onPause() {
    super.onPause();
    MusicService.unlisten(this);
    ui.removeCallbacks(ticker);
    spektrum.run(false);
    artBars.run(false);
  }

  @Override public void onBackPressed() {
    if (panelOpen) {
      closePanel();
      return;
    }
    super.onBackPressed();
  }

  // --- showing the service ----------------------------------------------------

  @Override public void onMusicChanged() {
    MusicService s = MusicService.instance;
    VideoStore.Video v = s == null ? null : s.song();
    empty.setVisibility(v == null ? View.VISIBLE : View.GONE);
    body.setVisibility(v == null ? View.INVISIBLE : View.VISIBLE);
    if (v == null) {
      queueAdapter.notifyDataSetChanged();
      closePanel();
      return;
    }
    empty.setText(Dil.t("Çalan şarkı yok"));
    if (s.takeListEnded()) showFlash(Dil.t("Liste bitti"), 1500);
    title.setText(v.title);
    String by = MusicStore.byline(v);
    byline.setText(by.isEmpty() ? v.folder : by);
    Sira o = s.sira;
    String c = Sira.place(o.pos, o.index, o.order.length, o.shuffle);
    placeText = Dil.f(o.shuffle ? "Şarkı %s  ·  karışık" : "Şarkı %s", c);
    listText = s.listName() == null ? "" : Dil.list(s.listName());
    place.setText(placeText);
    showCounter();
    playButton.setKind(s.playing() ? Icon.PAUSE : Icon.PLAY);
    spektrum.run(true);   // wakes the bars after a pause
    artBars.run(true);
    timeTotal.setText(Ui.time(s.duration()));
    seek.setMax(s.duration());
    if (v.id != shownSong || s.cover() != shownCover) {
      shownSong = v.id;
      shownCover = s.cover();
      cover.setImageBitmap(shownCover != null ? shownCover : Thumbs.note());
    }
    String repeat = (o.repeat == 2 ? "🔂  " : "🔁  ") + Dil.t(MusicService.REPEAT_LABEL[o.repeat]).substring(8);
    styleChip(shuffleChip, Dil.t("🔀  Karıştır"), o.shuffle);
    styleChip(orderChip, Dil.t("➡  Sırayla"), !o.shuffle);
    styleChip(repeatChip, repeat, o.repeat != 0);
    styleChip(pShuffle, Dil.t("🔀  Karıştır"), o.shuffle);
    styleChip(pOrder, Dil.t("➡  Sırayla"), !o.shuffle);
    styleChip(pRepeat, repeat, o.repeat != 0);
    styleChip(pMix, Dil.t("🎚  Mix geçiş"), s.mix());
    styleChip(pEdges, Dil.t("⏭  Baş/son 10 sn atla"), s.skipEdges());
    styleChip(pSilence, Dil.t("🔇  Sessizi atla"), s.skipSilence());
    panelCount.setText(Dil.n(o.order.length, "şarkı"));
    playedCount.setText(Dil.f("Çalınan: %d / %d", o.played.size(), o.order.length));
    queueAdapter.notifyDataSetChanged();
    tick();
  }

  private void tick() {
    MusicService s = MusicService.instance;
    if (s == null || dragging || seek.held()) return;
    long at = s.position();
    seek.setProgress(at);
    timeNow.setText(Ui.clock(at));
  }

  private final Runnable ticker = new Runnable() {
    @Override public void run() {
      tick();
      ui.postDelayed(this, 250);
    }
  };

  private interface Command {
    void run(MusicService s);
  }

  private View.OnClickListener tap(Command c) {
    return v -> {
      MusicService s = MusicService.instance;
      if (s != null) c.run(s);
    };
  }

  private void reshuffle(MusicService s) {
    s.setShuffle(true);
    showFlash(Dil.t("Karıştırıldı"), 900);
  }

  // --- views ---------------------------------------------------------------------

  private void buildViews() {
    root = new FrameLayout(this);
    root.setBackgroundColor(Ui.BG);
    LinearLayout column = new LinearLayout(this);
    column.setOrientation(LinearLayout.VERTICAL);

    // Top: back, list name and place in it, the list.
    LinearLayout top = new LinearLayout(this);
    top.setGravity(Gravity.CENTER_VERTICAL);
    top.setBackgroundColor(Ui.SURFACE);
    int p = Ui.dp(this, 12);
    top.setPadding(p, p, p, p);
    TextView back = Ui.text(this, "‹", 34, Ui.TEXT, true);
    back.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 22), 0);
    back.setOnClickListener(v -> finish());
    top.addView(back);
    counter = Ui.text(this, "", 16, Ui.SUBTEXT, false);
    counter.setSingleLine(true);
    counter.setEllipsize(android.text.TextUtils.TruncateAt.END);
    top.addView(counter, new LinearLayout.LayoutParams(0, -2, 1));
    TextView eqPill = pill(Dil.t("🎛  Ekolayzır"), v -> startActivity(new Intent(this, EqActivity.class)));
    LinearLayout.LayoutParams eqLp = new LinearLayout.LayoutParams(-2, -2);
    eqLp.setMargins(0, 0, Ui.dp(this, 10), 0);
    top.addView(eqPill, eqLp);
    top.addView(pill(Dil.t("☰  Liste"), v -> openPanel()));
    column.addView(top, new LinearLayout.LayoutParams(-1, -2));

    // Body: the cover beside the song on a wide screen, above it on a tall one.
    body = new LinearLayout(this);
    body.setGravity(Gravity.CENTER);
    int b = Ui.dp(this, 16);
    body.setPadding(b, b, b, b);
    art = new FrameLayout(this);
    art.setClipToOutline(true);
    Ui.rounded(art, Ui.CARD, 14);
    cover = new ImageView(this);
    cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
    art.addView(cover, new FrameLayout.LayoutParams(-1, -1));
    // On a squat screen the bars have no room beside the buttons: they go over the cover.
    artBars = new Spektrum(this);
    artBars.setSource(barsSource);
    artBars.setBackground(new android.graphics.drawable.GradientDrawable(
        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
        new int[] {0x00000000, 0xB0000000}));
    artBars.setVisibility(View.GONE);
    art.addView(artBars, new FrameLayout.LayoutParams(-1, 0, Gravity.BOTTOM));
    body.addView(art, new LinearLayout.LayoutParams(0, 0));

    info = new LinearLayout(this);
    info.setOrientation(LinearLayout.VERTICAL);
    info.setGravity(Gravity.CENTER_VERTICAL);
    // Which song of the folder (or of all songs) this is: "Şarkı 3 / 25".
    place = Ui.text(this, "", 16, Ui.ACCENT, true);
    place.setPadding(0, 0, 0, Ui.dp(this, 4));
    info.addView(place);
    title = Ui.text(this, "", 24, Ui.TEXT, true);
    title.setMaxLines(2);
    title.setEllipsize(android.text.TextUtils.TruncateAt.END);
    info.addView(title);
    byline = Ui.text(this, "", 16, Ui.SUBTEXT, false);
    byline.setSingleLine(true);
    byline.setEllipsize(android.text.TextUtils.TruncateAt.END);
    byline.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 12));
    info.addView(byline);

    // Winamp-style bars beside the cover, moving with the song.
    spektrum = new Spektrum(this);
    spektrum.setSource(barsSource);
    LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 84));
    sp.setMargins(0, 0, 0, Ui.dp(this, 4));
    info.addView(spektrum, sp);

    LinearLayout bar = new LinearLayout(this);
    bar.setGravity(Gravity.CENTER_VERTICAL);
    timeNow = Ui.text(this, "0:00", 16, Ui.TEXT, true);
    bar.addView(timeNow);
    // Held: the line grows thick and follows the finger; let go: the song
    // continues from there and the line thins again.
    seek = new Cubuk(this);
    seek.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
    seek.setListener(new Cubuk.Listener() {
      @Override public void onDrag(long at) {
        timeNow.setText(Ui.clock(at));
      }
      @Override public void onRelease(long at) {
        MusicService m = MusicService.instance;
        if (m != null) m.seekTo(at);
      }
    });
    bar.addView(seek, new LinearLayout.LayoutParams(0, -2, 1));
    timeTotal = Ui.text(this, "--:--", 16, Ui.TEXT, true);
    bar.addView(timeTotal);
    info.addView(bar);

    // Big buttons sharing the width; each icon fits the space it gets.
    buttons = new LinearLayout(this);
    buttons.setGravity(Gravity.CENTER);
    buttons.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
    buttons.addView(icon(Icon.PREVIOUS, 1f, tap(MusicService::previous)));
    buttons.addView(skip("−10", tap(s -> s.seekTo(s.position() - MusicService.SKIP_MS))));
    playButton = icon(Icon.PLAY, 1.3f, tap(MusicService::toggle));
    buttons.addView(playButton);
    buttons.addView(skip("+10", tap(s -> s.seekTo(s.position() + MusicService.SKIP_MS))));
    buttons.addView(icon(Icon.NEXT, 1f, tap(MusicService::next)));
    info.addView(buttons, new LinearLayout.LayoutParams(-1, Ui.dp(this, 128)));

    LinearLayout chips = new LinearLayout(this);
    shuffleChip = chip(tap(this::reshuffle));
    orderChip = chip(tap(s -> s.setShuffle(false)));
    repeatChip = chip(tap(MusicService::cycleRepeat));
    chips.addView(shuffleChip, new LinearLayout.LayoutParams(0, -2, 1));
    chips.addView(orderChip, new LinearLayout.LayoutParams(0, -2, 1));
    chips.addView(repeatChip, new LinearLayout.LayoutParams(0, -2, 1));
    info.addView(chips);
    body.addView(info, new LinearLayout.LayoutParams(0, -2, 1));

    column.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
    root.addView(column, new FrameLayout.LayoutParams(-1, -1));

    empty = Ui.text(this, Dil.t("Çalan şarkı yok"), 18, Ui.SUBTEXT, false);
    empty.setGravity(Gravity.CENTER);
    root.addView(empty, new FrameLayout.LayoutParams(-1, -1));

    // Big centred feedback: the drag target, "Karıştırıldı".
    flash = Ui.text(this, "", 26, Ui.TEXT, true);
    flash.setGravity(Gravity.CENTER);
    flash.setPadding(Ui.dp(this, 20), Ui.dp(this, 10), Ui.dp(this, 20), Ui.dp(this, 10));
    Ui.rounded(flash, Ui.OVERLAY, 14);
    flash.setVisibility(View.GONE);
    root.addView(flash, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

    buildPanel();
    body.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> body.post(this::arrange));
    root.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> {
      if (panelOpen) sizePanel();
    });
    setContentView(root);
  }

  private final Spektrum.Source barsSource = new Spektrum.Source() {
    @Override public byte[] bars() {
      MusicService s = MusicService.instance;
      return s == null ? null : s.bars();
    }
    @Override public long position() {
      MusicService s = MusicService.instance;
      return s == null ? 0 : s.position();
    }
    @Override public boolean playing() {
      MusicService s = MusicService.instance;
      return s != null && s.playing();
    }
  };

  /** The list's name at the top; on a squat screen after the place ("Şarkı 3 / 25"). */
  private void showCounter() {
    if (!squat || placeText.isEmpty()) counter.setText(listText);
    else if (listText.isEmpty()) counter.setText(placeText);
    else counter.setText(placeText + "   ·   " + listText);   // the place first: a long name is cut
  }

  /** Side by side when the screen is wide enough, stacked otherwise; the cover fills what is left. */
  private void arrange() {
    int w = body.getWidth() - body.getPaddingLeft() - body.getPaddingRight();
    int h = body.getHeight() - body.getPaddingTop() - body.getPaddingBottom();
    if (w <= 0 || h <= 0) return;
    boolean wide = w > h * 1.2f;
    int gap = Ui.dp(this, 24);
    // Everything below is set only when it changes: a change lays out again and comes back here.
    // A wide but low screen (the car's browser window) cannot hold the song's lines, the bars
    // and the big buttons one under the other: the bars go over the cover, the place in the
    // list goes up into the top bar, the title keeps one line and the buttons take what is left.
    boolean low = wide && h < Ui.dp(this, 440);
    if (low != squat) {
      squat = low;
      place.setVisibility(squat ? View.GONE : View.VISIBLE);
      title.setMaxLines(squat ? 1 : 2);
      byline.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, squat ? 4 : 12));
      artBars.setVisibility(squat ? View.VISIBLE : View.GONE);
      if (squat) spektrum.setVisibility(View.GONE);
      showCounter();
    }
    int infoWidth = wide ? Math.round(w * 0.6f) - gap : w;
    int fullButtons = Ui.dp(this, 128);
    int buttonsH = fullButtons;
    if (squat) {
      info.measure(View.MeasureSpec.makeMeasureSpec(infoWidth, View.MeasureSpec.EXACTLY),
          View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
      int others = info.getMeasuredHeight() - buttons.getMeasuredHeight();
      buttonsH = Math.max(Ui.dp(this, 56), Math.min(fullButtons, h - others));
    }
    if (buttons.getLayoutParams().height != buttonsH) {
      buttons.setLayoutParams(new LinearLayout.LayoutParams(-1, buttonsH));
    }
    if (!squat) {
      // A short screen drops the bars first, so the buttons always fit.
      info.measure(View.MeasureSpec.makeMeasureSpec(infoWidth, View.MeasureSpec.EXACTLY),
          View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
      int withBars = info.getMeasuredHeight()
          + (spektrum.getVisibility() == View.GONE ? Ui.dp(this, 88) : 0);
      int room = wide ? h : h - Math.min(w, Ui.dp(this, 160)) - gap;
      int want = withBars > room ? View.GONE : View.VISIBLE;
      if (spektrum.getVisibility() != want) spektrum.setVisibility(want);
    }
    int size;
    if (wide) {
      size = Math.min(h, Math.round(w * 0.40f));
    } else {
      info.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
          View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
      size = Math.min(w, h - info.getMeasuredHeight() - gap);
    }
    size = Math.max(0, size);
    int orientation = wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL;
    if (size == coverSize && body.getOrientation() == orientation) return;
    coverSize = size;
    body.setOrientation(orientation);
    LinearLayout.LayoutParams c = new LinearLayout.LayoutParams(size, size);
    if (wide) c.setMargins(0, 0, gap, 0);
    else c.setMargins(0, 0, 0, gap);
    art.setLayoutParams(c);
    artBars.setLayoutParams(new FrameLayout.LayoutParams(-1, Math.round(size * 0.45f), Gravity.BOTTOM));
    info.setLayoutParams(wide ? new LinearLayout.LayoutParams(0, -2, 1)
                              : new LinearLayout.LayoutParams(-1, -2));
  }

  private Icon icon(int kind, float weight, View.OnClickListener click) {
    Icon i = new Icon(this, kind, 0.55f);
    i.setLayoutParams(new LinearLayout.LayoutParams(0, -1, weight));
    i.setOnClickListener(click);
    return i;
  }

  private TextView skip(String label, View.OnClickListener click) {
    TextView t = Ui.text(this, label, 32, Ui.ICON, true);   // a key, like the icons
    t.setGravity(Gravity.CENTER);
    t.setBackground(new android.graphics.drawable.RippleDrawable(
        android.content.res.ColorStateList.valueOf(0x40FFFFFF), null,
        new android.graphics.drawable.ShapeDrawable(new android.graphics.drawable.shapes.OvalShape())));
    t.setLayoutParams(new LinearLayout.LayoutParams(0, -1, 1f));
    t.setOnClickListener(click);
    return t;
  }

  private TextView pill(String label, View.OnClickListener click) {
    TextView t = Ui.text(this, label, 17, Ui.TEXT, true);
    t.setGravity(Gravity.CENTER);
    t.setPadding(Ui.dp(this, 20), Ui.dp(this, 12), Ui.dp(this, 20), Ui.dp(this, 12));
    Ui.rounded(t, Ui.CARD, 22);
    t.setOnClickListener(click);
    return t;
  }

  private TextView chip(View.OnClickListener click) {
    TextView t = Ui.text(this, "", 15, Ui.TEXT, true);
    t.setGravity(Gravity.CENTER);
    t.setSingleLine(true);
    t.setEllipsize(android.text.TextUtils.TruncateAt.END);
    t.setPadding(Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14));
    t.setOnClickListener(click);
    return t;
  }

  /** A key of the list panel: the video panel's size (smaller than the screen's keys). */
  private TextView panelChip(View.OnClickListener click) {
    TextView t = chip(click);
    t.setTextSize(13);
    t.setPadding(Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10));
    t.setTag(PANEL_KEY);
    return t;
  }

  private static final String PANEL_KEY = "panel";

  private void styleChip(TextView chip, String label, boolean on) {
    chip.setText(label);
    ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) chip.getLayoutParams();
    if (chip.getTag() == PANEL_KEY) {
      // As PlayerActivity.styleChip: corners of 16, a gap only between the two keys.
      Ui.rounded(chip, on ? Ui.ACCENT_DIM : Ui.CARD, 16);
      if (lp != null && lp.leftMargin == 0) {
        lp.setMargins(Ui.dp(this, 3), 0, Ui.dp(this, 3), 0);
        chip.setLayoutParams(lp);
      }
      return;
    }
    Ui.rounded(chip, on ? Ui.ACCENT_DIM : Ui.CARD, 18);
    if (lp != null && lp.leftMargin == 0) {
      lp.setMargins(Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3));
      chip.setLayoutParams(lp);
    }
  }

  // --- gestures ------------------------------------------------------------------------
  // Like the video player: a drag from the right edge to the left opens the
  // list; a horizontal drag anywhere else seeks, showing the target, and the
  // song jumps there when the finger lifts. A touch beside the open list
  // closes it and does nothing else.

  private static final int NONE = 0, EDGE = 1, SEEK = 2, SWALLOW = 3, OTHER = 4;
  private int slop;
  private int mode;
  private float downX, downY;
  private long dragBase, dragTarget;
  private final Rect hit = new Rect();

  @Override public boolean dispatchTouchEvent(MotionEvent e) {
    if (panelOpen) panelTouched();
    int width = getWindow().getDecorView().getWidth();
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        downX = e.getRawX();
        downY = e.getRawY();
        mode = NONE;
        if (panelOpen) {
          if (downX < width - panel.getWidth()) {
            closePanel();
            mode = SWALLOW;
            return true;
          }
          mode = OTHER;   // a touch on the list belongs to the list
        } else if (downX > width - Ui.dp(this, 40)) {
          mode = EDGE;
        } else {
          seek.getGlobalVisibleRect(hit);
          if (hit.contains((int) downX, (int) downY)) mode = OTHER;   // the bar drags itself
        }
        break;
      case MotionEvent.ACTION_MOVE: {
        if (mode == SWALLOW) return true;
        if (mode == SEEK) {
          dragSeek(e.getRawX() - downX);
          return true;
        }
        float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
        if (mode == EDGE && dx < -Ui.dp(this, 48) && Math.abs(dx) > Math.abs(dy)) {
          cancelChildren(e);
          openPanel();
          mode = SWALLOW;
          return true;
        }
        MusicService s = MusicService.instance;
        if (mode == NONE && Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.5f
            && s != null && s.ready() && s.duration() > 0) {
          cancelChildren(e);
          mode = SEEK;
          dragging = true;
          dragBase = s.position();
          dragTarget = dragBase;
          dragSeek(dx);
          return true;
        }
        if (mode == NONE && Math.abs(dy) > slop) mode = OTHER;
        break;
      }
      case MotionEvent.ACTION_UP:
      case MotionEvent.ACTION_CANCEL: {
        int m = mode;
        mode = NONE;
        if (m == SEEK) {
          dragging = false;
          MusicService s = MusicService.instance;
          if (s != null && e.getActionMasked() == MotionEvent.ACTION_UP) s.seekTo(dragTarget);
          ui.removeCallbacks(hideFlash);
          ui.postDelayed(hideFlash, 500);
          return true;
        }
        if (m == SWALLOW) return true;
        break;
      }
      default:
        break;
    }
    return super.dispatchTouchEvent(e);
  }

  /** The buttons under the finger forget the touch once it became a drag. */
  private void cancelChildren(MotionEvent e) {
    MotionEvent cancel = MotionEvent.obtain(e);
    cancel.setAction(MotionEvent.ACTION_CANCEL);
    super.dispatchTouchEvent(cancel);
    cancel.recycle();
  }

  /** The whole screen width covers the whole song, at least a minute. */
  private void dragSeek(float dx) {
    MusicService s = MusicService.instance;
    if (s == null) return;
    long d = s.duration();
    long span = Math.max(60_000, d);
    int width = Math.max(1, getWindow().getDecorView().getWidth());
    long target = dragBase + (long) (dx / width * span);
    target = Math.max(0, Math.min(target, d - 500));
    dragTarget = target;
    seek.setProgress(target);
    timeNow.setText(Ui.clock(target));
    long diff = target - dragBase;
    showFlash(Ui.clock(target) + "\n" + (diff < 0 ? "−" : "+") + Ui.clock(Math.abs(diff))
        + "\n" + Dil.f("Kalan %s", Ui.clock(d - target)), 0);
  }

  /** `ms` 0: stays until hidden. */
  private void showFlash(String s, long ms) {
    flash.setText(s);
    flash.setVisibility(View.VISIBLE);
    flash.bringToFront();
    ui.removeCallbacks(hideFlash);
    if (ms > 0) ui.postDelayed(hideFlash, ms);
  }

  private final Runnable hideFlash = () -> flash.setVisibility(View.GONE);

  // --- list panel ------------------------------------------------------------------
  // A third of the screen from the right: the options, how many songs were
  // played, then the play order with the current song marked. Played songs
  // are dimmed until "Temizle".

  private void buildPanel() {
    panel = new LinearLayout(this);
    panel.setOrientation(LinearLayout.VERTICAL);
    panel.setBackgroundColor(Ui.panel());
    panel.setClickable(true);   // touches on the panel stay on the panel
    int p = Ui.dp(this, 12);
    panel.setPadding(p, p, p, 0);

    LinearLayout head = new LinearLayout(this);
    head.setGravity(Gravity.CENTER_VERTICAL);
    head.addView(Ui.text(this, Dil.t("Çalma listesi"), 18, Ui.TEXT, true),
        new LinearLayout.LayoutParams(0, -2, 1));
    panelCount = Ui.text(this, "", 13, Ui.SUBTEXT, false);
    panelCount.setPadding(0, 0, Ui.dp(this, 10), 0);
    head.addView(panelCount);
    // The ✕ and the option keys are the video panel's size (PlayerActivity.buildPanel).
    TextView close = Ui.text(this, "✕", 20, Ui.TEXT, true);
    close.setPadding(Ui.dp(this, 10), Ui.dp(this, 4), Ui.dp(this, 6), Ui.dp(this, 4));
    close.setOnClickListener(v -> closePanel());
    head.addView(close);
    panel.addView(head);

    pShuffle = panelChip(tap(this::reshuffle));
    pOrder = panelChip(tap(s -> s.setShuffle(false)));
    pRepeat = panelChip(tap(MusicService::cycleRepeat));
    pMix = panelChip(tap(s -> s.setMix(!s.mix())));
    pEdges = panelChip(tap(s -> s.setSkipEdges(!s.skipEdges())));
    pSilence = panelChip(tap(s -> s.setSkipSilence(!s.skipSilence())));
    panel.addView(pair(pShuffle, pOrder, 10));
    panel.addView(pair(pRepeat, pMix, 8));
    panel.addView(pair(pEdges, pSilence, 8));

    LinearLayout played = new LinearLayout(this);
    played.setGravity(Gravity.CENTER_VERTICAL);
    played.setPadding(Ui.dp(this, 4), Ui.dp(this, 6), 0, Ui.dp(this, 8));
    playedCount = Ui.text(this, "", 14, Ui.SUBTEXT, false);
    played.addView(playedCount, new LinearLayout.LayoutParams(0, -2, 1));
    TextView clear = Ui.text(this, Dil.t("Temizle"), 15, Ui.TEXT, true);
    clear.setPadding(Ui.dp(this, 18), Ui.dp(this, 10), Ui.dp(this, 18), Ui.dp(this, 10));
    Ui.rounded(clear, Ui.CARD, 18);
    clear.setOnClickListener(tap(s -> {
      s.clearPlayed();
      showFlash(Dil.t("Çalınanlar temizlendi"), 900);
    }));
    played.addView(clear);
    panel.addView(played);

    queue = new ListView(this);
    queue.setDivider(null);
    queue.setSelector(new android.graphics.drawable.ColorDrawable(0));
    queueAdapter = new BaseAdapter() {
      @Override public int getCount() {
        MusicService s = MusicService.instance;
        return s == null || s.song() == null ? 0 : s.sira.order.length;
      }
      @Override public Object getItem(int i) { return i; }
      @Override public long getItemId(int i) { return i; }

      @Override public View getView(int i, View convert, ViewGroup parent) {
        Row r = convert == null ? new Row(MusicActivity.this) : (Row) convert.getTag();
        MusicService s = MusicService.instance;
        if (s == null || i >= s.sira.order.length) return r.root;   // music just stopped
        int index = s.sira.order[i];
        VideoStore.Video v = s.playlist().get(index);
        int at = s.sira.pos;
        r.title.setText(v.title);
        String by = MusicStore.byline(v);
        String label;
        if (i == at) label = Dil.t("▶  Şimdi çalıyor");
        else if (i == at + 1) label = Dil.t("Sıradaki") + (by.isEmpty() ? "" : "  ·  " + by);
        else if (s.sira.played.contains(index)) label = Dil.t("✓ Çalındı") + (by.isEmpty() ? "" : "  ·  " + by);
        else label = by;
        r.sub.setText(label);
        r.sub.setTextColor(i == at ? Ui.ACCENT : Ui.SUBTEXT);
        r.time.setText(Ui.time(v.duration));
        Ui.rounded(r.root, i == at ? Ui.ACCENT_DIM : 0x00000000, 10);
        r.root.setAlpha(i != at && s.sira.played.contains(index) ? 0.5f : 1f);
        Thumbs.load(MusicActivity.this, v, r.thumb);
        // "•••" at the top right: new name or delete, also for the song playing.
        inListMenu(r.more);
        r.more.setOnClickListener(x -> manageInList(v));
        return r.root;
      }
    };
    queue.setAdapter(queueAdapter);
    queue.setOnItemClickListener((parent, view, i, id) -> {
      MusicService s = MusicService.instance;
      if (s != null) s.pick(i);
    });
    panel.addView(queue, new LinearLayout.LayoutParams(-1, 0, 1));
    panel.setVisibility(View.GONE);
    root.addView(panel, new FrameLayout.LayoutParams(Ui.dp(this, 320), -1, Gravity.END));
  }

  /** A row's "⋮" made the list panel's "•••", at the row's top right. */
  static void inListMenu(TextView more) {
    if (more.getVisibility() == View.VISIBLE) return;   // a reused row is set already
    more.setText("•••");
    more.setTextSize(14);
    more.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP);
    LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) more.getLayoutParams();
    lp.width = Ui.dp(more.getContext(), 40);
    lp.height = Ui.dp(more.getContext(), 40);
    lp.gravity = Gravity.TOP;
    more.setLayoutParams(lp);
    more.setVisibility(View.VISIBLE);
  }

  /** The song's choices; the service keeps playing around the change. */
  private void manageInList(VideoStore.Video v) {
    panelTouched();
    Dosya.manageInList(this, v, new Dosya.InList() {
      @Override public void renamed(VideoStore.Video now) {
        MusicService s = MusicService.instance;
        if (s != null) s.renamed(v, now);
      }

      @Override public void deleted() {
        MusicService s = MusicService.instance;
        if (s != null) s.deleted(v);
      }
    });
  }

  /** Two panel keys side by side, `top` dp under the row above, as in the video panel. */
  private LinearLayout pair(TextView a, TextView b, int top) {
    LinearLayout row = new LinearLayout(this);
    row.setPadding(0, Ui.dp(this, top), 0, 0);
    row.addView(a, new LinearLayout.LayoutParams(0, -2, 1));
    row.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
    return row;
  }

  /** One song in a list: cover, title, line under it, length. Also used by the folder screen. */
  static final class Row {
    final LinearLayout root;
    final ImageView thumb;
    final TextView title, sub, time;
    final TextView more;   // "⋮": the file's choices; shown only where files are managed

    Row(android.content.Context c) {
      root = new LinearLayout(c);
      thumb = new ImageView(c);
      title = Ui.text(c, "", 16, Ui.TEXT, true);
      sub = Ui.text(c, "", 13, Ui.SUBTEXT, false);
      time = Ui.text(c, "", 14, Ui.SUBTEXT, false);
      int p = Ui.dp(c, 8);
      root.setPadding(p, p, Ui.dp(c, 12), p);
      root.setGravity(Gravity.CENTER_VERTICAL);
      thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
      thumb.setClipToOutline(true);
      Ui.rounded(thumb, Ui.CARD, 6);
      int edge = Ui.dp(c, 56);
      root.addView(thumb, new LinearLayout.LayoutParams(edge, edge));
      LinearLayout texts = new LinearLayout(c);
      texts.setOrientation(LinearLayout.VERTICAL);
      texts.setPadding(Ui.dp(c, 12), 0, Ui.dp(c, 8), 0);
      title.setSingleLine(true);
      title.setEllipsize(android.text.TextUtils.TruncateAt.END);
      sub.setSingleLine(true);
      sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
      texts.addView(title);
      texts.addView(sub);
      root.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
      root.addView(time);
      more = Ui.text(c, "⋮", 24, Ui.TEXT, true);
      more.setGravity(Gravity.CENTER);
      more.setVisibility(View.GONE);
      root.addView(more, new LinearLayout.LayoutParams(Ui.dp(c, 48), Ui.dp(c, 48)));
      root.setTag(this);
    }
  }

  /** Exactly a third of the screen (asked for on 7 Dec 2026). */
  private void sizePanel() {
    ViewGroup.LayoutParams lp = panel.getLayoutParams();
    int w = Math.max(1, root.getWidth() / 3);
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

  private void openPanel() {
    MusicService s = MusicService.instance;
    if (panelOpen || s == null || s.song() == null) return;
    panelOpen = true;
    sizePanel();
    queueAdapter.notifyDataSetChanged();
    panel.setVisibility(View.VISIBLE);
    panel.bringToFront();
    panel.setTranslationX(panel.getLayoutParams().width);
    panel.animate().translationX(0).setDuration(180).start();
    queue.setSelection(Math.max(0, s.sira.pos - 1));
    panelTouched();
  }

  private void closePanel() {
    ui.removeCallbacks(panelIdle);
    if (!panelOpen) return;
    panelOpen = false;
    panel.animate().translationX(panel.getWidth()).setDuration(160)
        .withEndAction(() -> { if (!panelOpen) panel.setVisibility(View.GONE); }).start();
  }
}
