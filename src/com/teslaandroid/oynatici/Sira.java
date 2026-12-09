package com.teslaandroid.oynatici;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;

/**
 * Play order of a list, the same rules as the video player's:
 * shuffle is continuous (a new round is drawn when one ends) and within a
 * round nothing comes twice; a shuffle drawn mid-round puts what was already
 * played first, as history, then the current item, then the rest at random.
 * Repeat: 0 off, 1 list, 2 one.
 */
final class Sira {
  private final Random random = new Random();
  final LinkedHashSet<Integer> played = new LinkedHashSet<>();
  int size;
  int index;                 // list index playing
  int[] order = new int[0];  // play order (shuffled or 0..n-1)
  int pos;                   // place of `index` in `order`
  boolean shuffle;
  int repeat;
  private int[] nextRound;

  /** A new list starting at `start`; `played` is kept only if the caller refills it. */
  void reset(int listSize, int start) {
    size = listSize;
    index = Math.max(0, Math.min(start, listSize - 1));
    played.clear();
    nextRound = null;
  }

  void build() {
    nextRound = null;
    order = new int[size];
    if (shuffle) {
      List<Integer> head = new ArrayList<>();
      for (int p : played) if (p != index && p < size) head.add(p);
      List<Integer> rest = new ArrayList<>();
      for (int i = 0; i < size; i++) if (i != index && !played.contains(i)) rest.add(i);
      Collections.shuffle(rest, random);
      int k = 0;
      for (int p : head) order[k++] = p;
      pos = k;
      order[k++] = index;
      for (int p : rest) order[k++] = p;
    } else {
      for (int i = 0; i < size; i++) order[i] = i;
      pos = index;
    }
  }

  /** Last time's shuffled order, if it still fits this list exactly. */
  boolean restore(int[] saved) {
    if (!shuffle || saved.length != size) return false;
    boolean[] seen = new boolean[size];
    int at = -1;
    for (int i = 0; i < size; i++) {
      int v = saved[i];
      if (v < 0 || v >= size || seen[v]) return false;
      seen[v] = true;
      if (v == index) at = i;
    }
    order = saved;
    pos = at;
    nextRound = null;
    return true;
  }

  /** Called after shuffle or repeat changed. */
  void forgetNextRound() {
    nextRound = null;
  }

  private int[] nextRound() {
    if (nextRound != null) return nextRound;
    int[] o = new int[size];
    for (int i = 0; i < size; i++) o[i] = i;
    if (shuffle) {
      for (int i = size - 1; i > 0; i--) {
        int j = random.nextInt(i + 1);
        int t = o[i];
        o[i] = o[j];
        o[j] = t;
      }
      // The new round does not open with the item that just ended.
      if (size > 1 && o[0] == index) {
        o[0] = o[1];
        o[1] = index;
      }
    }
    nextRound = o;
    return o;
  }

  /** The list index that follows, or -1. `manual`: the next button. */
  int next(boolean manual) {
    if (size == 0) return -1;
    if (repeat == 2 && !manual) return index;
    if (pos + 1 < order.length) return order[pos + 1];
    if (shuffle || repeat == 1) return nextRound()[0];
    return -1;
  }

  /** Moves to what next(manual) returned. */
  void commitNext(boolean manual) {
    if (repeat == 2 && !manual) return;
    if (pos + 1 < order.length) {
      pos++;
    } else {
      order = nextRound();
      nextRound = null;
      pos = 0;
      played.clear();   // a new round: everything may come again
    }
    index = order[pos];
  }

  /**
   * An item picked from the list, at order place `i`. With shuffle it is moved
   * right after the current one, so the unplayed items it jumped over stay
   * ahead. Returns the list index to play; `pos` is already moved.
   */
  int pick(int i) {
    if (!shuffle) {
      pos = i;
      index = order[i];
      return index;
    }
    int picked = order[i];
    List<Integer> rest = new ArrayList<>();
    for (int k = 0; k < order.length; k++) if (k != i) rest.add(order[k]);
    int at = i < pos ? pos : pos + 1;   // a removed earlier entry shifts the current one
    rest.add(at, picked);
    for (int k = 0; k < order.length; k++) order[k] = rest.get(k);
    nextRound = null;
    pos = at;
    index = picked;
    return index;
  }

  /**
   * The place shown over the player (asked for, 9 Dec 2026). In order: "190 / 504".
   * Shuffled: how many have played this round, then where the item is in the
   * list itself (by name): "23 (190/504)". `pos` is the place in the play order,
   * `index` in the list, both from 0.
   */
  static String place(int pos, int index, int n, boolean shuffled) {
    if (!shuffled) return (pos + 1) + " / " + n;
    return (pos + 1) + " (" + (index + 1) + "/" + n + ")";
  }

  /** The list is over: back to the first of the order, a new round (nothing played yet). */
  void toStart() {
    pos = 0;
    index = order.length > 0 ? order[0] : -1;
    played.clear();
    nextRound = null;
  }

  /** One step back in the order, or -1 at the start. */
  int previous() {
    if (pos == 0) return -1;
    pos--;
    index = order[pos];
    return index;
  }

  // --- an item deleted from the list (the list panel's "•••") -----------------------

  /** What remove() did. */
  static final int OTHER = 0, NEXT = 1, ENDED = 2, EMPTY = 3;

  /**
   * List index `p` was taken out of the list. OTHER: it was not the one playing
   * (`index` and `pos` still point at the same item). NEXT: it was, and `index`
   * is now the one that comes next in the order (a new round when it was the
   * last and shuffle or repeat list is on). ENDED: it was the last with nothing
   * after it; `index` is the first of the order, to be shown paused. EMPTY:
   * nothing is left.
   */
  int remove(int p) {
    int at = placeOf(order, p);
    order = without(order, p);
    shift(played, p);
    size--;
    nextRound = null;
    if (at >= 0 && at < pos) pos--;
    if (p != index) {
      if (index > p) index--;
      return OTHER;
    }
    if (size <= 0) {
      index = -1;
      pos = 0;
      return EMPTY;
    }
    if (pos < order.length) {
      index = order[pos];
      return NEXT;
    }
    pos = 0;
    if (shuffle || repeat == 1) {
      index = -1;   // nothing to keep off the new round's first place
      order = nextRound();
      nextRound = null;
      played.clear();
      index = order[0];
      return NEXT;
    }
    index = order[0];
    return ENDED;
  }

  /** Where list index `p` is in `order`, or -1. */
  static int placeOf(int[] order, int p) {
    for (int k = 0; k < order.length; k++) if (order[k] == p) return k;
    return -1;
  }

  /** `order` without list index `p`; the indexes after it are one lower. */
  static int[] without(int[] order, int p) {
    int n = 0;
    for (int v : order) if (v != p) n++;
    int[] out = new int[n];
    int k = 0;
    for (int v : order) if (v != p) out[k++] = v > p ? v - 1 : v;
    return out;
  }

  /** The same for a set of list indexes (the played ones), in its order. */
  static void shift(LinkedHashSet<Integer> set, int p) {
    List<Integer> keep = new ArrayList<>();
    for (int v : set) if (v != p) keep.add(v > p ? v - 1 : v);
    set.clear();
    set.addAll(keep);
  }
}
