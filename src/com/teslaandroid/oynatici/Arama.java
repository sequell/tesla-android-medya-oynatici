package com.teslaandroid.oynatici;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Search, shared by the opening screen and the folder screen: the "🔍 Ara" key,
 * the box under the top bar, and the matching. Every word typed must be found,
 * in any order; Turkish letters match their plain form too ("sarki" finds "Şarkı").
 */
final class Arama {
  private Arama() {}

  interface Changed {
    void onQuery(String q);
  }

  /** The "🔍 Ara" key for the top bar. */
  static TextView button(Activity a, View.OnClickListener click) {
    TextView t = Ui.text(a, Dil.t("🔍  Ara"), 15, Ui.ACCENT, true);
    t.setGravity(Gravity.CENTER);
    t.setPadding(Ui.dp(a, 16), Ui.dp(a, 8), Ui.dp(a, 16), Ui.dp(a, 8));
    t.setOnClickListener(click);
    style(t, false);
    return t;
  }

  /** Filled while the search is open. */
  static void style(TextView button, boolean on) {
    Ui.rounded(button, on ? Ui.ACCENT_DIM : Ui.CARD, 18);
    button.setTextColor(on ? Ui.TEXT : Ui.ACCENT);
  }

  /** The box, how many were found, and ✕ (clears the words; with none, closes). */
  static final class Bar {
    final LinearLayout view;
    final EditText box;
    final TextView count;
    private final Activity a;
    private boolean quiet;   // setText from code: not the user's typing

    Bar(Activity a, Changed changed, Runnable close) {
      this.a = a;
      view = new LinearLayout(a);
      view.setGravity(Gravity.CENTER_VERTICAL);
      int p = Ui.dp(a, 10);
      view.setPadding(p, p, p, 0);
      box = new EditText(a);
      box.setSingleLine(true);
      box.setTextSize(18);
      box.setTextColor(Ui.TEXT);
      box.setHintTextColor(Ui.SUBTEXT);
      box.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
      box.setInputType(android.text.InputType.TYPE_CLASS_TEXT
          | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
      box.setPadding(Ui.dp(a, 16), Ui.dp(a, 12), Ui.dp(a, 16), Ui.dp(a, 12));
      Ui.rounded(box, Ui.CARD, 14);
      box.addTextChangedListener(new android.text.TextWatcher() {
        @Override public void beforeTextChanged(CharSequence t, int s, int b, int c) {}
        @Override public void onTextChanged(CharSequence t, int s, int b, int c) {}
        @Override public void afterTextChanged(android.text.Editable e) {
          if (!quiet) changed.onQuery(e.toString());
        }
      });
      box.setOnEditorActionListener((v, action, ev) -> {
        keyboard(false);
        return true;
      });
      view.addView(box, new LinearLayout.LayoutParams(0, -2, 1));
      count = Ui.text(a, "", 14, Ui.SUBTEXT, false);
      count.setPadding(Ui.dp(a, 14), 0, Ui.dp(a, 8), 0);
      view.addView(count);
      TextView clear = Cards.bigButton(a, "✕", v -> {
        if (box.length() > 0) {
          box.setText("");
          keyboard(true);
        } else {
          close.run();
        }
      });
      clear.setPadding(Ui.dp(a, 18), Ui.dp(a, 10), Ui.dp(a, 18), Ui.dp(a, 10));
      Ui.rounded(clear, Ui.CARD, 14);
      view.addView(clear, new LinearLayout.LayoutParams(-2, -2));
      view.setVisibility(View.GONE);
    }

    /** Puts `q` in the box without reporting it as typed; the cursor at its end. */
    void set(String q, String hint) {
      quiet = true;
      box.setText(q);
      quiet = false;
      box.setSelection(q.length());
      box.setHint(hint);
    }

    void open() {
      view.setVisibility(View.VISIBLE);
      box.requestFocus();
      keyboard(true);
    }

    void close() {
      keyboard(false);
      box.clearFocus();
      view.setVisibility(View.GONE);
    }

    void keyboard(boolean show) {
      InputMethodManager im = (InputMethodManager) a.getSystemService(Activity.INPUT_METHOD_SERVICE);
      if (im == null) return;
      if (show) box.post(() -> im.showSoftInput(box, 0));
      else im.hideSoftInputFromWindow(box.getWindowToken(), 0);
    }
  }

  /** The words of a search, folded; none when only spaces were typed. */
  static String[] words(String q) {
    String f = fold(q).trim();
    return f.isEmpty() ? new String[0] : f.split("\\s+");
  }

  /** Whether every word is in `text`. */
  static boolean matches(String[] words, String text) {
    String hay = fold(text);
    for (String w : words) if (!hay.contains(w)) return false;
    return true;
  }

  /** What a file is found by: its name, and for a song also its artist and album. */
  static String textOf(VideoStore.Video v, boolean withFolder) {
    StringBuilder b = new StringBuilder(v.title);
    if (withFolder) b.append(' ').append(v.folder);
    if (v.audio) b.append(' ').append(v.artist).append(' ').append(v.album);
    return b.toString();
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
}
