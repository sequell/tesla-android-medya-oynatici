package com.teslaandroid.oynatici;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** Opening screen: "continue" card for the last playlist, then the folders. */
public class MainActivity extends Activity {
  private final List<VideoStore.Folder> folders = new ArrayList<>();
  private GridView grid;
  private LinearLayout resumeBox;
  private TextView empty;
  private final BaseAdapter adapter = new BaseAdapter() {
    @Override public int getCount() { return folders.size(); }
    @Override public Object getItem(int i) { return folders.get(i); }
    @Override public long getItemId(int i) { return folders.get(i).bucket; }

    @Override public View getView(int i, View convert, ViewGroup parent) {
      Cards.Holder h = convert == null ? Cards.make(MainActivity.this) : (Cards.Holder) convert.getTag();
      VideoStore.Folder f = folders.get(i);
      h.title.setText(f.name);
      h.sub.setText(f.videos.size() + " video");
      h.badge.setText(f.videos.size() + "");
      Cards.setProgress(h, 0);
      Thumbs.load(MainActivity.this, f.videos.get(0), h.thumb);
      return h.root;
    }
  };

  @Override protected void onCreate(Bundle saved) {
    super.onCreate(saved);
    getWindow().setStatusBarColor(Ui.SURFACE);
    getWindow().setNavigationBarColor(Ui.BG);

    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setBackgroundColor(Ui.BG);
    root.addView(Cards.topBar(this, "Video Oynatıcı", false, () -> {
      Cards.applySize(this, grid);
      adapter.notifyDataSetChanged();
    }));

    resumeBox = new LinearLayout(this);
    resumeBox.setOrientation(LinearLayout.VERTICAL);
    root.addView(resumeBox);

    empty = Ui.text(this, "", 16, Ui.SUBTEXT, false);
    empty.setGravity(Gravity.CENTER);
    empty.setPadding(0, Ui.dp(this, 40), 0, 0);
    root.addView(empty);

    grid = Cards.grid(this);
    grid.setAdapter(adapter);
    grid.setOnItemClickListener((p, v, i, id) -> {
      VideoStore.Folder f = folders.get(i);
      startActivity(new Intent(this, FolderActivity.class)
          .putExtra("bucket", f.bucket).putExtra("name", f.name));
    });
    root.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
    setContentView(root);
  }

  @Override protected void onResume() {
    super.onResume();
    if (checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) != PackageManager.PERMISSION_GRANTED) {
      empty.setText("Videoları göstermek için izin gerekiyor.");
      requestPermissions(new String[] {Manifest.permission.READ_MEDIA_VIDEO}, 1);
      return;
    }
    reload();
  }

  @Override public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
    if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) reload();
  }

  private void reload() {
    new Thread(() -> {
      List<VideoStore.Folder> list = VideoStore.folders(this);
      long[] ids = Ui.lastIds(this);
      List<VideoStore.Video> last = VideoStore.byIds(this, ids);
      // File-based lengths (fragmented MP4) are read here, not on the UI thread.
      for (VideoStore.Video v : last) v.duration = VideoStore.duration(this, v);
      runOnUiThread(() -> {
        folders.clear();
        folders.addAll(list);
        adapter.notifyDataSetChanged();
        empty.setText(list.isEmpty() ? "Hiç video bulunamadı." : "");
        empty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
        showResume(last);
      });
    }).start();
  }

  /** The last playlist, resumed at its video and position with one tap. */
  private void showResume(List<VideoStore.Video> last) {
    resumeBox.removeAllViews();
    if (last.isEmpty()) return;
    int index = Math.max(0, Math.min(Ui.lastIndex(this), last.size() - 1));
    VideoStore.Video v = last.get(index);

    LinearLayout card = new LinearLayout(this);
    card.setOrientation(LinearLayout.HORIZONTAL);
    card.setGravity(Gravity.CENTER_VERTICAL);
    int p = Ui.dp(this, 10);
    card.setPadding(p, p, p, p);
    Ui.rounded(card, Ui.ACCENT_DIM, 12);

    ImageView thumb = new ImageView(this);
    thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
    thumb.setClipToOutline(true);
    Ui.rounded(thumb, Ui.SURFACE, 8);
    Thumbs.load(this, v, thumb);
    card.addView(thumb, new LinearLayout.LayoutParams(Ui.dp(this, 160), Ui.dp(this, 90)));

    LinearLayout texts = new LinearLayout(this);
    texts.setOrientation(LinearLayout.VERTICAL);
    texts.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 8), 0);
    texts.addView(Ui.text(this, "▶  Devam et", 18, Ui.TEXT, true));
    TextView title = Ui.text(this, v.title, 15, Ui.TEXT, false);
    title.setMaxLines(2);
    title.setEllipsize(android.text.TextUtils.TruncateAt.END);
    texts.addView(title);
    long at = Ui.position(this, v.id);
    String where = (at > 0 ? Ui.time(at) + " / " : "") + Ui.time(VideoStore.duration(this, v));
    String list = Ui.lastName(this);
    // With shuffle the number is the place in the shuffled order, as in the player.
    int shown = index + 1;
    int pos = Ui.lastOrderPos(this);
    int[] order = Ui.lastOrder(this);
    if (Ui.flag(this, "karistir", false) && order.length == last.size()
        && pos >= 0 && pos < order.length && order[pos] == index) {
      shown = pos + 1;
    }
    texts.addView(Ui.text(this, where + "  ·  " + (list.isEmpty() ? "" : list + "  ")
        + shown + "/" + last.size(), 13, Ui.SUBTEXT, false));
    card.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));

    long[] ids = new long[last.size()];
    for (int i = 0; i < ids.length; i++) ids[i] = last.get(i).id;
    final int start = index;
    card.setOnClickListener(x -> startActivity(new Intent(this, PlayerActivity.class)
        .putExtra("ids", ids).putExtra("index", start).putExtra("name", list)
        .putExtra("devam", true)));

    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
    int m = Ui.dp(this, 12);
    lp.setMargins(m, m, m, 0);
    resumeBox.addView(card, lp);
  }
}
