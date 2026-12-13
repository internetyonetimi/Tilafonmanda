package com.idris.kumanda;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Locale;

/** Bilinmeyen cihazlar için kod tarayıcı ekranı. Bulunan kodlar o anki kumandaya eklenir. */
final class Scanner {

    static final String[] LABELS = {"Güç", "Ses +", "Ses −", "Kanal +", "Kanal −", "Sessiz", "Fan +", "Fan −",
            "Sıcaklık +", "Sıcaklık −", "Mod", "Oto", "Gece", "Zamanlayıcı", "Işık", "Salınım",
            "Yukarı", "Aşağı", "Sol", "Sağ", "OK", "Menü", "Geri", "Kaynak", "Diğer…"};
    static final int[] SPEEDS = {300, 500, 700, 1000, 1500, 2500};

    final MainActivity a;
    final SharedPreferences prefs;
    final Handler h = new Handler(Looper.getMainLooper());

    int proto, addr, cmd, startV, endV, speedIdx;
    boolean scanAddr, autoNext, running;
    JSONObject last;
    final ArrayList<JSONObject> history = new ArrayList<>();

    TextView nextText, lastText;
    LinearLayout historyBox;
    EditText addrEt, cmdEt, startEt, endEt;
    Button runBtn, modeBtn;
    CheckBox autoNextCb;

    Scanner(MainActivity a, SharedPreferences prefs) {
        this.a = a;
        this.prefs = prefs;
        proto = clampProto(prefs.getInt("proto", 0));
        addr = prefs.getInt("addr", 0);
        cmd = prefs.getInt("cmd", 0);
        scanAddr = prefs.getBoolean("scanAddr", false);
        startV = prefs.getInt("start", 0);
        endV = prefs.getInt("end", scanAddr ? IrCodec.maxAddr(proto) : IrCodec.maxCmd(proto));
        speedIdx = Base.clamp(prefs.getInt("speed", 2), 0, SPEEDS.length - 1);
        autoNext = prefs.getBoolean("autoNext", true);
    }

    static int clampProto(int p) { return p < 0 || p >= IrCodec.SCAN_PROTOS ? 0 : p; }

