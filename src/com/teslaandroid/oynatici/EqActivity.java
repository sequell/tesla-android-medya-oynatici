package com.teslaandroid.oynatici;

import android.app.Activity;
import android.media.AudioManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListPopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/**
 * The equalizer screen, the same for music and video: on/off, a ready-made
 * setting (Pop, Rock...) or "Özel" from a drop-down list, Bass and Tiz, and
 * the bands as upright sliders with 0 in the middle. Changes are heard at
 * once wherever something plays. Off, nothing but the switch can be changed.
 */
public class EqActivity extends Activity {
  private Ekolayzir eq;      // this screen's own: the settings are shared with every player's
  private TextView power, reset, presetButton;
  private Surgu bassBar, trebleBar;
  private TextView bassValue, trebleValue;
  private final List<Surgu> bandBars = new ArrayList<>();
  private final List<TextView> bandValues = new ArrayList<>();
  private ListPopupWindow presetList;

  @Override protected void onCreate(Bundle saved) {
    super.onCreate(saved);
    getWindow().setStatusBarColor(Ui.SURFACE);
    getWindow().setNavigationBarColor(Ui.BG);
    // An equalizer on a session of its own, only to know the device's bands and
    // ready-made settings; what is set here goes to the music's and the video's too.
    int session = getSystemService(AudioManager.class).generateAudioSessionId();
    eq = session > 0 ? new Ekolayzir(this, session) : null;

    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setBackgroundColor(Ui.BG);

    LinearLayout top = new LinearLayout(this);
    top.setGravity(Gravity.CENTER_VERTICAL);
    top.setBackgroundColor(Ui.SURFACE);
    int p = Ui.dp(this, 12);
    top.setPadding(p, p, p, p);
    TextView back = Ui.text(this, "‹", 34, Ui.TEXT, true);
    back.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 22), 0);
    back.setOnClickListener(v -> finish());
    top.addView(back);
    top.addView(Ui.text(this, Dil.t("Ekolayzır"), 20, Ui.TEXT, true), new LinearLayout.LayoutParams(0, -2, 1));
    reset = big(Dil.t("Sıfırla"), v -> {
      eq.reset();
      fill();
    });
    LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-2, -2);
    rp.setMargins(0, 0, Ui.dp(this, 10), 0);
    top.addView(reset, rp);
    power = big("", v -> {
      eq.setOn(!eq.on());
      fill();
    });
    top.addView(power);
    root.addView(top);

    if (eq == null || !eq.available()) {
      TextView none = Ui.text(this, Dil.t("Bu cihaz ekolayzırı desteklemiyor."), 17, Ui.SUBTEXT, false);
      none.setGravity(Gravity.CENTER);
      none.setPadding(0, Ui.dp(this, 40), 0, 0);
      root.addView(none);
      power.setVisibility(View.GONE);
      reset.setVisibility(View.GONE);
      setContentView(root);
      return;
    }

    // The ready-made setting and the tone.
    LinearLayout tone = new LinearLayout(this);
    tone.setOrientation(LinearLayout.VERTICAL);
    tone.addView(heading(Dil.t("Hazır ayar")));
    presetButton = big("", v -> openPresets());
    presetButton.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
    tone.addView(presetButton, new LinearLayout.LayoutParams(-1, -2));
    tone.addView(heading(Dil.t("Ton")));
    bassValue = Ui.text(this, "", 15, Ui.SUBTEXT, true);
    bassBar = new Surgu(this, false);
    bassBar.setRange(-Ekolayzir.TONE_MAX, Ekolayzir.TONE_MAX, 100);
    bassBar.setListener(v -> {
      eq.setBass(v);
      fill();
    });
    tone.addView(line(Dil.t("Bass"), bassBar, bassValue));
    trebleValue = Ui.text(this, "", 15, Ui.SUBTEXT, true);
    trebleBar = new Surgu(this, false);
    trebleBar.setRange(-Ekolayzir.TONE_MAX, Ekolayzir.TONE_MAX, 100);
    trebleBar.setListener(v -> {
      eq.setTreble(v);
      fill();
    });
    tone.addView(line(Dil.t("Tiz"), trebleBar, trebleValue));

    // The bands side by side, each upright: up is more, down is less, 0 in the middle.
    LinearLayout bandsBox = new LinearLayout(this);
    bandsBox.setOrientation(LinearLayout.VERTICAL);
    bandsBox.addView(heading(Dil.t("Bantlar  ·  elle oynatınca \"Özel\" olur")));
    LinearLayout bands = new LinearLayout(this);
    for (int b = 0; b < eq.bands; b++) {
      final int band = b;
      LinearLayout col = new LinearLayout(this);
      col.setOrientation(LinearLayout.VERTICAL);
      col.setGravity(Gravity.CENTER_HORIZONTAL);
      TextView value = Ui.text(this, "", 14, Ui.SUBTEXT, true);
      value.setGravity(Gravity.CENTER);
      col.addView(value, new LinearLayout.LayoutParams(-1, -2));
      Surgu bar = new Surgu(this, true);
      bar.setRange(eq.min, eq.max, 100);
      bar.setListener(v -> {
        eq.setBand(band, v);
        fill();
      });
      col.addView(bar, new LinearLayout.LayoutParams(-1, 0, 1));
      TextView name = Ui.text(this, eq.bandName(b), 14, Ui.TEXT, true);
      name.setGravity(Gravity.CENTER);
      name.setSingleLine(true);
      col.addView(name, new LinearLayout.LayoutParams(-1, -2));
      bandBars.add(bar);
      bandValues.add(value);
      bands.addView(col, new LinearLayout.LayoutParams(0, -1, 1));
    }

    // Wide (the car's window): the tone on the left, the bands filling the right.
    // Tall: one under the other, scrolling.
    android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
    int m = Ui.dp(this, 16);
    if (dm.widthPixels > dm.heightPixels * 1.2f) {
      LinearLayout body = new LinearLayout(this);
      body.setPadding(m, Ui.dp(this, 4), m, m);
      body.addView(tone, new LinearLayout.LayoutParams(0, -2, 2));
      bandsBox.addView(bands, new LinearLayout.LayoutParams(-1, 0, 1));
      LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(0, -1, 3);
      bp.setMargins(Ui.dp(this, 28), 0, 0, 0);
      body.addView(bandsBox, bp);
      root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
    } else {
      ScrollView scroll = new ScrollView(this);
      LinearLayout list = new LinearLayout(this);
      list.setOrientation(LinearLayout.VERTICAL);
      list.setPadding(m, m, m, m);
      list.addView(tone);
      bandsBox.addView(bands, new LinearLayout.LayoutParams(-1, Ui.dp(this, 300)));
      list.addView(bandsBox);
      scroll.addView(list);
      root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    }
    setContentView(root);
    fill();
  }

  @Override protected void onStop() {
    super.onStop();
    // Left for another app or the home screen (not back to the video): the video pauses.
    if (!isFinishing() && !isChangingConfigurations()) PlayerActivity.eqLeftElsewhere();
  }

  @Override protected void onDestroy() {
    if (presetList != null) presetList.dismiss();
    if (eq != null) eq.release();
    super.onDestroy();
  }

  /** The ready-made settings and "Özel" as a list under the button. */
  private void openPresets() {
    if (!eq.on()) return;
    String[] names = eq.presets();
    final String[] items = new String[names.length + 1];
    System.arraycopy(names, 0, items, 0, names.length);
    items[names.length] = Dil.t("✎  Özel");
    final int current = eq.preset() == Ekolayzir.CUSTOM ? names.length : eq.preset();
    presetList = new ListPopupWindow(this);
    presetList.setAnchorView(presetButton);
    presetList.setModal(true);
    android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
    bg.setColor(Ui.CARD);
    bg.setCornerRadius(Ui.dp(this, 14) * Ui.CORNER);
    presetList.setBackgroundDrawable(bg);
    presetList.setAdapter(new BaseAdapter() {
      @Override public int getCount() { return items.length; }
      @Override public Object getItem(int i) { return items[i]; }
      @Override public long getItemId(int i) { return i; }
      @Override public View getView(int i, View old, ViewGroup parent) {
        TextView t = old instanceof TextView ? (TextView) old : Ui.text(EqActivity.this, "", 18, Ui.TEXT, true);
        t.setText((i == current ? "✓  " : "     ") + items[i]);
        t.setTextColor(i == current ? Ui.ACCENT : Ui.TEXT);
        t.setPadding(Ui.dp(EqActivity.this, 18), Ui.dp(EqActivity.this, 14),
            Ui.dp(EqActivity.this, 18), Ui.dp(EqActivity.this, 14));
        return t;
      }
    });
    presetList.setOnItemClickListener((parent, view, i, id) -> {
      eq.setPreset(i < names.length ? i : Ekolayzir.CUSTOM);
      presetList.dismiss();
      fill();
    });
    presetList.show();
    if (presetList.getListView() != null) presetList.getListView().setSelection(current);
  }

  /** Every control from the settings. */
  private void fill() {
    boolean on = eq.on();
    power.setText(on ? Dil.t("●  Açık") : Dil.t("○  Kapalı"));
    Ui.rounded(power, on ? Ui.ACCENT_DIM : Ui.CARD, 22);
    int p = eq.preset();
    String[] names = eq.presets();
    presetButton.setText((p >= 0 && p < names.length ? names[p] : Dil.t("✎  Özel")) + "   ▾");
    bassBar.setValue(eq.bass());
    bassValue.setText(db(eq.bass()));
    trebleBar.setValue(eq.treble());
    trebleValue.setText(db(eq.treble()));
    short[] levels = eq.base();
    for (int b = 0; b < bandBars.size(); b++) {
      bandBars.get(b).setValue(levels[b]);
      bandValues.get(b).setText(db(levels[b]));
    }
    // Off: nothing to choose or move until it is switched on.
    presetButton.setEnabled(on);
    presetButton.setAlpha(on ? 1f : 0.35f);
    reset.setEnabled(on);
    reset.setAlpha(on ? 1f : 0.35f);
    bassBar.setEnabled(on);
    trebleBar.setEnabled(on);
    for (Surgu s : bandBars) s.setEnabled(on);
    float a = on ? 1f : 0.35f;
    bassValue.setAlpha(a);
    trebleValue.setAlpha(a);
    for (TextView t : bandValues) t.setAlpha(a);
    if (!on && presetList != null) presetList.dismiss();
  }

  private static String db(int mB) {
    String v = new java.math.BigDecimal(mB / 100.0).setScale(1, java.math.RoundingMode.HALF_UP)
        .stripTrailingZeros().toPlainString().replace('.', ',');
    return (mB > 0 ? "+" : "") + v + " dB";
  }

  private LinearLayout line(String label, Surgu bar, TextView value) {
    LinearLayout l = new LinearLayout(this);
    l.setGravity(Gravity.CENTER_VERTICAL);
    TextView name = Ui.text(this, label, 16, Ui.TEXT, true);
    l.addView(name, new LinearLayout.LayoutParams(Ui.dp(this, 56), -2));
    l.addView(bar, new LinearLayout.LayoutParams(0, Ui.dp(this, 52), 1));
    value.setGravity(Gravity.END);
    l.addView(value, new LinearLayout.LayoutParams(Ui.dp(this, 76), -2));
    return l;
  }

  private TextView heading(String s) {
    TextView t = Ui.text(this, s, 15, Ui.SUBTEXT, true);
    t.setPadding(Ui.dp(this, 4), Ui.dp(this, 12), 0, Ui.dp(this, 6));
    return t;
  }

  private TextView big(String label, View.OnClickListener click) {
    TextView t = Ui.text(this, label, 16, Ui.TEXT, true);
    t.setGravity(Gravity.CENTER);
    t.setSingleLine(true);
    t.setEllipsize(android.text.TextUtils.TruncateAt.END);
    t.setPadding(Ui.dp(this, 18), Ui.dp(this, 14), Ui.dp(this, 18), Ui.dp(this, 14));
    Ui.rounded(t, Ui.CARD, 18);
    t.setOnClickListener(click);
    return t;
  }
}
