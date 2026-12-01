package com.teslaandroid.oynatici;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.LinearLayout;
import java.util.ArrayList;
import java.util.List;

/** Videos of one folder as a thumbnail grid. */
public class FolderActivity extends Activity {
  private final List<VideoStore.Video> videos = new ArrayList<>();
  private GridView grid;
  private long bucket;
  private String name;

  private final BaseAdapter adapter = new BaseAdapter() {
    @Override public int getCount() { return videos.size(); }
    @Override public Object getItem(int i) { return videos.get(i); }
    @Override public long getItemId(int i) { return videos.get(i).id; }

    @Override public View getView(int i, View convert, ViewGroup parent) {
      Cards.Holder h = convert == null ? Cards.make(FolderActivity.this) : (Cards.Holder) convert.getTag();
      VideoStore.Video v = videos.get(i);
      h.title.setText(v.title);
      h.sub.setText(Ui.size(v.size));
      h.badge.setText(Ui.time(v.duration));
      long at = Ui.position(FolderActivity.this, v.id);
      Cards.setProgress(h, v.duration > 0 ? (float) at / v.duration : 0);
      Thumbs.load(FolderActivity.this, v, h.thumb);
      return h.root;
    }
  };

  @Override protected void onCreate(Bundle saved) {
    super.onCreate(saved);
    getWindow().setStatusBarColor(Ui.SURFACE);
    getWindow().setNavigationBarColor(Ui.BG);
    bucket = getIntent().getLongExtra("bucket", 0);
    name = getIntent().getStringExtra("name");
    if (name == null) name = "";

    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setBackgroundColor(Ui.BG);
    root.addView(Cards.topBar(this, name, true, () -> {
      Cards.applySize(this, grid);
      adapter.notifyDataSetChanged();
    }));
    grid = Cards.grid(this);
    grid.setAdapter(adapter);
    grid.setOnItemClickListener((p, v, i, id) -> {
      long[] ids = new long[videos.size()];
      for (int k = 0; k < ids.length; k++) ids[k] = videos.get(k).id;
      startActivity(new Intent(this, PlayerActivity.class)
          .putExtra("ids", ids).putExtra("index", i).putExtra("name", name));
    });
    root.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
    setContentView(root);
  }

  @Override protected void onResume() {
    super.onResume();
    // Positions change while playing; the bars are refreshed on return.
    new Thread(() -> {
      List<VideoStore.Video> list = VideoStore.inFolder(this, bucket);
      for (VideoStore.Video v : list) v.duration = VideoStore.duration(this, v);
      runOnUiThread(() -> {
        videos.clear();
        videos.addAll(list);
        adapter.notifyDataSetChanged();
      });
    }).start();
  }
}
