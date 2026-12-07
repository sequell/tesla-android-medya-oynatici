package com.teslaandroid.oynatici;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.LinearLayout;
import java.util.ArrayList;
import java.util.List;

/** One folder: videos as a thumbnail grid, songs as a list. */
public class FolderActivity extends Activity implements MusicService.Listener {
  private final List<VideoStore.Video> videos = new ArrayList<>();
  private GridView grid;
  private AbsListView items;
  private MiniBar mini;
  private long bucket;
  private String name;
  private boolean music;

  private final BaseAdapter adapter = new BaseAdapter() {
    @Override public int getCount() { return videos.size(); }
    @Override public Object getItem(int i) { return videos.get(i); }
    @Override public long getItemId(int i) { return videos.get(i).id; }

    @Override public View getView(int i, View convert, ViewGroup parent) {
      return music ? songRow(i, convert) : videoCard(i, convert);
    }
  };

  private View videoCard(int i, View convert) {
    Cards.Holder h = Cards.get(this, convert, false);
    VideoStore.Video v = videos.get(i);
    h.title.setText(v.title);
    h.sub.setText(Ui.size(v.size));
    h.badge.setText(Ui.time(v.duration));
    long at = Ui.position(this, v.id);
    Cards.setProgress(h, v.duration > 0 ? (float) at / v.duration : 0);
    Thumbs.load(this, v, h.thumb);
    h.more.setVisibility(View.VISIBLE);
    h.more.setOnClickListener(x -> manage(v));
    return h.root;
  }

  /**
   * A song as "Görünüm" is set: a square cover card (Küçük / Orta / Büyük) or a
   * row (Liste); the one playing now is marked.
   */
  private View songRow(int i, View convert) {
    Cards.Holder h = Cards.get(this, convert, true);
    VideoStore.Video v = videos.get(i);
    MusicService s = MusicService.instance;
    boolean now = s != null && s.song() != null && s.song().id == v.id;
    h.title.setText(v.title);
    h.title.setTextColor(now ? Ui.ACCENT : Ui.TEXT);
    String by = MusicStore.byline(v);
    h.sub.setText(now ? "▶  Şimdi çalıyor" : by);
    h.sub.setTextColor(now ? Ui.ACCENT : Ui.SUBTEXT);
    h.badge.setText(Ui.time(v.duration));
    long at = Ui.songPosition(this, v.id);
    Cards.setProgress(h, v.duration > 0 ? (float) at / v.duration : 0);
    Thumbs.load(this, v, h.thumb);
    h.more.setVisibility(View.VISIBLE);
    h.more.setOnClickListener(x -> manage(v));
    return h.root;
  }

  /** The theme this screen was built with; a newer one builds it again (see onResume). */
  private int themeSeen = Ui.themeVersion;

  @Override protected void onCreate(Bundle saved) {
    super.onCreate(saved);
    getWindow().setStatusBarColor(Ui.SURFACE);
    getWindow().setNavigationBarColor(Ui.BG);
    bucket = getIntent().getLongExtra("bucket", 0);
    name = getIntent().getStringExtra("name");
    if (name == null) name = "";
    music = getIntent().getBooleanExtra("muzik", false);

    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setBackgroundColor(Ui.BG);
    root.addView(Cards.topBar(this, name, true, () -> {
      if (grid != null) Cards.applySize(this, grid);
      adapter.notifyDataSetChanged();
    }));
    // Songs and videos alike: cards or rows, as "Görünüm" is set.
    grid = Cards.grid(this);
    if (music) grid.setFastScrollEnabled(true);
    items = grid;
    items.setAdapter(adapter);
    items.setOnItemClickListener((p, v, i, id) -> {
      long[] ids = new long[videos.size()];
      for (int k = 0; k < ids.length; k++) ids[k] = videos.get(k).id;
      startActivity(new Intent(this, music ? MusicActivity.class : PlayerActivity.class)
          .putExtra("ids", ids).putExtra("index", i).putExtra("name", name));
    });
    // Held: the file's choices (new name, delete), as with "⋮".
    items.setOnItemLongClickListener((p, v, i, id) -> {
      if (i < videos.size()) manage(videos.get(i));
      return true;
    });
    if (music) {
      LinearLayout play = new LinearLayout(this);
      int p = Ui.dp(this, 10);
      play.setPadding(p, p, p, 0);
      play.addView(Cards.bigButton(this, "▶  Sırayla çal", v -> startAll(MusicService.IN_ORDER)),
          Cards.half(this));
      play.addView(Cards.bigButton(this, "🔀  Karışık başlat", v -> startAll(MusicService.SHUFFLED)),
          Cards.half(this));
      root.addView(play);
    }
    root.addView(items, new LinearLayout.LayoutParams(-1, 0, 1));
    mini = new MiniBar(this);
    root.addView(mini.view, new LinearLayout.LayoutParams(-1, -2));
    setContentView(root);
  }

  /** The whole folder: from its first song, or shuffled from a random one. */
  private void startAll(int how) {
    if (videos.isEmpty()) return;
    long[] ids = new long[videos.size()];
    for (int k = 0; k < ids.length; k++) ids[k] = videos.get(k).id;
    startActivity(new Intent(this, MusicActivity.class)
        .putExtra("ids", ids).putExtra("index", 0).putExtra("name", name).putExtra("nasil", how));
  }

  private void manage(VideoStore.Video v) {
    Dosya.manage(this, v, this::load);
  }

  @Override protected void onResume() {
    super.onResume();
    if (themeSeen != Ui.themeVersion) {
      recreate();
      return;
    }
    mini.start();
    MusicService.listen(this);
    // Positions change while playing; the bars are refreshed on return.
    load();
  }

  /** The folder's files, read again. */
  private void load() {
    new Thread(() -> {
      List<VideoStore.Video> list = music ? MusicStore.inFolder(this, bucket)
                                          : VideoStore.inFolder(this, bucket);
      for (VideoStore.Video v : list) v.duration = VideoStore.duration(this, v);
      runOnUiThread(() -> {
        videos.clear();
        videos.addAll(list);
        adapter.notifyDataSetChanged();
      });
    }).start();
  }

  @Override protected void onPause() {
    super.onPause();
    mini.stop();
    MusicService.unlisten(this);
  }

  @Override public void onMusicChanged() {
    if (music) adapter.notifyDataSetChanged();
  }
}