    View build() {
        ScrollView sv = new ScrollView(a);
        sv.setBackgroundColor(Base.BG);
        LinearLayout root = a.vbox();
        root.setPadding(a.dp(14), a.dp(8), a.dp(14), a.dp(40));
        sv.addView(root);

        TextView info = a.text("Bulduğun kodlar \"" + a.curName() + "\" kumandasına eklenecek.", 13, Base.SUB);
        root.addView(info, a.lp(-1, -2, 4, 4, 4, 0));

        // --- Hızlı adaylar
        LinearLayout c2 = a.card(root, "Hızlı adaylar (Shark, NEC adres 00)");
        for (int i = 0; i < IrCodec.QUICK_CMDS.length; i += 2) {
            LinearLayout row = a.hbox();
            for (int j = i; j < i + 2 && j < IrCodec.QUICK_CMDS.length; j++) {
                final int k = j;
                row.addView(a.button(IrCodec.QUICK_NAMES[k], Base.FIELD,
                        v -> send(Base.code(0, 0, IrCodec.QUICK_CMDS[k]))), a.weight());
            }
            c2.addView(row, a.lp(-1, a.dp(46), 0, 6, 0, 0));
        }

        // --- Tarayıcı
        LinearLayout c3 = a.card(root, "Kod tarayıcı");
        c3.addView(a.text("Telefonun üst kenarını cihaza doğrult ve Otomatik tara'ya bas. Cihaz bip çalar ya da "
                + "ekranı değişirse hemen Durdur'a bas, ◀ ile birkaç adım geri gelip Gönder ile tek tek dene.", 13, Base.SUB));

        c3.addView(a.text("Protokol", 12, Base.SUB), a.lp(-1, -2, 0, 12, 0, 3));
        Spinner protoSp = new Spinner(a);
        ArrayAdapter<String> ad = new ArrayAdapter<>(a, android.R.layout.simple_spinner_item, IrCodec.PROTO_NAMES);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        protoSp.setAdapter(ad);
        protoSp.setSelection(proto);
        protoSp.setBackground(a.round(Base.FIELD, 10));
        protoSp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (pos == proto) return;
                stop();
                proto = pos;
                addr = Math.min(addr, IrCodec.maxAddr(proto));
                cmd = Math.min(cmd, IrCodec.maxCmd(proto));
                startV = 0;
                endV = scanAddr ? IrCodec.maxAddr(proto) : IrCodec.maxCmd(proto);
                updateFields();
            }
            public void onNothingSelected(AdapterView<?> p) { }
        });
        c3.addView(protoSp, a.lp(-1, a.dp(46), 0, 0, 0, 0));

        LinearLayout f1 = a.hbox();
        addrEt = a.hexField();
        cmdEt = a.hexField();
        f1.addView(a.labeled("Adres (hex)", addrEt), a.weight());
        f1.addView(a.labeled("Komut (hex)", cmdEt), a.weight());
        c3.addView(f1, a.lp(-1, -2, 0, 10, 0, 0));

        LinearLayout f2 = a.hbox();
        modeBtn = a.button("", Base.FIELD, v -> toggleMode());
        startEt = a.hexField();
        endEt = a.hexField();
        f2.addView(a.labeled("Taranan", modeBtn), a.weight());
        f2.addView(a.labeled("Başlangıç", startEt), a.weight());
        f2.addView(a.labeled("Bitiş", endEt), a.weight());
        c3.addView(f2, a.lp(-1, -2, 0, 10, 0, 0));

        Spinner speedSp = new Spinner(a);
        String[] sp = new String[SPEEDS.length];
        for (int i = 0; i < sp.length; i++) sp[i] = SPEEDS[i] + " ms";
        ArrayAdapter<String> ad2 = new ArrayAdapter<>(a, android.R.layout.simple_spinner_item, sp);
        ad2.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        speedSp.setAdapter(ad2);
        speedSp.setSelection(speedIdx);
        speedSp.setBackground(a.round(Base.FIELD, 10));
        speedSp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { speedIdx = pos; }
            public void onNothingSelected(AdapterView<?> p) { }
        });
        c3.addView(a.labeled("Kodlar arası bekleme", speedSp), a.lp(-1, -2, 0, 10, 0, 0));

        autoNextCb = new CheckBox(a);
        autoNextCb.setText("Komutlar bitince sonraki adrese geç");
        autoNextCb.setTextColor(Base.TXT);
        autoNextCb.setChecked(autoNext);
        autoNextCb.setOnCheckedChangeListener((v, c) -> autoNext = c);
        c3.addView(autoNextCb, a.lp(-1, -2, 0, 6, 0, 0));

        c3.addView(a.text("Sıradaki kod", 12, Base.SUB), a.lp(-1, -2, 0, 10, 0, 3));
        nextText = a.text("", 21, Base.TXT);
        nextText.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        nextText.setGravity(Gravity.CENTER);
        nextText.setBackground(a.round(Base.FIELD, 12));
        nextText.setPadding(a.dp(8), a.dp(14), a.dp(8), a.dp(14));
        c3.addView(nextText);

        LinearLayout nav = a.hbox();
        nav.addView(a.button("◀ Geri", Base.FIELD, v -> { stop(); readFields(); advance(-1); }), a.weight());
        nav.addView(a.button("Gönder", Base.ACCENT, v -> { stop(); readFields(); send(Base.code(proto, addr, cmd)); }), a.weight());
        nav.addView(a.button("İleri ▶", Base.FIELD, v -> { stop(); readFields(); advance(1); }), a.weight());
        c3.addView(nav, a.lp(-1, a.dp(50), 0, 10, 0, 0));

        runBtn = a.button("", Base.ACCENT, v -> { if (running) stop(); else start(); });
        runBtn.setTextSize(17);
        c3.addView(runBtn, a.lp(-1, a.dp(56), 0, 10, 0, 0));

        lastText = a.text("Son gönderilen: —", 14, Base.SUB);
        c3.addView(lastText, a.lp(-1, -2, 0, 12, 0, 0));

        Button saveBtn = a.button("✓ Cihaz tepki verdi → kodu kaydet", Base.GREEN, v -> saveLastDialog());
        saveBtn.setTextSize(16);
        c3.addView(saveBtn, a.lp(-1, a.dp(56), 0, 8, 0, 0));

        Button famBtn = a.button("🔎 Bu kod hangi aileden?", Base.KEY_HI, v -> {
            stop();
            if (last == null) { a.toast("Önce bir kod gönder"); return; }
            org.json.JSONArray one = new org.json.JSONArray();
            one.put(last);
            Family.identify(a, one, "Bulunan kod");
        });
        c3.addView(famBtn, a.lp(-1, a.dp(48), 0, 8, 0, 0));

        LinearLayout c4 = a.card(root, "Son gönderilenler (dokun = tekrar gönder)");
        historyBox = a.vbox();
        c4.addView(historyBox);

        updateFields();
        updateRunBtn();
        updateModeBtn();
        refreshHistory();
        return sv;
    }

    // ---------------------------------------------------------------- tarama

    final Runnable tick = new Runnable() {
        public void run() {
            if (!running) return;
            send(Base.code(proto, addr, cmd));
            if (!advance(1)) {
                stop();
                a.toast("Tarama aralığı bitti");
                return;
            }
            h.postDelayed(this, SPEEDS[speedIdx]);
        }
    };

    void start() {
        readFields();
        running = true;
        updateRunBtn();
        h.post(tick);
    }

    void stop() {
        if (!running) return;
        running = false;
        h.removeCallbacks(tick);
        updateRunBtn();
        save();
    }

    boolean advance(int dir) {
        int maxA = IrCodec.maxAddr(proto);
        if (scanAddr) {
            int n = addr + dir;
            if (n < startV || n > endV) { updateFields(); return false; }
            addr = n;
        } else {
            int n = cmd + dir;
            if (n > endV) {
                if (autoNext && addr < maxA) { addr++; n = startV; }
                else { updateFields(); return false; }
            } else if (n < startV) {
                if (autoNext && addr > 0) { addr--; n = endV; }
                else { updateFields(); return false; }
            }
            cmd = n;
        }
        updateFields();
        return true;
    }

    void toggleMode() {
        stop();
        readFields();
        scanAddr = !scanAddr;
        startV = 0;
        endV = scanAddr ? IrCodec.maxAddr(proto) : IrCodec.maxCmd(proto);
        updateFields();
        updateModeBtn();
    }

    void readFields() {
        int maxA = IrCodec.maxAddr(proto), maxC = IrCodec.maxCmd(proto);
        addr = Base.clamp(Base.hex(addrEt, addr), 0, maxA);
        cmd = Base.clamp(Base.hex(cmdEt, cmd), 0, maxC);
        int maxS = scanAddr ? maxA : maxC;
        startV = Base.clamp(Base.hex(startEt, startV), 0, maxS);
        endV = Base.clamp(Base.hex(endEt, endV), startV, maxS);
    }

    void updateFields() {
        boolean wide = IrCodec.maxAddr(proto) > 255;
        addrEt.setText(String.format(Locale.US, wide ? "%04X" : "%02X", addr));
        cmdEt.setText(String.format(Locale.US, "%02X", cmd));
        String f = (scanAddr && wide) ? "%04X" : "%02X";
        startEt.setText(String.format(Locale.US, f, startV));
        endEt.setText(String.format(Locale.US, f, endV));
        nextText.setText(Base.describe(Base.code(proto, addr, cmd)));
        autoNextCb.setVisibility(scanAddr ? View.GONE : View.VISIBLE);
    }

    void updateRunBtn() {
        runBtn.setText(running ? "⏸  Durdur" : "▶  Otomatik tara");
        runBtn.setBackground(a.round(running ? Base.RED : Base.ACCENT, 14));
    }

    void updateModeBtn() { modeBtn.setText(scanAddr ? "Adres" : "Komut"); }

    void send(JSONObject c) {
        if (!a.transmit(c, null)) return;
        last = c;
        lastText.setText("Son gönderilen: " + Base.describe(c));
        lastText.setTextColor(Base.TXT);
        history.add(0, c);
        while (history.size() > 10) history.remove(history.size() - 1);
        refreshHistory();
    }

    void refreshHistory() {
        historyBox.removeAllViews();
        if (history.isEmpty()) historyBox.addView(a.text("—", 14, Base.SUB));
        for (final JSONObject c : history) {
            TextView t = a.text(Base.describe(c), 15, Base.TXT);
            t.setTypeface(Typeface.MONOSPACE);
            t.setPadding(a.dp(10), a.dp(10), a.dp(10), a.dp(10));
            t.setBackground(a.round(Base.FIELD, 8));
            t.setOnClickListener(v -> { stop(); send(c); });
            historyBox.addView(t, a.lp(-1, -2, 0, 6, 0, 0));
        }
    }

    void saveLastDialog() {
        stop();
        if (last == null) { a.toast("Önce bir kod gönder"); return; }
        final JSONObject c = last;
        new AlertDialog.Builder(a)
                .setTitle("Bu kod ne yaptı?\n" + Base.describe(c))
                .setItems(LABELS, (d, w) -> {
                    if (w == LABELS.length - 1) a.askName("Düğme adı", "", n -> a.addButton(c, n));
                    else a.addButton(c, LABELS[w]);
                })
                .setNegativeButton("Vazgeç", null)
                .show();
    }

    void save() {
        prefs.edit().putInt("proto", proto).putInt("addr", addr).putInt("cmd", cmd)
                .putBoolean("scanAddr", scanAddr).putInt("start", startV).putInt("end", endV)
                .putInt("speed", speedIdx).putBoolean("autoNext", autoNext).apply();
    }
}
