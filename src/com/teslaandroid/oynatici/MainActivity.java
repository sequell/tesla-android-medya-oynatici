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

/**
 * Opening screen: the Video | Müzik switch, the folders of that side, and at
 * the bottom the way back in: the last video to continue, the music bar.
 * The side is remembered.
 */
public class MainActivity extends Activity {
  private final List<VideoStore.Folder> folders = new ArrayList<>();
  // Music, "Tüm şarkılar": every song, by file name, top to bottom.
  private final List<VideoStore.Video> songs = new ArrayList<>();
  private boolean allSongs;
  private GridView songList;   // cards or rows, as "Görünüm" is set, like the folders
  private TextView headTitle, headCount, foldersTab, songsTab, hint, shuffleAll;
  private LinearLayout musicViews;
  // Music folders chosen with a long press, to play together.
  private final java.util.Set<Long> chosen = new java.util.LinkedHashSet<>();
  private LinearLayout actions, chooseBar;
  private TextView chooseCount;
  private View choosePlay, chooseMixed;
  private GridView grid;
  private LinearLayout resumeBox;
  private TextView empty, videoTab, musicTab;
  private MiniBar mini;
  private boolean music;
  private int loads;   // a reload that finishes after a newer one is dropped
  private boolean asked;   // permissions asked once per screen: a refusal does not loop

  // Search: "🔍 Ara" opens a box over the list; the video side searches every video,
  // the music side every song. Each side keeps its own words.
  private boolean searching;
  private String videoQuery = "", musicQuery = "";
  private final List<VideoStore.Video> found = new ArrayList<>();
  private LinearLayout searchBar;
  private android.widget.EditText searchBox;
  private TextView searchCount, searchButton;
  private GridView results;
  private final BaseAdapter adapter = new BaseAdapter() {
    @Override public int getCount() { return folders.size(); }
    @Override public Object getItem(int i) { return folders.get(i); }
    @Override public long getItemId(int i) { return folders.get(i).bucket; }

    @Override public View getView(int i, View convert, ViewGroup parent) {
      Cards.Holder h = Cards.get(MainActivity.this, convert, music);
      VideoStore.Folder f = folders.get(i);
      h.title.setText(f.name);
      h.sub.setText(f.videos.size() + (music ? " şarkı" : " video"));
      h.badge.setText(f.videos.size() + "");
      Cards.setProgress(h, 0);
      Thumbs.load(MainActivity.this, f.videos.get(0), h.thumb);
      boolean on = chosen.contains(f.bucket);
      Ui.rounded(h.root, on ? Ui.ACCENT_DIM : Ui.CARD, 10);
      if (on) h.sub.setText("✓  Seçildi  ·  " + f.videos.size() + (music ? " şarkı" : " video"));
      return h.root;
    }
  };

  /** The theme this screen was built with; a newer one builds it again (see onResume). */
  private int themeSeen = Ui.themeVersion;

