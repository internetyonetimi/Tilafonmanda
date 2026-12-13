package com.idris.kumanda;

import android.app.AlertDialog;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;

/** Uygulamaya gömülü hazır kumanda kütüphanesi (Flipper-IRDB'den dönüştürüldü). */
final class Library {

    interface Pick { void on(String brand, String model, String type, JSONArray keys); }

    static final String[] PREFERRED_TEST = {"Güç", "Aç", "Kapat"};

    static String read(MainActivity a, String path) throws Exception {
        InputStream in = a.getAssets().open(path);
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return new String(bo.toByteArray(), "UTF-8");
    }

    static void open(final MainActivity a, final Pick cb) {
        final JSONArray idx;
        try { idx = new JSONArray(read(a, "lib/index.json")); } catch (Exception e) { a.toast("Kütüphane açılamadı"); return; }
        String[] items = new String[idx.length()];
        for (int i = 0; i < items.length; i++) {
            JSONObject o = idx.optJSONObject(i);
            items[i] = Base.typeIcon(o.optString("i")) + "  " + o.optString("n") + "   ·  " + o.optInt("brands") + " marka";
        }
        new AlertDialog.Builder(a)
                .setTitle("Cihaz türü")
                .setItems(items, (d, w) -> loadCategory(a, idx.optJSONObject(w), cb))
                .setNegativeButton("Vazgeç", null)
                .show();
    }

    static void loadCategory(final MainActivity a, final JSONObject meta, final Pick cb) {
        a.toast("Yükleniyor…");
        new Thread(() -> {
            try {
                final JSONObject cat = new JSONObject(read(a, "lib/" + meta.optString("f")));
                a.runOnUiThread(() -> brands(a, cat, meta.optString("i"), cb));
            } catch (Exception e) {
                a.runOnUiThread(() -> a.toast("Kategori okunamadı"));
            }
        }).start();
    }

    static void brands(final MainActivity a, final JSONObject cat, final String type, final Pick cb) {
        final JSONArray b = cat.optJSONArray("b");
        final ArrayList<String> names = new ArrayList<>();
        final HashMap<String, Integer> pos = new HashMap<>();
        for (int i = 0; i < b.length(); i++) {
            JSONObject o = b.optJSONObject(i);
            int m = o.optJSONArray("m").length();
            String s = o.optString("n") + (m > 1 ? "   (" + m + " model)" : "");
            names.add(s);
            pos.put(s, i);
        }
        LinearLayout box = a.vbox();
        box.setPadding(a.dp(16), a.dp(4), a.dp(16), 0);
        final EditText search = new EditText(a);
        search.setHint("🔍 Marka ara (ör. Samsung, Vestel)");
        search.setSingleLine();
        box.addView(search);
        final ListView lv = new ListView(a);
        final ArrayAdapter<String> ad = new ArrayAdapter<>(a, android.R.layout.simple_list_item_1, new ArrayList<>(names));
        lv.setAdapter(ad);
        box.addView(lv, new LinearLayout.LayoutParams(-1, a.dp(380)));
        AlertDialog.Builder bld = new AlertDialog.Builder(a)
                .setTitle(cat.optString("n") + " — marka seç")
                .setView(box)
                .setNegativeButton("Vazgeç", null);
        // Yan markalar listede olmayabilir; aynı kodu kullanan ana aileyi bulmaya yönlendir.
        if ("tv".equals(type)) bld.setNeutralButton("Markam yok", (d, w) -> Family.open(a, cb));
        final AlertDialog dlg = bld.show();
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
            public void onTextChanged(CharSequence s, int st, int b2, int c) { }
            public void afterTextChanged(Editable e) {
                String q = e.toString().trim().toLowerCase(new Locale("tr"));
                ad.clear();
                for (String n : names) if (n.toLowerCase(new Locale("tr")).contains(q)) ad.add(n);
                ad.notifyDataSetChanged();
            }
        });
        lv.setOnItemClickListener((p, v, i, id) -> {
            JSONObject brand = b.optJSONObject(pos.get(ad.getItem(i)));
            models(a, brand, type, cb, dlg);
        });
    }

    static void models(final MainActivity a, final JSONObject brand, final String type, final Pick cb, final AlertDialog parent) {
        final JSONArray m = brand.optJSONArray("m");
        final String bn = brand.optString("n");
        if (m.length() == 1) {
            parent.dismiss();
            JSONObject mo = m.optJSONObject(0);
            cb.on(bn, mo.optString("n"), type, mo.optJSONArray("k"));
            return;
        }
        final AlertDialog[] self = new AlertDialog[1];
        ListView lv = new ListView(a);
        lv.setAdapter(new BaseAdapter() {
            public int getCount() { return m.length(); }
            public Object getItem(int i) { return m.optJSONObject(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View cv, ViewGroup g) {
                final JSONObject mo = m.optJSONObject(i);
                LinearLayout row = a.hbox();
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(a.dp(18), a.dp(10), a.dp(12), a.dp(10));
                LinearLayout col = a.vbox();
                TextView t = a.text(mo.optString("n"), 16, Base.TXT);
                t.setTypeface(Typeface.DEFAULT_BOLD);
                col.addView(t);
                JSONArray k = mo.optJSONArray("k");
                col.addView(a.text(k.length() + " düğme · " + preview(k), 12, Base.SUB));
                row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
                Button test = a.button("⏻ Dene", Base.KEY_HI, v -> {
                    JSONArray kk = mo.optJSONArray("k");
                    int ti = testIndex(kk);
                    JSONObject code = MainActivity.keyFromLib(kk.optJSONArray(ti));
                    if (a.transmit(code, v))
                        a.toast("\"" + code.optString("label") + "\" gönderildi. Tepki verdiyse satıra dokun.");
                });
                test.setFocusable(false);
                row.addView(test, new LinearLayout.LayoutParams(a.dp(92), a.dp(42)));
                return row;
            }
        });
        lv.setOnItemClickListener((p, v, i, id) -> {
            JSONObject mo = m.optJSONObject(i);
            self[0].dismiss();
            parent.dismiss();
            cb.on(bn, mo.optString("n"), type, mo.optJSONArray("k"));
        });
        self[0] = new AlertDialog.Builder(a)
                .setTitle(bn + " — modeli seç\n\"Dene\" ile cihazın tepki verdiği modeli bul")
                .setView(lv)
                .setNegativeButton("Geri", null)
                .show();
    }

    static int testIndex(JSONArray k) {
        for (String p : PREFERRED_TEST)
            for (int i = 0; i < k.length(); i++)
                if (p.equals(k.optJSONArray(i).optString(0))) return i;
        return 0;
    }

    static String preview(JSONArray k) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < k.length() && i < 4; i++) {
            if (i > 0) sb.append(", ");
            sb.append(k.optJSONArray(i).optString(0));
        }
        if (k.length() > 4) sb.append("…");
        return sb.toString();
    }
}
