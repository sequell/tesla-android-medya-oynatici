package com.teslaandroid.oynatici;

import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Videos and songs on the device, from MediaStore. */
final class VideoStore {
  private VideoStore() {}

  /** One file: a video, or a song when `audio` is set (the name is historical). */
  static final class Video {
    long id;
    boolean audio;
    String artist = "";  // songs only
    String album = "";   // songs only
    String title;      // file name without extension
    String path;       // may be null for content without a file
    long duration;     // ms, 0 when MediaStore does not know it
    long size;
    String folder;
    long bucket;
    long modified;

    Uri raw;             // a file opened from another app that MediaStore does not know

    Uri uri() {
      if (id < 0 && raw != null) return raw;
      return ContentUris.withAppendedId(audio ? MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
          : MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id);
    }
  }

  static final class Folder {
    long bucket;
    String name;
    final List<Video> videos = new ArrayList<>();
  }

  private static final String[] COLS = {
    MediaStore.Video.Media._ID, MediaStore.Video.Media.DISPLAY_NAME,
    MediaStore.Video.Media.DATA, MediaStore.Video.Media.DURATION,
    MediaStore.Video.Media.SIZE, MediaStore.Video.Media.BUCKET_ID,
    MediaStore.Video.Media.BUCKET_DISPLAY_NAME, MediaStore.Video.Media.DATE_MODIFIED,
  };

  static List<Video> query(Context c, String where, String[] args) {
    List<Video> out = new ArrayList<>();
    try (Cursor cur = c.getContentResolver().query(
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI, COLS, where, args, null)) {
      if (cur == null) return out;
      while (cur.moveToNext()) {
        Video v = new Video();
        v.id = cur.getLong(0);
        v.title = stripExtension(cur.getString(1));
        v.path = cur.getString(2);
        v.duration = cur.getLong(3);
        v.size = cur.getLong(4);
        v.bucket = cur.getLong(5);
        v.folder = cur.getString(6) == null ? "" : cur.getString(6);
        v.modified = cur.getLong(7);
        out.add(v);
      }
    }
    return out;
  }

  static String stripExtension(String name) {
    if (name == null) return "";
    int dot = name.lastIndexOf('.');
    return dot > 0 ? name.substring(0, dot) : name;
  }

  /** Folders by name, each with its videos sorted by title. */
  static List<Folder> folders(Context c) {
    Map<Long, Folder> map = new LinkedHashMap<>();
    for (Video v : query(c, null, null)) {
      Folder f = map.get(v.bucket);
      if (f == null) {
        f = new Folder();
        f.bucket = v.bucket;
        f.name = v.folder;
        map.put(v.bucket, f);
      }
      f.videos.add(v);
    }
    List<Folder> out = new ArrayList<>(map.values());
    for (Folder f : out) sortByTitle(f.videos);
    Collections.sort(out, (a, b) -> a.name.compareToIgnoreCase(b.name));
    return out;
  }

  static List<Video> inFolder(Context c, long bucket) {
    List<Video> list = query(c, MediaStore.Video.Media.BUCKET_ID + "=?",
        new String[] {Long.toString(bucket)});
    sortByTitle(list);
    return list;
  }

  /** The given ids in the given order; ids that no longer exist are dropped. */
  static List<Video> byIds(Context c, long[] ids) {
    if (ids.length == 0) return new ArrayList<>();
    StringBuilder in = new StringBuilder();
    for (long id : ids) {
      if (in.length() > 0) in.append(',');
      in.append(id);
    }
    Map<Long, Video> found = new HashMap<>();
    for (Video v : query(c, MediaStore.Video.Media._ID + " IN (" + in + ")", null)) {
      found.put(v.id, v);
    }
    List<Video> out = new ArrayList<>();
    for (long id : ids) {
      Video v = found.get(id);
      if (v != null) out.add(v);
    }
    return out;
  }

  static void sortByTitle(List<Video> list) {
    final java.text.Collator tr = java.text.Collator.getInstance(new Locale("tr", "TR"));
    Collections.sort(list, (a, b) -> tr.compare(a.title, b.title));
  }

  /**
   * Length in ms, also for files MediaStore stored as 0 (YouTube downloads
   * are fragmented MP4 and their header says 0). Cached per id.
   */
  static long duration(Context c, Video v) {
    if (v.duration > 0) return v.duration;
    String key = "sure_" + v.id + "_" + v.modified;
    long cached = Ui.prefs(c).getLong(key, -1);
    if (cached >= 0) return cached;
    long d = Mp4Duration.read(v.path);
    Ui.prefs(c).edit().putLong(key, d).apply();
    return d;
  }
}