  @Override protected void onCreate(Bundle saved) {
    super.onCreate(saved);
    getWindow().setStatusBarColor(Ui.SURFACE);
    getWindow().setNavigationBarColor(Ui.BG);
    music = Ui.musicMode(this);

    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setBackgroundColor(Ui.BG);
    root.addView(Cards.topBar(this, tabs(), false, () -> {
      Cards.applySize(this, grid);
      adapter.notifyDataSetChanged();
      Cards.applySize(this, songList);
      songAdapter.notifyDataSetChanged();
      Cards.applySize(this, results);
      foundAdapter.notifyDataSetChanged();
    }));
    allSongs = Ui.flag(this, Ui.MUSIC + "tum_sarkilar", false);

    empty = Ui.text(this, "", 16, Ui.SUBTEXT, false);
    empty.setGravity(Gravity.CENTER);
    empty.setPadding(0, Ui.dp(this, 40), 0, 0);
    root.addView(empty);

    // The heading over the list. Video: "Klasörler" and how many. Music: the
    // switch "Klasörler | Tüm şarkılar", how many, and "Karışık çal" for every song.
    actions = new LinearLayout(this);
    actions.setGravity(Gravity.CENTER_VERTICAL);
    int ap = Ui.dp(this, 10);
    actions.setPadding(Ui.dp(this, 16), ap, ap, 0);
    headTitle = Ui.text(this, "Klasörler", 18, Ui.TEXT, true);
    actions.addView(headTitle);
    musicViews = new LinearLayout(this);
    int mp0 = Ui.dp(this, 3);
    musicViews.setPadding(mp0, mp0, mp0, mp0);
    Ui.rounded(musicViews, Ui.CARD, 20);
    foldersTab = viewTab("📁  Klasörler", false);
    songsTab = viewTab("🎵  Tüm şarkılar", true);
    musicViews.addView(foldersTab);
    musicViews.addView(songsTab);
    actions.addView(musicViews);
    headCount = Ui.text(this, "", 14, Ui.SUBTEXT, false);
    headCount.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 8), 0);
    actions.addView(headCount);
    hint = Ui.text(this, "Birden çok klasör için basılı tutun", 13, Ui.SUBTEXT, false);
    hint.setSingleLine(true);
    hint.setEllipsize(android.text.TextUtils.TruncateAt.END);
    actions.addView(hint, new LinearLayout.LayoutParams(0, -2, 1));
    shuffleAll = Cards.bigButton(this, "🔀  Karışık çal",
        v -> playFolders(folders, MusicService.SHUFFLED, "Tüm şarkılar"));
    shuffleAll.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 10));
    actions.addView(shuffleAll);
    root.addView(actions);

    chooseBar = new LinearLayout(this);
    chooseBar.setGravity(Gravity.CENTER_VERTICAL);
    chooseBar.setPadding(ap, ap, ap, 0);
    chooseCount = Ui.text(this, "", 16, Ui.TEXT, true);
    chooseCount.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 8), 0);
    chooseBar.addView(chooseCount, new LinearLayout.LayoutParams(0, -2, 1));
    choosePlay = Cards.bigButton(this, "▶  Sırayla çal", v -> playChosen(MusicService.IN_ORDER));
    chooseBar.addView(choosePlay, new LinearLayout.LayoutParams(-2, -2));
    chooseMixed = Cards.bigButton(this, "🔀  Karışık çal", v -> playChosen(MusicService.SHUFFLED));
    LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-2, -2);
    mlp.setMargins(Ui.dp(this, 8), 0, 0, 0);
    chooseBar.addView(chooseMixed, mlp);
    // The chosen folders, with their songs or videos (asked first).
    TextView remove = Cards.bigButton(this, "🗑  Sil", v -> deleteChosen());
    Ui.rounded(remove, 0xFFB91C1C, 14);
    LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-2, -2);
    rlp.setMargins(Ui.dp(this, 8), 0, Ui.dp(this, 8), 0);
    chooseBar.addView(remove, rlp);
    TextView cancel = Cards.bigButton(this, "✕", v -> clearChoice());
    Ui.rounded(cancel, Ui.CARD, 14);
    chooseBar.addView(cancel, new LinearLayout.LayoutParams(-2, -2));
    root.addView(chooseBar);

    searchBar = new LinearLayout(this);
    searchBar.setGravity(Gravity.CENTER_VERTICAL);
    searchBar.setPadding(ap, ap, ap, 0);
    searchBox = new android.widget.EditText(this);
    searchBox.setSingleLine(true);
    searchBox.setTextSize(18);
    searchBox.setTextColor(Ui.TEXT);
    searchBox.setHintTextColor(Ui.SUBTEXT);
    searchBox.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
        | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
    searchBox.setInputType(android.text.InputType.TYPE_CLASS_TEXT
        | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
    searchBox.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
    Ui.rounded(searchBox, Ui.CARD, 14);
    searchBox.addTextChangedListener(new android.text.TextWatcher() {
      @Override public void beforeTextChanged(CharSequence t, int a, int b, int c) {}
      @Override public void onTextChanged(CharSequence t, int a, int b, int c) {}
      @Override public void afterTextChanged(android.text.Editable e) {
        if (!searching) return;
        if (music) musicQuery = e.toString(); else videoQuery = e.toString();
        filter();
      }
    });
    searchBox.setOnEditorActionListener((v, action, ev) -> {
      keyboard(false);
      return true;
    });
    searchBar.addView(searchBox, new LinearLayout.LayoutParams(0, -2, 1));
    searchCount = Ui.text(this, "", 14, Ui.SUBTEXT, false);
    searchCount.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 8), 0);
    searchBar.addView(searchCount);
    // Clears the words; with no words, closes the search.
    TextView clear = Cards.bigButton(this, "✕", v -> {
      if (searchBox.length() > 0) {
        searchBox.setText("");
        keyboard(true);
      } else {
        closeSearch();
      }
    });
    clear.setPadding(Ui.dp(this, 18), Ui.dp(this, 10), Ui.dp(this, 18), Ui.dp(this, 10));
    Ui.rounded(clear, Ui.CARD, 14);
    searchBar.addView(clear, new LinearLayout.LayoutParams(-2, -2));
    root.addView(searchBar);

    grid = Cards.grid(this);
    grid.setAdapter(adapter);
    grid.setOnItemClickListener((p, v, i, id) -> {
      VideoStore.Folder f = folders.get(i);
      if (!chosen.isEmpty()) {
        toggleChoice(f);
        return;
      }
      startActivity(new Intent(this, FolderActivity.class)
          .putExtra("bucket", f.bucket).putExtra("name", f.name).putExtra("muzik", music));
    });
    // Held: chosen, to play together (music) or to delete (both sides).
    grid.setOnItemLongClickListener((p, v, i, id) -> {
      toggleChoice(folders.get(i));
      return true;
    });
    root.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));

    songList = Cards.grid(this);
    songList.setFastScrollEnabled(true);   // 2800 songs: a handle to drag
    songList.setAdapter(songAdapter);
    songList.setOnItemClickListener((p, v, i, id) -> playSongs(i));
    songList.setOnItemLongClickListener((p, v, i, id) -> {
      if (i < songs.size()) Dosya.manage(this, songs.get(i), this::reload);
      return true;
    });
    root.addView(songList, new LinearLayout.LayoutParams(-1, 0, 1));

    results = Cards.grid(this);
    results.setFastScrollEnabled(true);
    results.setAdapter(foundAdapter);
    results.setOnItemClickListener((p, v, i, id) -> playFound(i));
    results.setOnItemLongClickListener((p, v, i, id) -> {
      if (i < found.size()) Dosya.manage(this, found.get(i), this::reload);
      return true;
    });
    // Scrolling the results puts the keyboard away, so more of them show.
    results.setOnScrollListener(new android.widget.AbsListView.OnScrollListener() {
      @Override public void onScrollStateChanged(android.widget.AbsListView v, int state) {
        if (state != SCROLL_STATE_IDLE) keyboard(false);
      }
      @Override public void onScroll(android.widget.AbsListView v, int a, int b, int c) {}
    });
    root.addView(results, new LinearLayout.LayoutParams(-1, 0, 1));

    // The bottom: the video side's last video on the left and, while music plays, the
    // music on the right ("Şu an çalıyor"); alone, either takes the whole width.
    LinearLayout bottom = new LinearLayout(this);
    bottom.setBackgroundColor(Ui.BG);
    resumeBox = new LinearLayout(this);
    resumeBox.setOrientation(LinearLayout.VERTICAL);
    bottom.addView(resumeBox, new LinearLayout.LayoutParams(0, -2, 1));
    mini = new MiniBar(this);
    LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, -1, 1);
    mp.setMargins(Ui.dp(this, 1), 0, 0, 0);   // a thin line between the two halves
    bottom.addView(mini.view, mp);
    root.addView(bottom, new LinearLayout.LayoutParams(-1, -2));
    setContentView(root);
    showActions();
  }

  @Override public void onBackPressed() {
    if (searching) {
      closeSearch();
      return;
    }
    if (!chosen.isEmpty()) {
      clearChoice();
      return;
    }
    super.onBackPressed();
  }

  private void toggleChoice(VideoStore.Folder f) {
    if (!chosen.remove(f.bucket)) chosen.add(f.bucket);
    adapter.notifyDataSetChanged();
    showActions();
  }

  private void clearChoice() {
    chosen.clear();
    adapter.notifyDataSetChanged();
    showActions();
  }

  private void showActions() {
    actions.setVisibility(chosen.isEmpty() && !searching ? View.VISIBLE : View.GONE);
    chooseBar.setVisibility(!chosen.isEmpty() && !searching ? View.VISIBLE : View.GONE);
    searchBar.setVisibility(searching ? View.VISIBLE : View.GONE);
    results.setVisibility(searching ? View.VISIBLE : View.GONE);
    styleSearchButton();
    choosePlay.setVisibility(music ? View.VISIBLE : View.GONE);
    chooseMixed.setVisibility(music ? View.VISIBLE : View.GONE);
    boolean list = music && allSongs;
    headTitle.setVisibility(music ? View.GONE : View.VISIBLE);
    musicViews.setVisibility(music ? View.VISIBLE : View.GONE);
    shuffleAll.setVisibility(music ? View.VISIBLE : View.GONE);
    hint.setText(music ? "Birden çok klasör için basılı tutun" : "Silmek için klasöre basılı tutun");
    hint.setVisibility(!list ? View.VISIBLE : View.INVISIBLE);
    headCount.setText(list ? songs.size() + " şarkı" : folders.size() + " klasör");
    grid.setVisibility(list || searching ? View.GONE : View.VISIBLE);
    songList.setVisibility(list && !searching ? View.VISIBLE : View.GONE);
    styleViewTabs();
    int files = 0;
    for (VideoStore.Folder f : folders) if (chosen.contains(f.bucket)) files += f.videos.size();
    chooseCount.setText(chosen.size() + " klasör  ·  " + files + (music ? " şarkı" : " video"));
  }

  private void deleteChosen() {
    List<VideoStore.Folder> list = new ArrayList<>();
    for (VideoStore.Folder f : folders) if (chosen.contains(f.bucket)) list.add(f);
    Dosya.deleteFolders(this, list, music, () -> {
      clearChoice();
      reload();
    });
  }

  private void playChosen(int how) {
    List<VideoStore.Folder> list = new ArrayList<>();
    for (VideoStore.Folder f : folders) if (chosen.contains(f.bucket)) list.add(f);
    if (list.isEmpty()) return;
    String name = list.size() == 1 ? list.get(0).name : list.size() + " klasör";
    playFolders(list, how, name);
    clearChoice();
  }

  /** The songs of `list`, folder after folder, as one list. */
  private void playFolders(List<VideoStore.Folder> list, int how, String name) {
    int n = 0;
    for (VideoStore.Folder f : list) n += f.videos.size();
    if (n == 0) return;
    long[] ids = new long[n];
    int k = 0;
    for (VideoStore.Folder f : list) for (VideoStore.Video v : f.videos) ids[k++] = v.id;
    startActivity(new Intent(this, MusicActivity.class)
        .putExtra("ids", ids).putExtra("index", 0).putExtra("name", name).putExtra("nasil", how));
  }

  // --- music: "Tüm şarkılar" -------------------------------------------------------

  private final BaseAdapter songAdapter = new BaseAdapter() {
    @Override public int getCount() { return songs.size(); }
    @Override public Object getItem(int i) { return songs.get(i); }
    @Override public long getItemId(int i) { return songs.get(i).id; }

    @Override public View getView(int i, View convert, ViewGroup parent) {
      // A square cover card (Küçük / Orta / Büyük) or a row (Liste).
      Cards.Holder h = Cards.get(MainActivity.this, convert, true);
      VideoStore.Video v = songs.get(i);
      MusicService s = MusicService.instance;
      boolean now = s != null && s.song() != null && s.song().id == v.id;
      h.title.setText(v.title);
      h.title.setTextColor(now ? Ui.ACCENT : Ui.TEXT);
      String by = MusicStore.byline(v);
      h.sub.setText(now ? "▶  Şimdi çalıyor" : (by.isEmpty() ? v.folder : by + "  ·  " + v.folder));
      h.sub.setTextColor(now ? Ui.ACCENT : Ui.SUBTEXT);
      h.badge.setText(Ui.time(v.duration));
      long at = Ui.songPosition(MainActivity.this, v.id);
      Cards.setProgress(h, v.duration > 0 ? (float) at / v.duration : 0);
      Ui.rounded(h.root, Ui.CARD, 10);
      Thumbs.load(MainActivity.this, v, h.thumb);
      h.more.setVisibility(View.VISIBLE);
      h.more.setOnClickListener(x -> Dosya.manage(MainActivity.this, v, MainActivity.this::reload));
      return h.root;
    }
  };

  /** Every song in the list's order, from `index`. */
  private void playSongs(int index) {
    if (index < 0 || index >= songs.size()) return;
    long[] ids = new long[songs.size()];
    for (int k = 0; k < ids.length; k++) ids[k] = songs.get(k).id;
    startActivity(new Intent(this, MusicActivity.class)
        .putExtra("ids", ids).putExtra("index", index).putExtra("name", "Tüm şarkılar")
        .putExtra("nasil", MusicService.IN_ORDER));
  }

  private TextView viewTab(String label, boolean forSongs) {
    TextView t = Ui.text(this, label, 15, Ui.TEXT, true);
    t.setGravity(Gravity.CENTER);
    t.setPadding(Ui.dp(this, 14), Ui.dp(this, 7), Ui.dp(this, 14), Ui.dp(this, 7));
    t.setOnClickListener(v -> {
      if (allSongs == forSongs) return;
      allSongs = forSongs;
      Ui.setFlag(this, Ui.MUSIC + "tum_sarkilar", forSongs);
      chosen.clear();
      adapter.notifyDataSetChanged();
      showActions();
    });
    return t;
  }

  private void styleViewTabs() {
    Ui.rounded(foldersTab, allSongs ? 0x00000000 : Ui.ACCENT_DIM, 17);
    Ui.rounded(songsTab, allSongs ? Ui.ACCENT_DIM : 0x00000000, 17);
    foldersTab.setTextColor(allSongs ? Ui.SUBTEXT : Ui.TEXT);
    songsTab.setTextColor(allSongs ? Ui.TEXT : Ui.SUBTEXT);
  }

  /** The two-part switch in the top bar. */
  private View tabs() {
    LinearLayout box = new LinearLayout(this);
    box.setGravity(Gravity.CENTER_VERTICAL);
    LinearLayout pair = new LinearLayout(this);
    int p = Ui.dp(this, 3);
    pair.setPadding(p, p, p, p);
    Ui.rounded(pair, Ui.CARD, 22);
    videoTab = tab("🎬  Video", false);
    musicTab = tab("🎵  Müzik", true);
    pair.addView(videoTab);
    pair.addView(musicTab);
    box.addView(pair);
    searchButton = Ui.text(this, "🔍  Ara", 15, Ui.ACCENT, true);
    searchButton.setGravity(Gravity.CENTER);
    searchButton.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 8));
    searchButton.setOnClickListener(v -> {
      if (searching) closeSearch(); else openSearch();
    });
    LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-2, -2);
    slp.setMargins(Ui.dp(this, 12), 0, 0, 0);
    box.addView(searchButton, slp);
    styleTabs();
    return box;
  }

  private TextView tab(String label, boolean forMusic) {
    TextView t = Ui.text(this, label, 16, Ui.TEXT, true);
    t.setGravity(Gravity.CENTER);
    t.setPadding(Ui.dp(this, 18), Ui.dp(this, 8), Ui.dp(this, 18), Ui.dp(this, 8));
    t.setOnClickListener(v -> setMusic(forMusic));
    return t;
  }

  private void styleTabs() {
    Ui.rounded(videoTab, music ? 0x00000000 : Ui.ACCENT_DIM, 19);
    Ui.rounded(musicTab, music ? Ui.ACCENT_DIM : 0x00000000, 19);
    videoTab.setTextColor(music ? Ui.SUBTEXT : Ui.TEXT);
    musicTab.setTextColor(music ? Ui.TEXT : Ui.SUBTEXT);
  }

  private void setMusic(boolean on) {
    if (on == music) return;
    music = on;
    Ui.setMusicMode(this, on);
    styleTabs();
    chosen.clear();
    if (searching) showQuery();
    found.clear();
    searchCount.setText("");   // counted again when this side's files are read
    foundAdapter.notifyDataSetChanged();
    results.setAdapter(foundAdapter);   // new cards: square for songs, wide for videos
    showActions();
    folders.clear();
    resumeBox.removeAllViews();
    mini.onlyWhilePlaying(false);
    grid.setAdapter(adapter);   // new cards: square covers for music, wide for videos
    load();
  }

  @Override protected void onResume() {
    super.onResume();
    if (themeSeen != Ui.themeVersion) {
      recreate();
      return;
    }
    mini.start();
    load();
  }

  @Override protected void onPause() {
    super.onPause();
    mini.stop();
  }

  private String permission() {
    // Android 12 and older have one permission for all media files.
    if (android.os.Build.VERSION.SDK_INT < 33) return Manifest.permission.READ_EXTERNAL_STORAGE;
    return music ? Manifest.permission.READ_MEDIA_AUDIO : Manifest.permission.READ_MEDIA_VIDEO;
  }

  private void load() {
    if (checkSelfPermission(permission()) != PackageManager.PERMISSION_GRANTED) {
      empty.setText(music ? "Şarkıları göstermek için izin gerekiyor."
                          : "Videoları göstermek için izin gerekiyor.");
      empty.setVisibility(View.VISIBLE);
      folders.clear();
      adapter.notifyDataSetChanged();
      resumeBox.removeAllViews();
      if (asked) return;
      asked = true;
      // Both at once, so switching sides later does not ask again.
      requestPermissions(android.os.Build.VERSION.SDK_INT < 33
          ? new String[] {Manifest.permission.READ_EXTERNAL_STORAGE}
          : new String[] {Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_AUDIO}, 1);
      return;
    }
    reload();
  }

  @Override public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
    if (checkSelfPermission(permission()) == PackageManager.PERMISSION_GRANTED) reload();
  }

  private void reload() {
    final boolean forMusic = music;
    final int load = ++loads;
    new Thread(() -> {
      List<VideoStore.Folder> list = forMusic ? MusicStore.folders(this) : VideoStore.folders(this);
      // The last video list, for the video side's strip at the bottom (the music
      // bar shows the last song itself).
      List<VideoStore.Video> last = forMusic ? new ArrayList<>()
          : VideoStore.byIds(this, Ui.lastIds(this, ""));
      // File-based lengths (fragmented MP4) are read here, not on the UI thread.
      for (VideoStore.Video v : last) v.duration = VideoStore.duration(this, v);
      runOnUiThread(() -> {
        if (load != loads || forMusic != music) return;
        folders.clear();
        folders.addAll(list);
        adapter.notifyDataSetChanged();
        songs.clear();
        if (forMusic) songs.addAll(allSongs(list));
        songAdapter.notifyDataSetChanged();
        filter(false);   // the same results, kept where they were scrolled to
        showActions();
        String none = forMusic ? "Hiç şarkı bulunamadı." : "Hiç video bulunamadı.";
        empty.setText(list.isEmpty() ? none : "");
        empty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
        showResume(last);
      });
    }).start();
  }

  // --- search ---------------------------------------------------------------------

  private final BaseAdapter foundAdapter = new BaseAdapter() {
    @Override public int getCount() { return found.size(); }
    @Override public Object getItem(int i) { return found.get(i); }
    @Override public long getItemId(int i) { return found.get(i).id; }

    @Override public View getView(int i, View convert, ViewGroup parent) {
      VideoStore.Video v = found.get(i);
      Cards.Holder h = Cards.get(MainActivity.this, convert, music);
      h.title.setText(v.title);
      Ui.rounded(h.root, Ui.CARD, 10);
      h.more.setVisibility(View.VISIBLE);
      h.more.setOnClickListener(x -> Dosya.manage(MainActivity.this, v, MainActivity.this::reload));
      if (music) {
        MusicService s = MusicService.instance;
        boolean now = s != null && s.song() != null && s.song().id == v.id;
        h.title.setTextColor(now ? Ui.ACCENT : Ui.TEXT);
        String by = MusicStore.byline(v);
        h.sub.setText(now ? "▶  Şimdi çalıyor" : (by.isEmpty() ? v.folder : by + "  ·  " + v.folder));
        h.sub.setTextColor(now ? Ui.ACCENT : Ui.SUBTEXT);
        h.badge.setText(Ui.time(v.duration));
        long at = Ui.songPosition(MainActivity.this, v.id);
        Cards.setProgress(h, v.duration > 0 ? (float) at / v.duration : 0);
      } else {
        h.title.setTextColor(Ui.TEXT);
        h.sub.setText(v.folder + "  ·  " + Ui.size(v.size));
        h.sub.setTextColor(Ui.SUBTEXT);
        // MediaStore's length; 0 for fragmented MP4 (read from the file only in the folder).
        h.badge.setText(v.duration > 0 ? Ui.time(v.duration) : "");
        h.badge.setVisibility(v.duration > 0 ? View.VISIBLE : View.GONE);
        long at = Ui.position(MainActivity.this, v.id);
        Cards.setProgress(h, v.duration > 0 ? (float) at / v.duration : 0);
      }
      Thumbs.load(MainActivity.this, v, h.thumb);
      return h.root;
    }
  };

  private void openSearch() {
    if (!chosen.isEmpty()) clearChoice();
    searching = true;
    showQuery();
    showActions();
    filter();
    searchBox.requestFocus();
    keyboard(true);
  }

  private void closeSearch() {
    keyboard(false);
    searching = false;
    searchBox.clearFocus();
    showActions();
  }

  /** This side's words in the box, the cursor at their end. */
  private void showQuery() {
    String q = music ? musicQuery : videoQuery;
    boolean was = searching;
    searching = false;   // setText must not overwrite the other side's words
    searchBox.setText(q);
    searching = was;
    searchBox.setSelection(q.length());
    searchBox.setHint(music ? "Şarkı, sanatçı, albüm ya da klasör ara" : "Video ya da klasör ara");
  }

  private void keyboard(boolean show) {
    android.view.inputmethod.InputMethodManager im =
        (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
    if (im == null) return;
    if (show) {
      searchBox.post(() -> im.showSoftInput(searchBox, 0));
    } else {
      im.hideSoftInputFromWindow(searchBox.getWindowToken(), 0);
    }
  }

  private void styleSearchButton() {
    if (searchButton == null) return;
    Ui.rounded(searchButton, searching ? Ui.ACCENT_DIM : Ui.CARD, 18);
    searchButton.setTextColor(searching ? Ui.TEXT : Ui.ACCENT);
  }

  /**
   * The files of this side whose name (songs: also artist and album) or folder holds
   * every word typed, in any order; Turkish letters match their plain form too, so
   * "sarki" finds "Şarkı". Sorted by name.
   */
  private void filter() {
    filter(true);
  }

  private void filter(boolean top) {
    found.clear();
    String q = fold(music ? musicQuery : videoQuery).trim();
    if (searching && !q.isEmpty()) {
      String[] words = q.split("\\s+");
      List<VideoStore.Video> all = music ? songs : allVideos();
      for (VideoStore.Video v : all) {
        String hay = fold(v.title + " " + v.folder
            + (music ? " " + v.artist + " " + v.album : ""));
        boolean match = true;
        for (String w : words) {
          if (!hay.contains(w)) {
            match = false;
            break;
          }
        }
        if (match) found.add(v);
      }
    }
    foundAdapter.notifyDataSetChanged();
    if (top) results.setSelection(0);
    if (searchCount != null) {
      searchCount.setText(q.isEmpty() ? "" : found.size() + (music ? " şarkı" : " video"));
    }
  }

  /** Every video of every folder, by name (Turkish order). */
  private List<VideoStore.Video> allVideos() {
    return allSongs(folders);
  }

  /** Lower case, Turkish letters to their plain form: "Şarkı Ç" → "sarki c". */
  static String fold(String s) {
    if (s == null) return "";
    String l = s.toLowerCase(new java.util.Locale("tr", "TR"));
    StringBuilder b = new StringBuilder(l.length());
    for (int i = 0; i < l.length(); i++) {
      char c = l.charAt(i);
      switch (c) {
        case 'ı': c = 'i'; break;
        case 'ş': c = 's'; break;
        case 'ç': c = 'c'; break;
        case 'ğ': c = 'g'; break;
        case 'ö': c = 'o'; break;
        case 'ü': c = 'u'; break;
        case 'â': c = 'a'; break;
        case 'î': c = 'i'; break;
        case 'û': c = 'u'; break;
        case '_': case '-': case '.': c = ' '; break;
        default: break;
      }
      b.append(c);
    }
    return b.toString();
  }

  /** The results, from the one touched: songs in the music player, videos in the video player. */
  private void playFound(int index) {
    if (index < 0 || index >= found.size()) return;
    keyboard(false);
    long[] ids = new long[found.size()];
    for (int k = 0; k < ids.length; k++) ids[k] = found.get(k).id;
    String q = (music ? musicQuery : videoQuery).trim();
    String name = "Arama: " + q;
    if (music) {
      startActivity(new Intent(this, MusicActivity.class)
          .putExtra("ids", ids).putExtra("index", index).putExtra("name", name)
          .putExtra("nasil", MusicService.IN_ORDER));
    } else {
      startActivity(new Intent(this, PlayerActivity.class)
          .putExtra("ids", ids).putExtra("index", index).putExtra("name", name));
    }
  }

  /** The songs of every folder, by file name (Turkish order), for "Tüm şarkılar". */
  private static List<VideoStore.Video> allSongs(List<VideoStore.Folder> list) {
    List<VideoStore.Video> all = new ArrayList<>();
    for (VideoStore.Folder f : list) all.addAll(f.videos);
    final java.text.Collator tr = java.text.Collator.getInstance(new java.util.Locale("tr", "TR"));
    java.util.Collections.sort(all, (a, b) -> tr.compare(a.title, b.title));
    return all;
  }

  /** The last video list, resumed at its video and position with one tap, at the bottom. */
  private void showResume(List<VideoStore.Video> last) {
    resumeBox.removeAllViews();
    // Each side its own: the video side the last video (with the music beside it
    // while it plays), the music side the last song (the music bar).
    mini.onlyWhilePlaying(!music);
    resumeBox.setVisibility(music || last.isEmpty() ? View.GONE : View.VISIBLE);
    if (music || last.isEmpty()) return;
    String p = "";
    int index = Math.max(0, Math.min(Ui.lastIndex(this, p), last.size() - 1));
    VideoStore.Video v = last.get(index);

    // A strip at the bottom like the music's (MiniBar): the video's picture, where it
    // stopped, and a play button; a tap anywhere continues it.
    LinearLayout card = new LinearLayout(this);
    card.setOrientation(LinearLayout.HORIZONTAL);
    card.setGravity(Gravity.CENTER_VERTICAL);
    card.setBackgroundColor(Ui.SURFACE);
    int pad = Ui.dp(this, 8);
    card.setPadding(pad, pad, pad, pad);

    ImageView thumb = new ImageView(this);
    thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
    thumb.setClipToOutline(true);
    Ui.rounded(thumb, Ui.CARD, 6);
    Thumbs.load(this, v, thumb);
    card.addView(thumb, new LinearLayout.LayoutParams(Ui.dp(this, 92), Ui.dp(this, 52)));

    LinearLayout texts = new LinearLayout(this);
    texts.setOrientation(LinearLayout.VERTICAL);
    texts.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 8), 0);
    texts.addView(Ui.text(this, "En son çalınan", 11, Ui.ACCENT, true));
    TextView title = Ui.text(this, v.title, 15, Ui.TEXT, true);
    title.setSingleLine(true);
    title.setEllipsize(android.text.TextUtils.TruncateAt.END);
    texts.addView(title);
    long at = Ui.position(this, v.id);
    String where = (at > 0 ? Ui.time(at) + " / " : "") + Ui.time(VideoStore.duration(this, v));
    String list = Ui.lastName(this, p);
    // With shuffle the number is the place in the shuffled order, as in the player.
    int shown = index + 1;
    int pos = Ui.lastOrderPos(this, p);
    int[] order = Ui.lastOrder(this, p);
    if (Ui.flag(this, p + "karistir", false) && order.length == last.size()
        && pos >= 0 && pos < order.length && order[pos] == index) {
      shown = pos + 1;
    }
    TextView sub = Ui.text(this, "▶  " + where + "  ·  "
        + (list.isEmpty() ? "" : list + "  ") + shown + "/" + last.size(), 12, Ui.SUBTEXT, false);
    sub.setSingleLine(true);
    sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
    texts.addView(sub);
    card.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));

    Icon play = new Icon(this, Icon.PLAY, 0.5f);
    int button = Ui.dp(this, 60);
    card.addView(play, new LinearLayout.LayoutParams(button, button));

    long[] ids = new long[last.size()];
    for (int i = 0; i < ids.length; i++) ids[i] = last.get(i).id;
    final int start = index;
    final Class<?> screen = PlayerActivity.class;
    // Asked for: the music stops and the video starts (it is not resumed afterwards).
    View.OnClickListener resume = x -> {
      MusicService m = MusicService.instance;
      if (m != null && m.playing()) m.pause();
      startActivity(new Intent(this, screen)
          .putExtra("ids", ids).putExtra("index", start).putExtra("name", list)
          .putExtra("devam", true));
    };
    card.setOnClickListener(resume);
    play.setOnClickListener(resume);
    resumeBox.addView(card, new LinearLayout.LayoutParams(-1, -2));
  }
}
