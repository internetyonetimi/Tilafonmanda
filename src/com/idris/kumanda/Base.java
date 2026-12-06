package com.idris.kumanda;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;

/** Ortak görünüm yardımcıları ve IR sinyal çözümü. */
public abstract class Base extends Activity {

    static final int BG = 0xFF0E1116, BAR = 0xFF151A21, CARD = 0xFF1B222B, KEY = 0xFF262F3A, KEY_HI = 0xFF33404E,
            FIELD = 0xFF252E38, ACCENT = 0xFF3D8BFF, GREEN = 0xFF23A866, RED = 0xFFE5484D, ORANGE = 0xFFF5A524,
            TXT = 0xFFEDF1F5, SUB = 0xFF8B98A5, LINE = 0xFF2C3540;

    static final String[] TYPES = {"tv", "ac", "fan", "air", "audio", "proj", "box", "heat", "light", "other"};
    static final String[] TYPE_NAMES = {"Televizyon", "Klima", "Vantilatör", "Hava temizleyici", "Ses sistemi",
            "Projeksiyon", "Uydu / TV kutusu", "Isıtıcı", "Aydınlatma", "Diğer"};
    static final String[] TYPE_ICONS = {"📺", "❄️", "🌀", "🍃", "🔊", "📽️", "📡", "🔥", "💡", "🎛️"};

    static String typeIcon(String t) {
        for (int i = 0; i < TYPES.length; i++) if (TYPES[i].equals(t)) return TYPE_ICONS[i];
        return TYPE_ICONS[TYPE_ICONS.length - 1];
    }

    static int typeIndex(String t) {
        for (int i = 0; i < TYPES.length; i++) if (TYPES[i].equals(t)) return i;
        return TYPES.length - 1;
    }

    // ---------------------------------------------------------------- sinyal

    static IrCodec.Signal signal(JSONObject c) throws Exception {
        String p = c.getString("p");
        if (p.equals("PRONTO")) return IrCodec.pronto(c.getString("raw"));
        if (p.equals("RAW")) {
            JSONArray d = c.getJSONArray("d");
            int[] pat = new int[d.length()];
            for (int i = 0; i < pat.length; i++) pat[i] = Math.max(1, d.getInt(i));
            return new IrCodec.Signal(c.optInt("f", 38000), pat);
        }
        int pi = IrCodec.protoIndex(p);
        if (pi < 0) throw new Exception("Bilinmeyen protokol: " + p);
        return IrCodec.encode(pi, c.getInt("a"), c.getInt("c"));
    }

    static JSONObject code(int p, int a, int c) {
        JSONObject o = new JSONObject();
        try { o.put("p", IrCodec.PROTOS[p]); o.put("a", a); o.put("c", c); } catch (Exception ignored) { }
        return o;
    }

    static String describe(JSONObject c) {
        String p = c.optString("p");
        if (p.equals("PRONTO")) return "Pronto (ham kod)";
        if (p.equals("RAW")) return "Ham sinyal " + (c.optInt("f", 38000) / 1000) + " kHz";
        int pi = IrCodec.protoIndex(p);
        int a = c.optInt("a"), k = c.optInt("c");
        String af = pi >= 0 && IrCodec.maxAddr(pi) > 255 || a > 255 ? "%04X" : "%02X";
        String kf = k > 255 ? "%04X" : "%02X";
        return String.format(Locale.US, "%s  A:" + af + "  K:" + kf, p, a, k & 0xFFFF);
    }

    // ---------------------------------------------------------------- görünüm

    int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    GradientDrawable round(int color, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(r));
        return g;
    }

    GradientDrawable outline(int fill, int stroke, float r) {
        GradientDrawable g = round(fill, r);
        g.setStroke(dp(1.5f), stroke, dp(5), dp(4));
        return g;
    }

    GradientDrawable oval(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        return g;
    }

    LinearLayout vbox() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    LinearLayout hbox() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        return l;
    }

    LinearLayout card(LinearLayout root, String title) {
        LinearLayout c = vbox();
        c.setBackground(round(CARD, 18));
        c.setPadding(dp(14), dp(14), dp(14), dp(14));
        if (title != null) {
            TextView t = text(title, 16, TXT);
            t.setTypeface(Typeface.DEFAULT_BOLD);
            c.addView(t, lp(-1, -2, 0, 0, 0, 8));
        }
        root.addView(c, lp(-1, -2, 0, 12, 0, 0));
        return c;
    }

    TextView text(String s, float sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    Button button(String s, int color, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(14);
        b.setBackground(round(color, 14));
        b.setStateListAnimator(null);
        b.setPadding(dp(6), 0, dp(6), 0);
        b.setOnClickListener(l);
        return b;
    }

    EditText hexField() {
        EditText e = new EditText(this);
        e.setSingleLine();
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setTextColor(TXT);
        e.setTypeface(Typeface.MONOSPACE);
        e.setGravity(Gravity.CENTER);
        e.setBackground(round(FIELD, 10));
        e.setPadding(dp(8), dp(10), dp(8), dp(10));
        return e;
    }

    LinearLayout labeled(String label, View v) {
        LinearLayout l = vbox();
        l.addView(text(label, 12, SUB), lp(-1, -2, 0, 0, 0, 3));
        l.addView(v, lp(-1, dp(46), 0, 0, 0, 0));
        return l;
    }

    LinearLayout.LayoutParams weight() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1f);
        p.setMargins(dp(4), 0, dp(4), 0);
        return p;
    }

    LinearLayout.LayoutParams lp(int w, int hgt, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, hgt);
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    interface NameCb { void on(String n); }

    void askName(String title, String def, final NameCb cb) {
        final EditText et = new EditText(this);
        et.setText(def);
        et.setSingleLine();
        et.setSelectAllOnFocus(true);
        LinearLayout box = vbox();
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(et);
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(box)
                .setPositiveButton("Tamam", (d, w) -> {
                    String n = et.getText().toString().trim();
                    if (!n.isEmpty()) cb.on(n);
                })
                .setNegativeButton("Vazgeç", null)
                .show();
    }

    static int hex(EditText et, int def) {
        try {
            String s = et.getText().toString().trim().toLowerCase(Locale.US).replace("0x", "");
            return s.isEmpty() ? def : Integer.parseInt(s, 16);
        } catch (Exception e) { return def; }
    }
}
