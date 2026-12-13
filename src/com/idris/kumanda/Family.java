package com.idris.kumanda;

import android.app.AlertDialog;
import android.graphics.Typeface;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Locale;

/**
 * TV marka aileleri. Birçok yan marka (ör. bir alt marka) ana markanın kumanda kodlarını kullanır.
 * Aileler tools/families.py ile Flipper-IRDB'deki gerçek güç kodlarından çıkarılır
 * (assets/lib/tv_families.json). İki yol var:
 *  1. Marka eşleştirme: kullanıcı markayı yazar, aynı güç kodunu kullanan aile gösterilir.
 *  2. Dene-bul: marka listede yoksa her ailenin güç kodu sırayla gönderilir; TV kapanınca aile bulunur.
 * Telefonun IR'ı yalnızca gönderir, kumandayı ya da TV'nin çipini okuyamaz; aile bu yüzden sinyalden bulunur.
 */
final class Family {

    static final String PREF_ALIAS = "famAlias";
    static final Locale TR = new Locale("tr");

    static JSONArray load(MainActivity a) {
        try { return new JSONArray(Library.read(a, "lib/tv_families.json")); }
        catch (Exception e) { a.toast("Marka aileleri açılamadı"); return null; }
    }

    /** Karşılaştırma için: küçük harf, Türkçe harfler sadeleşir, harf ve rakam dışı atılır. */
    static String norm(String s) {
        String l = s.toLowerCase(TR);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < l.length(); i++) {
            char c = l.charAt(i);
            switch (c) {
                case 'ç': c = 'c'; break;
                case 'ğ': c = 'g'; break;
                case 'ı': c = 'i'; break;
                case 'ö': c = 'o'; break;
                case 'ş': c = 's'; break;
                case 'ü': c = 'u'; break;
                default: break;
            }
            if (Character.isLetterOrDigit(c)) sb.append(c);
        }
        return sb.toString();
    }

    // ================================================================ giriş

    static void open(final MainActivity a, final Library.Pick cb) {
        final JSONArray fams = load(a);
        if (fams == null) return;
        LinearLayout box = a.vbox();
        box.setPadding(a.dp(20), a.dp(8), a.dp(20), 0);
        box.addView(a.text("Televizyonun ya da kumandasının üstünde yazan markayı gir. Yan markalar çoğu zaman "
                + "büyük bir markanın kodunu kullanır; hangi aileden olduğunu söyleyip doğru kumandayı açarım.", 13, Base.SUB),
                a.lp(-1, -2, 0, 0, 0, 8));
        final EditText et = new EditText(a);
        et.setSingleLine();
        et.setHint("Marka (ör. Viore, Finlux, Bush)");
        box.addView(et);
        new AlertDialog.Builder(a)
                .setTitle("📺 TV markasının ailesini bul")
                .setView(box)
                .setPositiveButton("Bul", (d, w) -> {
                    String t = et.getText().toString().trim();
                    if (t.isEmpty()) sweep(a, fams, all(fams), "", cb);
                    else lookup(a, fams, t, cb);
                })
                .setNeutralButton("Markayı bilmiyorum", (d, w) -> sweep(a, fams, all(fams), et.getText().toString().trim(), cb))
                .setNegativeButton("Vazgeç", null)
                .show();
    }

    static int[] all(JSONArray fams) {
        int[] o = new int[fams.length()];
        for (int i = 0; i < o.length; i++) o[i] = i;
        return o;
    }

    // ================================================================ 1) marka eşleştirme

    static void lookup(final MainActivity a, final JSONArray fams, final String typed, final Library.Pick cb) {
        final String q = norm(typed);
        if (q.isEmpty()) { a.toast("Marka adı boş"); return; }
        ArrayList<Integer> hit = new ArrayList<>();
        // Daha önce dene-bul ile bulunan marka (bu telefonda kaydedildi).
        String saved = savedAlias(a, q);
        if (saved != null)
            for (int i = 0; i < fams.length(); i++)
                if (saved.equals(fams.optJSONObject(i).optString("n"))) hit.add(i);
        // Tam eşleşme, yoksa kısmi eşleşme (ör. "samsung smart tv").
        for (int pass = 0; pass < 2 && hit.isEmpty(); pass++) {
            for (int i = 0; i < fams.length(); i++) {
                JSONArray b = fams.optJSONObject(i).optJSONArray("b");
                for (int j = 0; j < b.length(); j++) {
                    String bn = norm(b.optString(j));
                    boolean ok = pass == 0 ? bn.equals(q)
                            : bn.length() >= 3 && q.length() >= 3 && (bn.contains(q) || q.contains(bn));
                    if (ok) { hit.add(i); break; }
                }
            }
        }
        if (hit.isEmpty()) {
            new AlertDialog.Builder(a)
                    .setTitle("\"" + typed + "\" listede yok")
                    .setMessage("Bu markanın hangi ailenin kodunu kullandığını bilmiyorum. Dene-bul ile bulalım: "
                            + "uygulama büyük ailelerin güç kodunu sırayla gönderir, televizyon kapandığında aile bulunur.")
                    .setPositiveButton("Dene-bul başlat", (d, w) -> sweep(a, fams, all(fams), typed, cb))
                    .setNegativeButton("Vazgeç", null)
                    .show();
            return;
        }
        if (hit.size() == 1) {
            int i = hit.get(0);
            showFamily(a, fams.optJSONObject(i), typed, intro(typed, fams.optJSONObject(i)), cb);
            return;
        }
        // Marka birden çok kod seti kullanıyor (ör. farklı yıllarda farklı üretici).
        final int[] sub = new int[hit.size()];
        String[] items = new String[hit.size()];
        for (int k = 0; k < sub.length; k++) {
            sub[k] = hit.get(k);
            JSONObject f = fams.optJSONObject(sub[k]);
            items[k] = f.optString("n") + " ailesi  ·  " + brandList(f.optJSONArray("b"), 4);
        }
        new AlertDialog.Builder(a)
                .setTitle("\"" + typed + "\" " + sub.length + " farklı kod seti kullanıyor")
                .setItems(items, (d, w) -> {
                    JSONObject f = fams.optJSONObject(sub[w]);
                    showFamily(a, f, typed, intro(typed, f), cb);
                })
                .setPositiveButton("Bunları dene-bul", (d, w) -> sweep(a, fams, sub, typed, cb))
                .setNegativeButton("Vazgeç", null)
                .show();
    }

    static String intro(String typed, JSONObject f) {
        String lead = f.optString("n");
        String leadBrand = f.optJSONArray("b").optString(0);
        if (norm(typed).equals(norm(leadBrand)))
            return lead + " ailesi. Aynı kumanda kodunu kullanan markalar:";
        return "\"" + typed + "\" aslında " + lead + " ailesinden. Aynı kumanda kodunu kullanan markalar:";
    }

    // ================================================================ aile kartı

    static void showFamily(final MainActivity a, final JSONObject f, final String typed, String intro, final Library.Pick cb) {
        LinearLayout box = a.vbox();
        box.setPadding(a.dp(20), a.dp(8), a.dp(20), 0);
        box.addView(a.text(intro, 14, Base.TXT), a.lp(-1, -2, 0, 0, 0, 6));
        TextView brands = a.text(brandList(f.optJSONArray("b"), 40), 15, Base.TXT);
        brands.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(brands, a.lp(-1, -2, 0, 0, 0, 8));
        final JSONObject code = MainActivity.keyFromLib(f.optJSONArray("p"));
        box.addView(a.text("Güç kodu: " + Base.describe(code) + "  ·  " + f.optJSONArray("m").length() + " model",
                12, Base.SUB), a.lp(-1, -2, 0, 0, 0, 4));
        final AlertDialog dlg = new AlertDialog.Builder(a)
                .setTitle("📺 " + f.optString("n") + " ailesi")
                .setView(box)
                .setPositiveButton("Kumandayı seç", null)
                .setNeutralButton("⏻ Güç'ü dene", null)
                .setNegativeButton("Kapat", null)
                .show();
        // Bu iki düğme pencereyi kapatmasın.
        dlg.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            if (a.transmit(code, v)) a.toast("Güç kodu gönderildi");
        });
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> chooseModel(a, f, typed, cb, dlg));
    }

    /** Ailedeki tüm modelleri tek liste yapıp kütüphanenin model seçme ekranında açar. */
    static void chooseModel(final MainActivity a, final JSONObject f, final String typed, final Library.Pick cb,
                            final AlertDialog parent) {
        a.toast("Yükleniyor…");
        new Thread(() -> {
            try {
                JSONArray idx = new JSONArray(Library.read(a, "lib/index.json"));
                String file = null;
                for (int i = 0; i < idx.length(); i++)
                    if ("tv".equals(idx.optJSONObject(i).optString("i"))) { file = idx.optJSONObject(i).optString("f"); break; }
                JSONObject cat = new JSONObject(Library.read(a, "lib/" + file));
                JSONArray catBrands = cat.optJSONArray("b");
                JSONArray mem = f.optJSONArray("m");
                ArrayList<JSONObject> list = new ArrayList<>();
                for (int i = 0; i < mem.length(); i++) {
                    String bn = mem.optJSONArray(i).optString(0), mn = mem.optJSONArray(i).optString(1);
                    for (int j = 0; j < catBrands.length(); j++) {
                        JSONObject b = catBrands.optJSONObject(j);
                        if (!bn.equals(b.optString("n"))) continue;
                        JSONArray ms = b.optJSONArray("m");
                        for (int k = 0; k < ms.length(); k++) {
                            JSONObject mo = ms.optJSONObject(k);
                            if (!mn.equals(mo.optString("n"))) continue;
                            String name = mn.toLowerCase(TR).startsWith(bn.toLowerCase(TR)) ? mn : bn + " " + mn;
                            JSONObject o = new JSONObject();
                            o.put("n", name);
                            o.put("k", mo.optJSONArray("k"));
                            list.add(o);
                        }
                    }
                }
                // En çok düğmesi olan kumanda en üstte.
                java.util.Collections.sort(list, (x, y) -> y.optJSONArray("k").length() - x.optJSONArray("k").length());
                final JSONArray models = new JSONArray();
                for (JSONObject o : list) models.put(o);
                final JSONObject brand = new JSONObject();
                brand.put("n", typed.isEmpty() ? f.optString("n") : typed);
                brand.put("m", models);
                a.runOnUiThread(() -> {
                    if (models.length() == 0) { a.toast("Bu ailenin modeli bulunamadı"); return; }
                    Library.models(a, brand, "tv", cb, parent);
                });
            } catch (Exception e) {
                a.runOnUiThread(() -> a.toast("Kumandalar okunamadı"));
            }
        }).start();
    }

    // ================================================================ 2) dene-bul

    static void sweep(final MainActivity a, final JSONArray fams, final int[] order, final String typed, final Library.Pick cb) {
        final int[] pos = {0};
        final boolean[] sent = {false};
        LinearLayout box = a.vbox();
        box.setPadding(a.dp(18), a.dp(8), a.dp(18), a.dp(4));
        box.addView(a.text("Televizyon açıkken telefonun üst kenarını ona doğrult ve ⏻ Gönder'e bas. "
                + "Televizyon kapanırsa \"✓ Kapandı\"ya, kapanmazsa \"Sonraki\"ye bas; Sonraki bir sonraki aileyi hemen gönderir.",
                13, Base.SUB), a.lp(-1, -2, 0, 0, 0, 10));
        final TextView step = a.text("", 13, Base.SUB);
        box.addView(step);
        final TextView name = a.text("", 21, Base.TXT);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(name, a.lp(-1, -2, 0, 2, 0, 2));
        final TextView members = a.text("", 13, Base.SUB);
        box.addView(members, a.lp(-1, -2, 0, 0, 0, 10));

        final Runnable show = () -> {
            JSONObject f = fams.optJSONObject(order[pos[0]]);
            step.setText((pos[0] + 1) + " / " + order.length);
            name.setText(f.optString("n") + " ailesi");
            members.setText(brandList(f.optJSONArray("b"), 6));
        };
        final Runnable send = () -> {
            JSONObject f = fams.optJSONObject(order[pos[0]]);
            if (a.transmit(MainActivity.keyFromLib(f.optJSONArray("p")), name)) sent[0] = true;
        };

        LinearLayout nav = a.hbox();
        nav.addView(a.button("◀", Base.FIELD, v -> {
            if (pos[0] > 0) { pos[0]--; sent[0] = false; show.run(); }
        }), a.weight());
        Button go = a.button("⏻ Gönder", Base.ACCENT, v -> send.run());
        nav.addView(go, a.weight());
        nav.addView(a.button("Sonraki ▶", Base.FIELD, v -> {
            if (pos[0] >= order.length - 1) {
                a.toast("Liste bitti. Bulunamadıysa Kod tarayıcıyı dene.");
                return;
            }
            pos[0]++;
            show.run();
            send.run();
        }), a.weight());
        box.addView(nav, a.lp(-1, a.dp(50), 0, 0, 0, 0));

        final Button ok = a.button("✓ Kapandı", Base.GREEN, null);
        ok.setTextSize(16);
        ok.setGravity(Gravity.CENTER);
        box.addView(ok, a.lp(-1, a.dp(54), 4, 10, 4, 0));

        show.run();
        final AlertDialog dlg = new AlertDialog.Builder(a)
                .setTitle("🔎 Dene-bul")
                .setView(box)
                .setNegativeButton("Vazgeç", null)
                .show();
        ok.setOnClickListener(v -> {
            if (!sent[0]) { a.toast("Önce ⏻ Gönder'e bas"); return; }
            dlg.dismiss();
            JSONObject f = fams.optJSONObject(order[pos[0]]);
            if (!typed.isEmpty()) saveAlias(a, norm(typed), f.optString("n"));
            String who = typed.isEmpty() ? "Televizyonun" : "\"" + typed + "\"";
            showFamily(a, f, typed, "Bulundu! " + who + " aslında " + f.optString("n")
                    + " ailesinden. Televizyonu aynı güç koduyla tekrar açabilirsin. Aynı kodu kullanan markalar:", cb);
        });
    }

    // ================================================================ 3) bulunan kodu ailelerle karşılaştır

    /**
     * Protokol + cihaz adresi + komut üçlüsünü, gönderilen bitlere göre tek biçime çevirir.
     * NEC ve NECext aynı bitleri farklı yazabildiği için ikisi de 16-bit adres / 16-bit komut olarak yazılır.
     * Ham (RAW) ve Pronto kodlar karşılaştırılamaz: null döner.
     */
    static String[] canon(JSONObject c) {
        String p = c.optString("p");
        if ("SIRC".equals(p)) p = "SIRC12";
        int pi = IrCodec.protoIndex(p);
        if (pi < 0) return null;
        long a = c.optLong("a");
        int k = c.optInt("c");
        String addr, cmd;
        switch (pi) {
            case 0: // NEC: adres ve komut tersleriyle gider
                addr = "NEC:" + ((a & 0xFF) | ((~a & 0xFF) << 8));
                cmd = String.valueOf((k & 0xFF) | ((~k & 0xFF) << 8));
                break;
            case 1: { // NECext: 16-bit adres; komut 16-bit verilmişse olduğu gibi
                int hi = k > 0xFF ? (k >> 8) & 0xFF : (~k) & 0xFF;
                addr = "NEC:" + (a & 0xFFFF);
                cmd = String.valueOf((k & 0xFF) | (hi << 8));
                break;
            }
            case 2:
                addr = "Samsung32:" + (a & 0xFF);
                cmd = String.valueOf(k & 0xFF);
                break;
            case 3: case 4: case 5:
                addr = p + ":" + a;
                cmd = String.valueOf(k & 0x7F);
                break;
            case 6:
                addr = "RC5:" + (a & 0x1F);
                cmd = String.valueOf(k & 0x7F);
                break;
            default:
                addr = p + ":" + a;
                cmd = String.valueOf(k);
        }
        return new String[]{addr, addr + "/" + cmd};
    }

    static String[] canonLib(JSONArray e) {
        if (e == null || "RAW".equals(e.optString(1))) return null;
        return canon(MainActivity.keyFromLib(e));
    }

    /**
     * Verilen kodları (ör. kod tarayıcıyla bulunan ya da isimsiz bir kumandanın düğmeleri) tüm hazır
     * kumandalarla karşılaştırır. Aynı protokol, adres ve komutu gönderen düğmeleri sayar; TV'lerde
     * eşleşen modeli ailesine bağlar. Komut eşleşmesi yoksa yalnızca aynı protokol ve adresi kullanan
     * TV ailelerini "kesin değil" diye gösterir.
     */
    static void identify(final MainActivity a, final JSONArray codes, final String what) {
        final java.util.LinkedHashSet<String> want = new java.util.LinkedHashSet<>();
        final java.util.HashSet<String> addrs = new java.util.HashSet<>();
        int raw = 0;
        for (int i = 0; i < codes.length(); i++) {
            String[] k = canon(codes.optJSONObject(i));
            if (k == null) { raw++; continue; }
            addrs.add(k[0]);
            want.add(k[1]);
        }
        final int rawCount = raw;
        if (want.isEmpty()) {
            new AlertDialog.Builder(a)
                    .setTitle("Karşılaştırılamadı")
                    .setMessage("Bu kodlar ham sinyal ya da Pronto. Protokolü çözülmüş kod olmadan aile karşılaştırması yapılamıyor.")
                    .setPositiveButton("Tamam", null)
                    .show();
            return;
        }
        a.toast("Kütüphaneyle karşılaştırılıyor…");
        new Thread(() -> {
            try {
                JSONArray fams = new JSONArray(Library.read(a, "lib/tv_families.json"));
                java.util.HashMap<String, Integer> famOf = new java.util.HashMap<>();
                for (int i = 0; i < fams.length(); i++) {
                    JSONArray m = fams.optJSONObject(i).optJSONArray("m");
                    for (int j = 0; j < m.length(); j++)
                        famOf.put(m.optJSONArray(j).optString(0) + "\n" + m.optJSONArray(j).optString(1), i);
                }
                // grup adı -> {en iyi eşleşen düğme sayısı, aile no (TV değilse -1)}
                final java.util.LinkedHashMap<String, int[]> best = new java.util.LinkedHashMap<>();
                final java.util.HashMap<String, String> example = new java.util.HashMap<>();
                JSONArray idx = new JSONArray(Library.read(a, "lib/index.json"));
                for (int ci = 0; ci < idx.length(); ci++) {
                    JSONObject meta = idx.optJSONObject(ci);
                    boolean tv = "tv".equals(meta.optString("i"));
                    JSONArray bs = new JSONObject(Library.read(a, "lib/" + meta.optString("f"))).optJSONArray("b");
                    for (int bi = 0; bi < bs.length(); bi++) {
                        JSONObject b = bs.optJSONObject(bi);
                        JSONArray ms = b.optJSONArray("m");
                        for (int mi = 0; mi < ms.length(); mi++) {
                            JSONObject mo = ms.optJSONObject(mi);
                            JSONArray ks = mo.optJSONArray("k");
                            java.util.HashSet<String> got = new java.util.HashSet<>();
                            for (int ki = 0; ki < ks.length(); ki++) {
                                String[] k = canonLib(ks.optJSONArray(ki));
                                if (k != null && want.contains(k[1])) got.add(k[1]);
                            }
                            if (got.isEmpty()) continue;
                            Integer fi = tv ? famOf.get(b.optString("n") + "\n" + mo.optString("n")) : null;
                            String group = fi != null ? "📺 " + fams.optJSONObject(fi).optString("n") + " ailesi"
                                    : Base.typeIcon(meta.optString("i")) + " " + meta.optString("n") + " · " + b.optString("n");
                            int[] cur = best.get(group);
                            if (cur == null || got.size() > cur[0]) {
                                best.put(group, new int[]{got.size(), fi != null ? fi : -1});
                                example.put(group, mo.optString("n"));
                            }
                        }
                    }
                }
                // Komut eşleşmesi yoksa: aynı protokol + adres kullanan TV aileleri (kesin değil).
                final ArrayList<Integer> near = new ArrayList<>();
                for (int i = 0; i < fams.length(); i++) {
                    String[] k = canonLib(fams.optJSONObject(i).optJSONArray("p"));
                    if (k != null && addrs.contains(k[0])) near.add(i);
                }
                a.runOnUiThread(() -> showMatches(a, fams, want.size(), rawCount, best, example, near, what));
            } catch (Exception e) {
                a.runOnUiThread(() -> a.toast("Karşılaştırma yapılamadı"));
            }
        }).start();
    }

    static void showMatches(final MainActivity a, final JSONArray fams, final int total, int raw,
                            java.util.LinkedHashMap<String, int[]> best, java.util.HashMap<String, String> example,
                            ArrayList<Integer> near, String what) {
        String note = raw > 0 ? "\n(" + raw + " ham sinyal karşılaştırılamadı.)" : "";
        if (best.isEmpty()) {
            if (near.isEmpty()) {
                new AlertDialog.Builder(a)
                        .setTitle("Bilinen bir aile bulunamadı")
                        .setMessage(what + " hazır kumandaların hiçbirinde yok; protokol ve cihaz adresi de bilinen bir "
                                + "TV ailesiyle uyuşmuyor." + note)
                        .setPositiveButton("Tamam", null)
                        .show();
                return;
            }
            final int[] fi = new int[near.size()];
            String[] items = new String[near.size()];
            for (int i = 0; i < fi.length; i++) {
                fi[i] = near.get(i);
                JSONObject f = fams.optJSONObject(fi[i]);
                items[i] = "📺 " + f.optString("n") + " ailesi  ·  " + brandList(f.optJSONArray("b"), 3);
            }
            new AlertDialog.Builder(a)
                    .setTitle("Kesin değil: aynı protokol ve adres")
                    .setItems(items, (d, w) -> {
                        JSONObject f = fams.optJSONObject(fi[w]);
                        showFamily(a, f, "", "Bu kod " + f.optString("n") + " ailesiyle aynı protokolü ve cihaz adresini "
                                + "kullanıyor ama komutu kütüphanede yok, bu yüzden kesin değil. Ailedeki markalar:", a::newFromLib);
                    })
                    .setNegativeButton("Kapat", null)
                    .show();
            return;
        }
        final ArrayList<String> groups = new ArrayList<>(best.keySet());
        // Önce en çok düğmesi tutan; eşitse TV ailesi, sonra kütüphanede en çok modeli olan aile.
        java.util.Collections.sort(groups, (x, y) -> {
            int[] rx = best.get(x), ry = best.get(y);
            if (rx[0] != ry[0]) return ry[0] - rx[0];
            int sx = rx[1] < 0 ? -1 : fams.optJSONObject(rx[1]).optJSONArray("m").length();
            int sy = ry[1] < 0 ? -1 : fams.optJSONObject(ry[1]).optJSONArray("m").length();
            return sy - sx;
        });
        while (groups.size() > 12) groups.remove(groups.size() - 1);
        String[] items = new String[groups.size()];
        for (int i = 0; i < items.length; i++) {
            String g = groups.get(i);
            items[i] = g + "\n    " + best.get(g)[0] + " / " + total + " düğme aynı  ·  " + example.get(g);
        }
        final java.util.LinkedHashMap<String, int[]> bestF = best;
        new AlertDialog.Builder(a)
                .setTitle("En yakın aileler (" + what + ")" + note)
                .setItems(items, (d, w) -> {
                    int[] r = bestF.get(groups.get(w));
                    if (r[1] < 0) { a.toast("Bu bir TV ailesi değil; hazır kumandalardan " + groups.get(w) + " modelini seçebilirsin."); return; }
                    JSONObject f = fams.optJSONObject(r[1]);
                    showFamily(a, f, "", "Bu kodlar " + f.optString("n") + " ailesinin kumandasıyla aynı ("
                            + r[0] + " / " + total + " düğme).  Ailedeki markalar:", a::newFromLib);
                })
                .setNegativeButton("Kapat", null)
                .show();
    }

    // ================================================================ yardımcılar

    static String brandList(JSONArray b, int max) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < b.length() && i < max; i++) {
            if (i > 0) sb.append(", ");
            sb.append(b.optString(i));
        }
        if (b.length() > max) sb.append(" ve ").append(b.length() - max).append(" marka daha");
        return sb.toString();
    }

    static String savedAlias(MainActivity a, String key) {
        try { return new JSONObject(a.prefs.getString(PREF_ALIAS, "{}")).optString(key, null); }
        catch (Exception e) { return null; }
    }

    static void saveAlias(MainActivity a, String key, String family) {
        if (key.isEmpty()) return;
        try {
            JSONObject o = new JSONObject(a.prefs.getString(PREF_ALIAS, "{}"));
            o.put(key, family);
            a.prefs.edit().putString(PREF_ALIAS, o.toString()).apply();
        } catch (Exception ignored) { }
    }
}
