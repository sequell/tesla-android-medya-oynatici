package com.teslaandroid.oynatici;

import android.content.Context;
import android.database.Cursor;
import android.provider.MediaStore;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Songs on the device, from MediaStore, as the same items the videos use. */
final class MusicStore {
  private MusicStore() {}

  // Everything that is audio except the phone's own sounds.
  private static final String SONGS = MediaStore.Audio.Media.IS_RINGTONE + "=0 AND "
      + MediaStore.Audio.Media.IS_NOTIFICATION + "=0 AND "
      + MediaStore.Audio.Media.IS_ALARM + "=0";

  private static final String[] COLS = {
    MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DISPLAY_NAME,
    MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.DURATION,
    MediaStore.Audio.Media.SIZE, MediaStore.Audio.Media.BUCKET_ID,
    MediaStore.Audio.Media.BUCKET_DISPLAY_NAME, MediaStore.Audio.Media.DATE_MODIFIED,
    MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM,
  };

  static List<VideoStore.Video> query(Context c, String where, String[] args) {
    List<VideoStore.Video> out = new ArrayList<>();
    String all = where == null ? SONGS : "(" + where + ") AND " + SONGS;
    try (Cursor cur = c.getContentResolver().query(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, COLS, all, args, null)) {
      if (cur == null) return out;
      while (cur.moveToNext()) {
        VideoStore.Video v = new VideoStore.Video();
        v.audio = true;
        v.id = cur.getLong(0);
        String file = VideoStore.stripExtension(cur.getString(1));
        v.path = cur.getString(2);
        v.duration = cur.getLong(3);
        v.size = cur.getLong(4);
        v.bucket = cur.getLong(5);
        v.folder = cur.getString(6) == null ? "" : cur.getString(6);
        v.modified = cur.getLong(7);
        // The file name, as on the card (and as "Adını değiştir" shows and changes it);
        // the tag's title is not used. Artist and album still come from the tags.
        v.title = file;
        // The artist: from the file name ("Sanatçı - Şarkı", most of the card), else the tag
        // (half the songs have none, and many tags are wrong or garbled).
        String named = artistOf(file);
        v.artist = !named.isEmpty() ? named : known(cur.getString(9));
        v.album = known(cur.getString(10));
        out.add(v);
      }
    }
    return out;
  }

  /** MediaStore writes "<unknown>" for a missing tag. */
  private static String known(String s) {
    if (s == null || s.trim().isEmpty() || "<unknown>".equals(s)) return "";
    return s.trim();
  }

  /** Folders by name, each with its songs in file-name order (track order on most albums). */
  static List<VideoStore.Folder> folders(Context c) {
    Map<Long, VideoStore.Folder> map = new LinkedHashMap<>();
    for (VideoStore.Video v : query(c, null, null)) {
      VideoStore.Folder f = map.get(v.bucket);
      if (f == null) {
        f = new VideoStore.Folder();
        f.bucket = v.bucket;
        f.name = v.folder;
        map.put(v.bucket, f);
      }
      f.videos.add(v);
    }
    List<VideoStore.Folder> out = new ArrayList<>(map.values());
    for (VideoStore.Folder f : out) sortByFile(f.videos);
    Collections.sort(out, (a, b) -> a.name.compareToIgnoreCase(b.name));
    return out;
  }

  static List<VideoStore.Video> inFolder(Context c, long bucket) {
    List<VideoStore.Video> list = query(c, MediaStore.Audio.Media.BUCKET_ID + "=?",
        new String[] {Long.toString(bucket)});
    sortByFile(list);
    return list;
  }

  /** The given ids in the given order; ids that no longer exist are dropped. */
  static List<VideoStore.Video> byIds(Context c, long[] ids) {
    if (ids.length == 0) return new ArrayList<>();
    StringBuilder in = new StringBuilder();
    for (long id : ids) {
      if (in.length() > 0) in.append(',');
      in.append(id);
    }
    Map<Long, VideoStore.Video> found = new HashMap<>();
    for (VideoStore.Video v : query(c, MediaStore.Audio.Media._ID + " IN (" + in + ")", null)) {
      found.put(v.id, v);
    }
    List<VideoStore.Video> out = new ArrayList<>();
    for (long id : ids) {
      VideoStore.Video v = found.get(id);
      if (v != null) out.add(v);
    }
    return out;
  }

  /** "01 - Intro.mp3" before "02 - ...": the file name keeps an album's order. */
  private static void sortByFile(List<VideoStore.Video> list) {
    final java.text.Collator tr = java.text.Collator.getInstance(new java.util.Locale("tr", "TR"));
    Collections.sort(list, (a, b) -> tr.compare(fileName(a), fileName(b)));
  }

  private static String fileName(VideoStore.Video v) {
    if (v.path == null) return v.title;
    int slash = v.path.lastIndexOf('/');
    return slash >= 0 ? v.path.substring(slash + 1) : v.path;
  }

  /** "Artist · Album", whichever is known. */
  /** The line under a song's name: its artist (empty when not known). */
  static String byline(VideoStore.Video v) {
    return v.artist;
  }

  /** "Tarkan - Hatasız Kul Olmaz" → "Tarkan"; "" when the name is not in that form. */
  static String artistOf(String fileName) {
    int dash = fileName.indexOf(" - ");
    if (dash <= 0) return "";
    String a = fileName.substring(0, dash).trim();
    return a.length() > 60 ? "" : a;   // a long first part is not a name
  }
}
