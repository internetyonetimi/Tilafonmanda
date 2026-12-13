package com.idris.kumanda;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.hardware.ConsumerIrManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Base {

    static final Locale TR = new Locale("tr");

    ConsumerIrManager ir;
    SharedPreferences prefs;
    JSONArray devices = new JSONArray();
    int cur = 0;
    boolean editMode = false;
    Scanner scanner;
    final Handler h = new Handler(Looper.getMainLooper());
    final ExecutorService tx = Executors.newSingleThreadExecutor();

    LinearLayout mainRoot, chipRow, body;
    HorizontalScrollView chipScroll;
    TextView titleTv, subTv, irDot, editBtn;

    // ================================================================ yaşam döngüsü

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(BAR);
        getWindow().setNavigationBarColor(BG);
        ir = (ConsumerIrManager) getSystemService(CONSUMER_IR_SERVICE);
        prefs = getSharedPreferences("kumanda", MODE_PRIVATE);
        load();
        buildMain();
        showRemote();
        handleIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        handleIntent(i);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (scanner != null) { scanner.stop(); scanner.save(); }
    }

    @Override
    public void onBackPressed() {
        if (scanner != null) { closeScanner(); return; }
        if (editMode) { setEdit(false); return; }
        super.onBackPressed();
    }

    // ================================================================ veri

    void load() {
        String s = prefs.getString("devices", null);
        try { if (s != null) devices = new JSONArray(s); } catch (Exception e) { devices = new JSONArray(); }
        if (devices.length() == 0) devices.put(newDevice("Shark HP150", "air"));
        cur = clamp(prefs.getInt("cur", 0), 0, devices.length() - 1);
    }

    void persist() {
        prefs.edit().putString("devices", devices.toString()).putInt("cur", cur).apply();
    }

    static JSONObject newDevice(String name, String type) {
        JSONObject d = new JSONObject();
        try { d.put("name", name); d.put("type", type); d.put("k", new JSONArray()); } catch (Exception ignored) { }
        return d;
    }

    JSONObject dev() { return devices.optJSONObject(cur); }

    JSONArray keys() {
        JSONArray k = dev().optJSONArray("k");
        if (k == null) { k = new JSONArray(); try { dev().put("k", k); } catch (Exception ignored) { } }
        return k;
    }

    String curName() { return dev().optString("name", "Kumanda"); }

    static JSONObject keyFromLib(JSONArray e) {
        JSONObject o = new JSONObject();
        try {
            o.put("label", e.getString(0));
            o.put("p", e.getString(1));
            if ("RAW".equals(e.getString(1))) { o.put("f", e.getInt(2)); o.put("d", e.getJSONArray(3)); }
            else { o.put("a", e.getLong(2)); o.put("c", e.getInt(3)); }
        } catch (Exception ignored) { }
        return o;
    }

    void addButton(JSONObject c, String label) {
        try {
            JSONObject o = new JSONObject(c.toString());
            o.put("label", label);
            keys().put(o);
            persist();
            toast("\"" + label + "\" → " + curName());
            if (scanner == null) refresh();
        } catch (Exception e) { toast("Kaydedilemedi"); }
    }

    // ================================================================ gönderme

    /** Kodu gönderir; kaynak görünüm verilirse titreşim ve ışık geri bildirimi verir. */
    boolean transmit(JSONObject c, View src) {
        final IrCodec.Signal s;
        try { s = signal(c); } catch (Exception e) { toast("Kod hatalı: " + e.getMessage()); return false; }
        if (ir == null || !ir.hasIrEmitter()) { toast("Bu telefonda IR verici yok"); return false; }
        tx.execute(() -> { try { ir.transmit(s.freq, s.pattern); } catch (Exception ignored) { } });
        if (src != null) src.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY,
                HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING);
        flashDot();
        return true;
    }

    void flashDot() {
        if (irDot == null) return;
        irDot.setBackground(oval(RED));
        h.removeCallbacks(dotOff);
        h.postDelayed(dotOff, 140);
    }

    final Runnable dotOff = () -> { if (irDot != null) irDot.setBackground(oval(0xFF3A1F22)); };

    // ================================================================ ana ekran

    void buildMain() {
        mainRoot = vbox();
        mainRoot.setBackgroundColor(BG);

        // üst çubuk
        LinearLayout bar = hbox();
        bar.setBackgroundColor(BAR);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(16), dp(12), dp(8), dp(6));
        LinearLayout tcol = vbox();
        titleTv = text("", 21, TXT);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        titleTv.setSingleLine();
        tcol.addView(titleTv);
        LinearLayout subRow = hbox();
        subRow.setGravity(Gravity.CENTER_VERTICAL);
        irDot = new TextView(this);
        irDot.setBackground(oval(0xFF3A1F22));
        subRow.addView(irDot, lp(dp(8), dp(8), 0, 0, 6, 0));
        subTv = text("", 12, SUB);
        subRow.addView(subTv);
        tcol.addView(subRow, lp(-2, -2, 0, 2, 0, 0));
        bar.addView(tcol, new LinearLayout.LayoutParams(0, -2, 1f));
        editBtn = barBtn("✎", v -> setEdit(!editMode));
        bar.addView(editBtn, lp(-2, dp(40), 0, 0, 6, 0));
        bar.addView(barBtn("⋮", v -> deviceMenu()), lp(dp(44), dp(40), 0, 0, 0, 0));
        mainRoot.addView(bar);

        // cihaz sekmeleri
        chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chipScroll.setBackgroundColor(BAR);
        chipRow = hbox();
        chipRow.setPadding(dp(12), dp(4), dp(12), dp(12));
        chipScroll.addView(chipRow);
        mainRoot.addView(chipScroll);

        // gövde (sağa/sola kaydırınca cihaz değişir)
        final GestureDetector gd = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                if (e1 == null || editMode) return false;
                float dx = e2.getX() - e1.getX(), dy = e2.getY() - e1.getY();
                if (Math.abs(dx) > dp(90) && Math.abs(dx) > Math.abs(dy) * 1.6f && Math.abs(vx) > dp(300)) {
                    select(cur + (dx < 0 ? 1 : -1));
                    return true;
                }
                return false;
            }
        });
        ScrollView sv = new ScrollView(this) {
            @Override
            public boolean dispatchTouchEvent(MotionEvent ev) {
                gd.onTouchEvent(ev);
                return super.dispatchTouchEvent(ev);
            }
        };
        sv.setFillViewport(true);
        body = vbox();
        body.setPadding(dp(16), dp(8), dp(16), dp(40));
        sv.addView(body);
        mainRoot.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
    }

    TextView barBtn(String s, View.OnClickListener l) {
        TextView t = text(s, 18, TXT);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(14), 0, dp(14), 0);
        t.setBackground(round(KEY, 12));
        t.setOnClickListener(l);
        return t;
    }

    void showRemote() {
        scanner = null;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(mainRoot);
        refresh();
    }

    void select(int i) {
        if (devices.length() == 0) return;
        int n = (i + devices.length()) % devices.length();
        if (n == cur) return;
        cur = n;
        persist();
        refresh();
    }

    void setEdit(boolean on) {
        editMode = on;
        refresh();
    }

    void refresh() {
        JSONObject d = dev();
        titleTv.setText(typeIcon(d.optString("type")) + "  " + curName());
        boolean hasIr = ir != null && ir.hasIrEmitter();
        subTv.setText(keys().length() + " düğme  ·  " + (hasIr ? "IR hazır" : "IR verici yok")
                + (devices.length() > 1 ? "  ·  ⇆ kaydırarak geç" : ""));
        editBtn.setText(editMode ? "✓ Bitti" : "✎");
        editBtn.setBackground(round(editMode ? ACCENT : KEY, 12));

        chipRow.removeAllViews();
        for (int i = 0; i < devices.length(); i++) {
            final int idx = i;
            JSONObject o = devices.optJSONObject(i);
            TextView c = chip(typeIcon(o.optString("type")) + " " + o.optString("name"), i == cur);
            c.setOnClickListener(v -> select(idx));
            c.setOnLongClickListener(v -> { select(idx); deviceMenu(); return true; });
            chipRow.addView(c, lp(-2, dp(38), 0, 0, 8, 0));
        }
        TextView add = chip("＋ Kumanda ekle", false);
        add.setTextColor(ACCENT);
        add.setOnClickListener(v -> addDeviceDialog());
        chipRow.addView(add, lp(-2, dp(38), 0, 0, 0, 0));
        final View sel = chipRow.getChildAt(cur);
        chipScroll.post(() -> {
            if (sel != null) chipScroll.smoothScrollTo(Math.max(0, sel.getLeft() - dp(40)), 0);
        });

        body.removeAllViews();
        if (keys().length() == 0) emptyState();
        else if (editMode) buildEditGrid();
        else buildRemote();
    }

    TextView chip(String s, boolean selected) {
        TextView t = text(s, 14, selected ? 0xFFFFFFFF : TXT);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(14), 0, dp(14), 0);
        t.setSingleLine();
        if (selected) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setBackground(round(selected ? ACCENT : KEY, 19));
        return t;
    }

    // ================================================================ kumanda yerleşimi

    static String norm(String s) {
        return s.trim().toLowerCase(TR).replace('−', '-').replace("  ", " ");
    }

    int find(JSONArray k, boolean[] used, String... names) {
        for (String n : names)
            for (int i = 0; i < k.length(); i++)
                if (!used[i] && norm(k.optJSONObject(i).optString("label")).equals(n)) return i;
        return -1;
    }

    void buildRemote() {
        JSONArray k = keys();
        boolean[] used = new boolean[k.length()];

        // 1) Güç satırı
        int pw = find(k, used, "güç", "power", "aç/kapat", "on/off");
        if (pw >= 0) {
            used[pw] = true;
            int left = find(k, used, "sessiz", "mute");
            if (left >= 0) used[left] = true;
            int right = find(k, used, "kaynak", "source", "input", "oto", "auto", "mod", "mode");
            if (right >= 0) used[right] = true;
            LinearLayout row = hbox();
            row.setGravity(Gravity.CENTER);
            row.addView(left >= 0 ? roundKey(k, left, KEY, 58) : spacer(58), lp(dp(58), dp(58), 0, 0, 0, 0));
            row.addView(roundKey(k, pw, RED, 84), lp(dp(84), dp(84), 34, 0, 34, 0));
            row.addView(right >= 0 ? roundKey(k, right, KEY, 58) : spacer(58), lp(dp(58), dp(58), 0, 0, 0, 0));
            body.addView(row, lp(-1, -2, 0, 14, 0, 6));
            LinearLayout caps = hbox();
            caps.setGravity(Gravity.CENTER);
            caps.addView(caption(left >= 0 ? k.optJSONObject(left).optString("label") : ""), lp(dp(58), -2, 0, 0, 0, 0));
            caps.addView(caption(k.optJSONObject(pw).optString("label")), lp(dp(84), -2, 34, 0, 34, 0));
            caps.addView(caption(right >= 0 ? k.optJSONObject(right).optString("label") : ""), lp(dp(58), -2, 0, 0, 0, 0));
            body.addView(caps, lp(-1, -2, 0, 0, 0, 10));
        }

        // 2) "X +" / "X −" çiftleri → dikey rocker
        ArrayList<int[]> pairs = new ArrayList<>();
        for (int i = 0; i < k.length(); i++) {
            if (used[i]) continue;
            String n = norm(k.optJSONObject(i).optString("label"));
            if (!n.endsWith(" +")) continue;
            String base = n.substring(0, n.length() - 2);
            int j = find(k, used, base + " -");
            if (j >= 0 && j != i) { used[i] = true; used[j] = true; pairs.add(new int[]{i, j}); }
        }
        for (int s = 0; s < pairs.size(); s += 3) {
            LinearLayout row = hbox();
            row.setGravity(Gravity.CENTER);
            for (int t = s; t < s + 3 && t < pairs.size(); t++) {
                int[] p = pairs.get(t);
                String lbl = k.optJSONObject(p[0]).optString("label");
                row.addView(rocker(k, p[0], p[1], lbl.substring(0, lbl.length() - 2).trim()),
                        lp(dp(96), dp(176), 10, 0, 10, 0));
            }
            body.addView(row, lp(-1, -2, 0, 10, 0, 4));
        }

        // 3) Yön tuşları
        int up = find(k, used, "yukarı", "up"), dn = find(k, used, "aşağı", "down"),
                lf = find(k, used, "sol", "left"), rt = find(k, used, "sağ", "right");
        int cnt = (up >= 0 ? 1 : 0) + (dn >= 0 ? 1 : 0) + (lf >= 0 ? 1 : 0) + (rt >= 0 ? 1 : 0);
        if (cnt >= 3) {
            int ok = find(k, used, "ok", "tamam", "enter", "seç");
            for (int x : new int[]{up, dn, lf, rt, ok}) if (x >= 0) used[x] = true;
            body.addView(dpad(k, up, dn, lf, rt, ok), lp(-1, dp(232), 0, 14, 0, 6));
        }

        // 4) Rakamlar
        int[] dg = new int[10];
        int dcount = 0;
        for (int i = 0; i < 10; i++) { dg[i] = find(k, used, String.valueOf(i)); if (dg[i] >= 0) dcount++; }
        if (dcount >= 9) {
            int[] order = {1, 2, 3, 4, 5, 6, 7, 8, 9, -1, 0, -1};
            LinearLayout pad = vbox();
            LinearLayout row = null;
            for (int i = 0; i < order.length; i++) {
                if (i % 3 == 0) { row = hbox(); pad.addView(row, lp(-1, dp(56), 0, i == 0 ? 0 : 8, 0, 0)); }
                int ix = order[i] >= 0 ? dg[order[i]] : -1;
                if (ix >= 0) { used[ix] = true; row.addView(tile(k, ix, true), weight()); }
                else row.addView(spacer(0), weight());
            }
            body.addView(pad, lp(-1, -2, 0, 14, 0, 0));
        }

        // 5) Diğer düğmeler
        ArrayList<Integer> rest = new ArrayList<>();
        for (int i = 0; i < k.length(); i++) if (!used[i]) rest.add(i);
        if (!rest.isEmpty()) {
            LinearLayout grid = vbox();
            LinearLayout row = null;
            for (int r = 0; r < rest.size(); r++) {
                if (r % 3 == 0) { row = hbox(); grid.addView(row, lp(-1, dp(78), 0, r == 0 ? 0 : 8, 0, 0)); }
                row.addView(tile(k, rest.get(r), false), weight());
            }
            int pad = (3 - rest.size() % 3) % 3;
            for (int i = 0; i < pad; i++) row.addView(spacer(0), weight());
            body.addView(grid, lp(-1, -2, 0, 16, 0, 0));
        }
        TextView hint = text("Basılı tut: tekrar gönderir  ·  ✎ ile düzenle", 12, SUB);
        hint.setGravity(Gravity.CENTER);
        body.addView(hint, lp(-1, -2, 0, 18, 0, 0));
    }

    View spacer(int size) { return new View(this); }

    TextView caption(String s) {
        TextView t = text(s, 11, SUB);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine();
        return t;
    }

    static String icon(String label) {
        String n = norm(label);
        if (n.matches("güç|power|aç/kapat|on/off")) return "⏻";
        if (n.equals("aç") || n.equals("on")) return "⏽";
        if (n.equals("kapat") || n.equals("off")) return "⭘";
        if (n.contains("sessiz") || n.equals("mute")) return "🔇";
        if (n.startsWith("kaynak") || n.equals("source") || n.equals("input")) return "⇄";
        if (n.startsWith("menü") || n.equals("menu")) return "☰";
        if (n.startsWith("ana ekran") || n.equals("home")) return "⌂";
        if (n.equals("geri") || n.equals("back") || n.equals("return") || n.equals("çıkış") || n.equals("exit")) return "↩";
        if (n.startsWith("bilgi") || n.equals("info")) return "ⓘ";
        if (n.startsWith("oynat/") || n.contains("play_pause")) return "⏯";
        if (n.startsWith("oynat") || n.equals("play")) return "▶";
        if (n.startsWith("duraklat") || n.equals("pause")) return "⏸";
        if (n.startsWith("durdur") || n.equals("stop")) return "⏹";
        if (n.startsWith("geri sar")) return "⏪";
        if (n.startsWith("ileri sar")) return "⏩";
        if (n.startsWith("sonraki")) return "⏭";
        if (n.startsWith("önceki")) return "⏮";
        if (n.startsWith("kayıt")) return "⏺";
        if (n.startsWith("uyku") || n.startsWith("gece") || n.equals("sleep") || n.equals("night")) return "☾";
        if (n.startsWith("zamanlayıcı") || n.startsWith("süre") || n.equals("timer")) return "⏱";
        if (n.startsWith("oto") || n.equals("auto")) return "Ⓐ";
        if (n.startsWith("ışık") || n.startsWith("ekran ışığı") || n.startsWith("brightness")) return "☀";
        if (n.startsWith("mod")) return "◐";
        if (n.startsWith("salınım") || n.startsWith("swing")) return "↔";
        if (n.startsWith("soğutma") || n.startsWith("cool")) return "❄";
        if (n.startsWith("ısıtma") || n.startsWith("heat")) return "🔥";
        if (n.startsWith("nem")) return "💧";
        if (n.startsWith("fan") || n.startsWith("hız")) return "🌀";
        if (n.startsWith("ayar") || n.equals("settings")) return "⚙";
        if (n.startsWith("rehber") || n.equals("guide")) return "▤";
        if (n.startsWith("altyazı")) return "💬";
        if (n.startsWith("teletekst")) return "📰";
        if (n.contains("liste") || n.equals("list")) return "≣";
        if (n.startsWith("favori")) return "★";
        if (n.equals("netflix")) return "N";
        if (n.equals("youtube")) return "▶";
        if (n.equals("ok") || n.equals("tamam")) return "OK";
        if (n.equals("yukarı")) return "▲";
        if (n.equals("aşağı")) return "▼";
        if (n.equals("sol")) return "◀";
        if (n.equals("sağ")) return "▶";
        if (n.endsWith(" +")) return "＋";
        if (n.endsWith(" -")) return "－";
        if (n.matches("[0-9]")) return n;
        return "";
    }

    static int colorFor(String label) {
        String n = norm(label);
        if (n.equals("kırmızı") || n.equals("red")) return 0xFFB93A3E;
        if (n.equals("yeşil") || n.equals("green")) return 0xFF2E8B57;
        if (n.equals("sarı") || n.equals("yellow")) return 0xFFC99A1E;
        if (n.equals("mavi") || n.equals("blue")) return 0xFF2F6FD6;
        return KEY;
    }

    static boolean repeatable(String label) {
        String n = norm(label);
        return n.endsWith(" +") || n.endsWith(" -") || n.matches("yukarı|aşağı|sol|sağ|up|down|left|right");
    }

    /** Kare düğme: simge + yazı. */
    View tile(JSONArray k, int i, boolean digit) {
        JSONObject c = k.optJSONObject(i);
        String label = c.optString("label", "?");
        String ic = icon(label);
        LinearLayout t = vbox();
        t.setGravity(Gravity.CENTER);
        int col = colorFor(label);
        t.setBackground(round(col, 16));
        if (digit) {
            TextView d = text(label, 22, TXT);
            d.setGravity(Gravity.CENTER);
            t.addView(d);
        } else {
            if (!ic.isEmpty() && !ic.equals(label)) {
                TextView it = text(ic, 20, TXT);
                it.setGravity(Gravity.CENTER);
                t.addView(it);
            }
            TextView lt = text(label, ic.isEmpty() ? 15 : 12, ic.isEmpty() ? TXT : 0xFFC4CDD6);
            lt.setGravity(Gravity.CENTER);
            lt.setMaxLines(2);
            lt.setPadding(dp(4), 0, dp(4), 0);
            t.addView(lt);
        }
        press(t, c, col, 16, repeatable(label));
        return t;
    }

    View roundKey(JSONArray k, int i, int color, int size) {
        JSONObject c = k.optJSONObject(i);
        String label = c.optString("label");
        String ic = icon(label);
        TextView t = text(ic.isEmpty() ? label.substring(0, Math.min(3, label.length())) : ic,
                size > 70 ? 32 : 20, 0xFFFFFFFF);
        t.setGravity(Gravity.CENTER);
        t.setBackground(oval(color));
        t.setElevation(dp(3));
        press(t, c, color, -1, false);
        return t;
    }

    View rocker(JSONArray k, int plus, int minus, String name) {
        LinearLayout r = vbox();
        r.setBackground(round(KEY, 48));
        TextView p = text("＋", 24, TXT);
        p.setGravity(Gravity.CENTER);
        press(p, k.optJSONObject(plus), KEY, 48, true);
        TextView m = text("－", 24, TXT);
        m.setGravity(Gravity.CENTER);
        press(m, k.optJSONObject(minus), KEY, 48, true);
        TextView n = text(name, 12, SUB);
        n.setGravity(Gravity.CENTER);
        n.setSingleLine();
        r.addView(p, new LinearLayout.LayoutParams(-1, 0, 1f));
        r.addView(n, lp(-1, -2, 0, 0, 0, 0));
        r.addView(m, new LinearLayout.LayoutParams(-1, 0, 1f));
        return r;
    }

    View dpad(JSONArray k, int up, int dn, int lf, int rt, int ok) {
        FrameLayout outer = new FrameLayout(this);
        FrameLayout f = new FrameLayout(this);
        f.setBackground(oval(KEY));
        int S = dp(232), B = dp(70);
        outer.addView(f, new FrameLayout.LayoutParams(S, S, Gravity.CENTER));
        int[][] spots = {{up, Gravity.TOP | Gravity.CENTER_HORIZONTAL}, {dn, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL},
                {lf, Gravity.LEFT | Gravity.CENTER_VERTICAL}, {rt, Gravity.RIGHT | Gravity.CENTER_VERTICAL}};
        String[] arrows = {"▲", "▼", "◀", "▶"};
        for (int s = 0; s < 4; s++) {
            if (spots[s][0] < 0) continue;
            TextView a = text(arrows[s], 20, TXT);
            a.setGravity(Gravity.CENTER);
            press(a, k.optJSONObject(spots[s][0]), KEY, 35, true);
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(B, B, spots[s][1]);
            p.setMargins(dp(4), dp(4), dp(4), dp(4));
            f.addView(a, p);
        }
        if (ok >= 0) {
            TextView o = text("OK", 18, 0xFFFFFFFF);
            o.setTypeface(Typeface.DEFAULT_BOLD);
            o.setGravity(Gravity.CENTER);
            o.setBackground(oval(KEY_HI));
            press(o, k.optJSONObject(ok), KEY_HI, -1, false);
            f.addView(o, new FrameLayout.LayoutParams(dp(84), dp(84), Gravity.CENTER));
        }
        return outer;
    }

    /** Dokunma davranışı: kısa dokunuş = 1 kez gönder; basılı tutma = tekrarla; kaydırma = iptal. */
    void press(final View v, final JSONObject code, final int color, final float radius, final boolean repeat) {
        final float slop = dp(14);
        final float[] start = new float[2];
        final boolean[] state = new boolean[2]; // [0]=iptal, [1]=tekrar başladı
        final Runnable rep = new Runnable() {
            public void run() {
                state[1] = true;
                transmit(code, v);
                h.postDelayed(this, 170);
            }
        };
        v.setOnTouchListener((view, ev) -> {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    start[0] = ev.getRawX(); start[1] = ev.getRawY();
                    state[0] = false; state[1] = false;
                    pressedLook(v, color, radius, true);
                    if (repeat) h.postDelayed(rep, 420);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!state[0] && !state[1] && Math.hypot(ev.getRawX() - start[0], ev.getRawY() - start[1]) > slop) {
                        state[0] = true;
                        h.removeCallbacks(rep);
                        pressedLook(v, color, radius, false);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    h.removeCallbacks(rep);
                    pressedLook(v, color, radius, false);
                    if (!state[0] && !state[1]) transmit(code, v);
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    h.removeCallbacks(rep);
                    pressedLook(v, color, radius, false);
                    return true;
            }
            return false;
        });
    }

    void pressedLook(View v, int color, float radius, boolean down) {
        v.animate().scaleX(down ? 0.93f : 1f).scaleY(down ? 0.93f : 1f).setDuration(down ? 60 : 120).start();
        if (radius == 48) return; // rocker parçaları arka plansız
        int c = down ? lighten(color) : color;
        v.setBackground(radius < 0 ? oval(c) : round(c, radius));
    }

    static int lighten(int c) {
        int r = Math.min(255, ((c >> 16) & 0xFF) + 40), g = Math.min(255, ((c >> 8) & 0xFF) + 40),
                b = Math.min(255, (c & 0xFF) + 40);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    // ================================================================ düzenleme modu

    void buildEditGrid() {
        TextView info = text("Düzenlemek için bir düğmeye dokun. Sıra burada nasıl görünüyorsa kumandada da "
                + "o sırayla yerleşir (Güç, ± çiftleri ve yön tuşları kendi yerlerine geçer).", 13, SUB);
        body.addView(info, lp(-1, -2, 0, 6, 0, 10));
        final JSONArray k = keys();
        LinearLayout grid = vbox();
        LinearLayout row = null;
        int n = k.length() + 1;
        for (int i = 0; i < n; i++) {
            if (i % 3 == 0) { row = hbox(); grid.addView(row, lp(-1, dp(78), 0, i == 0 ? 0 : 8, 0, 0)); }
            final int idx = i;
            LinearLayout t = vbox();
            t.setGravity(Gravity.CENTER);
            if (i < k.length()) {
                JSONObject c = k.optJSONObject(i);
                t.setBackground(outline(KEY, SUB, 16));
                TextView num = text((i + 1) + ".", 11, SUB);
                num.setGravity(Gravity.CENTER);
                t.addView(num);
                TextView lt = text(c.optString("label"), 14, TXT);
                lt.setGravity(Gravity.CENTER);
                lt.setMaxLines(2);
                t.addView(lt);
                t.setOnClickListener(v -> buttonMenu(idx));
            } else {
                t.setBackground(outline(BG, ACCENT, 16));
                TextView lt = text("＋\nDüğme ekle", 14, ACCENT);
                lt.setGravity(Gravity.CENTER);
                t.addView(lt);
                t.setOnClickListener(v -> addButtonMenu());
            }
            row.addView(t, weight());
        }
        int pad = (3 - n % 3) % 3;
        for (int i = 0; i < pad; i++) row.addView(new View(this), weight());
        body.addView(grid);
    }

    void buttonMenu(final int i) {
        final JSONArray k = keys();
        final JSONObject c = k.optJSONObject(i);
        String[] items = {"▶  Test et (gönder)", "✎  Yeniden adlandır", "◀  Bir öne al", "▶  Bir sona al",
                "⇆  Başka kumandaya taşı", "⧉  Kopyala", "🗑  Sil"};
        new AlertDialog.Builder(this)
                .setTitle(c.optString("label") + "\n" + describe(c))
                .setItems(items, (d, w) -> {
                    switch (w) {
                        case 0: transmit(c, body); break;
                        case 1: askName("Yeni ad", c.optString("label"), n -> {
                            try { c.put("label", n); } catch (Exception ignored) { }
                            persist(); refresh();
                        }); break;
                        case 2: swap(k, i, i - 1); break;
                        case 3: swap(k, i, i + 1); break;
                        case 4: moveToDevice(i); break;
                        case 5: addButton(c, c.optString("label") + " 2"); break;
                        case 6:
                            new AlertDialog.Builder(this).setTitle("\"" + c.optString("label") + "\" silinsin mi?")
                                    .setPositiveButton("Sil", (d2, w2) -> { k.remove(i); persist(); refresh(); })
                                    .setNegativeButton("Vazgeç", null).show();
                            break;
                    }
                })
                .show();
    }

    void swap(JSONArray k, int i, int j) {
        if (j < 0 || j >= k.length()) return;
        try {
            Object a = k.get(i);
            k.put(i, k.get(j));
            k.put(j, a);
        } catch (Exception ignored) { }
        persist();
        refresh();
    }

    void moveToDevice(final int i) {
        if (devices.length() < 2) { toast("Önce başka bir kumanda ekle"); return; }
        final ArrayList<Integer> map = new ArrayList<>();
        ArrayList<String> names = new ArrayList<>();
        for (int d = 0; d < devices.length(); d++) {
            if (d == cur) continue;
            map.add(d);
            JSONObject o = devices.optJSONObject(d);
            names.add(typeIcon(o.optString("type")) + "  " + o.optString("name"));
        }
        new AlertDialog.Builder(this)
                .setTitle("Hangi kumandaya taşınsın?")
                .setItems(names.toArray(new String[0]), (dl, w) -> {
                    JSONObject target = devices.optJSONObject(map.get(w));
                    JSONArray tk = target.optJSONArray("k");
                    if (tk == null) { tk = new JSONArray(); try { target.put("k", tk); } catch (Exception ignored) { } }
                    tk.put(keys().optJSONObject(i));
                    keys().remove(i);
                    persist();
                    refresh();
                    toast("Taşındı → " + target.optString("name"));
                })
                .show();
    }

    void addButtonMenu() {
        String[] items = {"🔍  Kod tarayıcıyla bul", "📋  Pronto / ham kod yapıştır", "📚  Hazır kumandadan düğme al"};
        new AlertDialog.Builder(this)
                .setTitle("Düğme ekle → " + curName())
                .setItems(items, (d, w) -> {
                    if (w == 0) openScanner();
                    else if (w == 1) prontoDialog();
                    else Library.open(this, (brand, model, type, ks) -> pickKeys(ks));
                })
                .show();
    }

    void pickKeys(final JSONArray ks) {
        String[] names = new String[ks.length()];
        final boolean[] sel = new boolean[ks.length()];
        for (int i = 0; i < names.length; i++) names[i] = ks.optJSONArray(i).optString(0);
        new AlertDialog.Builder(this)
                .setTitle("Eklenecek düğmeleri seç")
                .setMultiChoiceItems(names, sel, (d, w, on) -> sel[w] = on)
                .setPositiveButton("Ekle", (d, w) -> {
                    int n = 0;
                    for (int i = 0; i < sel.length; i++) if (sel[i]) { keys().put(keyFromLib(ks.optJSONArray(i))); n++; }
                    persist(); refresh();
                    toast(n + " düğme eklendi");
                })
                .setNegativeButton("Vazgeç", null)
                .show();
    }

    void prontoDialog() {
        LinearLayout box = vbox();
        box.setPadding(dp(20), dp(8), dp(20), 0);
        final EditText name = new EditText(this);
        name.setHint("Düğme adı");
        final EditText raw = new EditText(this);
        raw.setHint("0000 006D 0022 0002 0157 00AC ...");
        raw.setMinLines(3);
        box.addView(name);
        box.addView(raw);
        new AlertDialog.Builder(this)
                .setTitle("Pronto Hex kodu ekle")
                .setView(box)
                .setPositiveButton("Ekle", (d, w) -> {
                    try {
                        IrCodec.pronto(raw.getText().toString());
                        JSONObject o = new JSONObject();
                        o.put("p", "PRONTO");
                        o.put("raw", raw.getText().toString().trim());
                        String n = name.getText().toString().trim();
                        addButton(o, n.isEmpty() ? "Pronto" : n);
                    } catch (Exception e) { toast("Geçersiz kod: " + e.getMessage()); }
                })
                .setNegativeButton("Vazgeç", null)
                .show();
    }

    // ================================================================ boş kumanda

    void emptyState() {
        LinearLayout c = card(body, "Bu kumandada henüz düğme yok");
        c.addView(text("Aşağıdaki yollardan biriyle doldurabilirsin:", 13, SUB), lp(-1, -2, 0, 0, 0, 6));
        String nm = curName().toLowerCase(TR);
        if (nm.contains("shark")) {
            c.addView(wide("⚡  Shark hava temizleyici kodlarını yükle", GREEN, v -> loadShark()), lp(-1, dp(52), 0, 6, 0, 0));
            c.addView(text("Güç, Fan ±, Oto, Işık, Süre ± ve Bilgi düğmeleri (NEC, adres 00).", 12, SUB), lp(-1, -2, 4, 4, 0, 4));
            c.addView(wide("📥  Eski Shark Kumanda uygulamasından al", KEY_HI, v -> migrateHelp()), lp(-1, dp(52), 0, 8, 0, 0));
        }
        c.addView(wide("📚  Hazır kumandalardan seç (≈1400 model)", ACCENT, v ->
                Library.open(this, (brand, model, type, ks) -> fillCurrent(ks))), lp(-1, dp(52), 0, 8, 0, 0));
        if ("tv".equals(dev().optString("type")))
            c.addView(wide("📺  TV markasından ailesini bul", KEY_HI, v ->
                    Family.open(this, (brand, model, type, ks) -> fillCurrent(ks))), lp(-1, dp(52), 0, 8, 0, 0));
        c.addView(wide("🔍  Kod tarayıcıyla bul", KEY_HI, v -> openScanner()), lp(-1, dp(52), 0, 8, 0, 0));
        c.addView(wide("📋  Yedek / dışa aktarılmış metni yapıştır", KEY_HI, v -> pasteDialog()), lp(-1, dp(52), 0, 8, 0, 0));
    }

    android.widget.Button wide(String s, int color, View.OnClickListener l) {
        android.widget.Button b = button(s, color, l);
        b.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
        b.setPadding(dp(16), 0, dp(12), 0);
        b.setTextSize(15);
        return b;
    }

    void loadShark() {
        String[] n = {"Güç", "Fan +", "Fan −", "Oto", "Işık", "Süre +", "Süre −", "Bilgi"};
        int[] c = {0xDD, 0xC0, 0x46, 0x03, 0xCC, 0x0C, 0x64, 0x33};
        for (int i = 0; i < n.length; i++) {
            JSONObject o = code(0, 0, c[i]);
            try { o.put("label", n[i]); } catch (Exception ignored) { }
            keys().put(o);
        }
        persist();
        refresh();
        toast("Yüklendi. Güç'e basıp dene.");
    }

    void fillCurrent(JSONArray ks) {
        for (int i = 0; i < ks.length(); i++) keys().put(keyFromLib(ks.optJSONArray(i)));
        persist();
        refresh();
    }

    void migrateHelp() {
        new AlertDialog.Builder(this)
                .setTitle("Eski uygulamadaki kodları taşı")
                .setMessage("1. Eski \"Shark Kumanda\" uygulamasını aç.\n"
                        + "2. Kumandam bölümündeki \"Dışa aktar\" düğmesine bas.\n"
                        + "3. Paylaşım listesinden \"Tilafonmanda\"yı seç.\n\n"
                        + "Düğmeler bu kumandaya eklenir. Sonra eski uygulamayı silebilirsin.\n\n"
                        + "Paylaşım listesinde çıkmazsa metni kopyalayıp buraya yapıştırabilirsin.")
                .setPositiveButton("Metni yapıştır", (d, w) -> pasteDialog())
                .setNegativeButton("Tamam", null)
                .show();
    }

    // ================================================================ kumanda yönetimi

    void addDeviceDialog() {
        String[] items = {"📚  Hazır kumandalardan seç (TV, klima, vantilatör…)",
                "📺  TV markamın ailesini bul (yan markalar, dene-bul)",
                "✏️  Boş kumanda oluştur (kod tarayıcıyla doldur)", "📋  Yedekten / paylaşılan metinden ekle"};
        new AlertDialog.Builder(this)
                .setTitle("Yeni kumanda")
                .setItems(items, (d, w) -> {
                    if (w == 0) Library.open(this, this::newFromLib);
                    else if (w == 1) Family.open(this, this::newFromLib);
                    else if (w == 2) chooseType(-1, t -> askName("Kumandanın adı", TYPE_NAMES[typeIndex(t)], n -> {
                        devices.put(newDevice(n, t));
                        cur = devices.length() - 1;
                        persist();
                        refresh();
                    }));
                    else pasteDialog();
                })
                .show();
    }

    /** Kütüphaneden (ya da marka ailesinden) seçilen modelle yeni kumanda oluşturur. */
    void newFromLib(String brand, String model, String type, JSONArray ks) {
        String def = brand.equalsIgnoreCase(model) || model.toLowerCase(TR).startsWith(brand.toLowerCase(TR))
                ? model : brand + " " + model;
        if (def.length() > 24) def = brand;
        askName("Kumandanın adı", def, n -> {
            JSONObject dv = newDevice(n, type);
            devices.put(dv);
            cur = devices.length() - 1;
            fillCurrent(ks);
            toast(n + " eklendi");
        });
    }

    interface TypeCb { void on(String t); }

    void chooseType(int sel, final TypeCb cb) {
        String[] items = new String[TYPES.length];
        for (int i = 0; i < items.length; i++) items[i] = TYPE_ICONS[i] + "  " + TYPE_NAMES[i];
        new AlertDialog.Builder(this)
                .setTitle("Cihaz türü")
                .setItems(items, (d, w) -> cb.on(TYPES[w]))
                .show();
    }

    void deviceMenu() {
        String[] items = {"＋  Yeni kumanda ekle", "🔍  Kod tarayıcı (bu kumandaya)", "✎  Düğmeleri düzenle",
                "Aa  Kumandayı yeniden adlandır", "🎛  Cihaz türünü / simgesini değiştir", "◀  Kumandayı sola taşı",
                "↗  Bu kumandayı paylaş", "💾  Tüm kumandaları yedekle", "📋  Yedekten / metinden geri yükle",
                "🔎  Bu kumanda hangi aileden?", "🗑  Bu kumandayı sil"};
        new AlertDialog.Builder(this)
                .setTitle(typeIcon(dev().optString("type")) + "  " + curName())
                .setItems(items, (d, w) -> {
                    switch (w) {
                        case 0: addDeviceDialog(); break;
                        case 1: openScanner(); break;
                        case 2: setEdit(true); break;
                        case 3: askName("Yeni ad", curName(), n -> {
                            try { dev().put("name", n); } catch (Exception ignored) { }
                            persist(); refresh();
                        }); break;
                        case 4: chooseType(typeIndex(dev().optString("type")), t -> {
                            try { dev().put("type", t); } catch (Exception ignored) { }
                            persist(); refresh();
                        }); break;
                        case 5:
                            if (cur > 0) {
                                try { Object a = devices.get(cur); devices.put(cur, devices.get(cur - 1)); devices.put(cur - 1, a); }
                                catch (Exception ignored) { }
                                cur--; persist(); refresh();
                            }
                            break;
                        case 6: share(wrap(dev()), curName() + " kumandası"); break;
                        case 7: share(wrapAll(), "Tüm kumandalar"); break;
                        case 8: pasteDialog(); break;
                        case 9: Family.identify(this, keys(), "\"" + curName() + "\""); break;
                        case 10: confirmDelete(); break;
                    }
                })
                .show();
    }

    void confirmDelete() {
        new AlertDialog.Builder(this)
                .setTitle("\"" + curName() + "\" silinsin mi?")
                .setMessage(keys().length() + " düğme de silinecek. Emin değilsen önce \"Bu kumandayı paylaş\" ile yedekle.")
                .setPositiveButton("Sil", (d, w) -> {
                    devices.remove(cur);
                    if (devices.length() == 0) devices.put(newDevice("Kumanda", "other"));
                    cur = clamp(cur - 1, 0, devices.length() - 1);
                    editMode = false;
                    persist();
                    refresh();
                })
                .setNegativeButton("Vazgeç", null)
                .show();
    }

    // ================================================================ içe / dışa aktarma

    String wrap(JSONObject d) {
        try {
            JSONObject o = new JSONObject();
            o.put("app", "Tilafonmanda");
            o.put("v", 2);
            o.put("devices", new JSONArray().put(d));
            return o.toString();
        } catch (Exception e) { return "{}"; }
    }

    String wrapAll() {
        try {
            JSONObject o = new JSONObject();
            o.put("app", "Tilafonmanda");
            o.put("v", 2);
            o.put("devices", devices);
            return o.toString();
        } catch (Exception e) { return "{}"; }
    }

    void share(String s, String title) {
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_SUBJECT, title);
        i.putExtra(Intent.EXTRA_TEXT, s);
        startActivity(Intent.createChooser(i, title));
    }

    void pasteDialog() {
        final EditText et = new EditText(this);
        et.setHint("Dışa aktarılmış metni yapıştır");
        et.setMinLines(4);
        LinearLayout box = vbox();
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(et);
        new AlertDialog.Builder(this)
                .setTitle("İçe aktar")
                .setView(box)
                .setPositiveButton("İçe aktar", (d, w) -> importText(et.getText().toString()))
                .setNegativeButton("Vazgeç", null)
                .show();
    }

    void handleIntent(Intent i) {
        if (i == null || !Intent.ACTION_SEND.equals(i.getAction())) return;
        String s = i.getStringExtra(Intent.EXTRA_TEXT);
        i.setAction(null);
        if (s != null) importText(s);
    }

    void importText(String raw) {
        String s = raw == null ? "" : raw.trim();
        int a = s.indexOf('['), o = s.indexOf('{');
        try {
            if (o >= 0 && (a < 0 || o < a)) {
                JSONObject obj = new JSONObject(s.substring(o, s.lastIndexOf('}') + 1));
                final JSONArray ds = obj.has("devices") ? obj.getJSONArray("devices")
                        : new JSONArray().put(obj);
                new AlertDialog.Builder(this)
                        .setTitle(ds.length() + " kumanda bulundu")
                        .setMessage("Mevcut kumandalarının yanına eklensin mi?")
                        .setPositiveButton("Ekle", (d, w) -> {
                            for (int x = 0; x < ds.length(); x++) devices.put(ds.optJSONObject(x));
                            cur = devices.length() - ds.length();
                            persist();
                            showRemote();
                            toast(ds.length() + " kumanda eklendi");
                        })
                        .setNegativeButton("Vazgeç", null)
                        .show();
            } else if (a >= 0) {
                final JSONArray btns = new JSONArray(s.substring(a, s.lastIndexOf(']') + 1));
                ArrayList<String> names = new ArrayList<>();
                for (int d = 0; d < devices.length(); d++) {
                    JSONObject dv = devices.optJSONObject(d);
                    names.add(typeIcon(dv.optString("type")) + "  " + dv.optString("name")
                            + "  (" + (dv.optJSONArray("k") == null ? 0 : dv.optJSONArray("k").length()) + " düğme)");
                }
                names.add("＋  Yeni kumanda olarak ekle");
                new AlertDialog.Builder(this)
                        .setTitle(btns.length() + " düğme bulundu — nereye eklensin?")
                        .setItems(names.toArray(new String[0]), (d, w) -> {
                            if (w == devices.length()) devices.put(newDevice("Shark HP150", "air"));
                            cur = w;
                            for (int x = 0; x < btns.length(); x++) keys().put(btns.optJSONObject(x));
                            persist();
                            showRemote();
                            toast(btns.length() + " düğme eklendi → " + curName());
                        })
                        .setNegativeButton("Vazgeç", null)
                        .show();
            } else toast("Metinde kod bulunamadı");
        } catch (Exception e) {
            toast("Metin okunamadı");
        }
    }

    // ================================================================ tarayıcı ekranı

    void openScanner() {
        editMode = false;
        scanner = new Scanner(this, prefs);
        LinearLayout root = vbox();
        root.setBackgroundColor(BG);
        LinearLayout bar = hbox();
        bar.setBackgroundColor(BAR);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(8), dp(10), dp(16), dp(10));
        bar.addView(barBtn("←", v -> closeScanner()), lp(dp(48), dp(40), 0, 0, 10, 0));
        TextView t = text("Kod tarayıcı", 20, TXT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        bar.addView(t);
        root.addView(bar);
        root.addView(scanner.build(), new LinearLayout.LayoutParams(-1, 0, 1f));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(root);
    }

    void closeScanner() {
        if (scanner != null) { scanner.stop(); scanner.save(); }
        showRemote();
    }
}
