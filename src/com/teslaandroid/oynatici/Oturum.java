package com.teslaandroid.oynatici;

/**
 * Only one of the two players owns the media session at a time. The car's
 * card and the tablet bar follow one session; with the video and the music
 * session both active they could show the wrong one. The player that starts
 * playing claims; the other one pauses and takes its session off.
 * Main thread only.
 */
final class Oturum {
  private Oturum() {}

  interface Owner {
    /** Another player took over: pause and deactivate the session. */
    void yieldSession();
  }

  private static Owner current;

  static void claim(Owner o) {
    Owner old = current;
    current = o;
    if (old != null && old != o) old.yieldSession();
  }

  static void release(Owner o) {
    if (current == o) current = null;
  }
}
