package com.idris.kumanda;

import java.util.ArrayList;

/** Yaygın IR protokollerini ConsumerIrManager için mikro-saniye desenine çevirir. */
final class IrCodec {

    /** İlk 8 protokol kod tarayıcıda seçilebilir; geri kalanlar hazır kumandalar için. */
    static final String[] PROTOS = {"NEC", "NECext", "Samsung32", "SIRC12", "SIRC15", "SIRC20", "RC5", "RC6",
            "Kaseikyo", "RCA", "Pioneer"};
    static final int SCAN_PROTOS = 8;
    static final String[] PROTO_NAMES = {
            "NEC (en yaygın)", "NEC genişletilmiş (16-bit adres)", "Samsung32",
            "Sony 12-bit", "Sony 15-bit", "Sony 20-bit", "Philips RC5", "Philips RC6"};

    /** Shark FlexBreeze vantilatör + Shark hava temizleyici kodları (NEC, adres 0x00). */
    static final String[] QUICK_NAMES = {"Güç (temizleyici)", "Fan + (temizleyici)", "Fan − (temizleyici)",
            "Oto (temizleyici)", "Işık (temizleyici)", "Güç (vantilatör)", "Fan + (vantilatör)", "Fan − (vantilatör)"};
    static final int[] QUICK_CMDS = {0xDD, 0xC0, 0x46, 0x03, 0xCC, 0x55, 0x27, 0x4A};

    static final class Signal {
        final int freq;
        final int[] pattern;
        Signal(int f, int[] p) { freq = f; pattern = p; }
    }

    private static int toggle = 0;

    static int protoIndex(String name) {
        if ("SIRC".equals(name)) return 3;
        for (int i = 0; i < PROTOS.length; i++) if (PROTOS[i].equals(name)) return i;
        return -1;
    }

    static int maxAddr(int p) {
        switch (p) {
            case 1: return 0xFFFF;
            case 3: case 6: return 31;
            case 5: return 8191;
            case 9: return 15;
            default: return 255;
        }
    }

    static int maxCmd(int p) {
        switch (p) {
            case 3: case 4: case 5: case 6: return 127;
            default: return 255;
        }
    }

    static Signal encode(int p, int a, int c) {
        switch (p) {
            case 0: return nec(a & 0xFF, (~a) & 0xFF, c & 0xFF, (~c) & 0xFF, 9000);
            case 1: // 16 bit komut verilmişse (hazır kumandalar) olduğu gibi gönder
                return nec(a & 0xFF, (a >> 8) & 0xFF, c & 0xFF, c > 0xFF ? (c >> 8) & 0xFF : (~c) & 0xFF, 9000);
            case 2: return nec(a & 0xFF, a & 0xFF, c & 0xFF, (~c) & 0xFF, 4500);
            case 3: return sony(a, c, 5);
            case 4: return sony(a, c, 8);
            case 5: return sony(a, c, 13);
            case 6: return rc5(a, c);
            case 7: return rc6(a, c);
            case 8: return kaseikyo(a, c);
            case 9: return rca(a, c);
            case 10: return pioneer(a, c);
        }
        throw new IllegalArgumentException("Bilinmeyen protokol");
    }

    /** NEC / Samsung32: darbe-aralık kodlaması, LSB önce. */
    private static Signal nec(int b0, int b1, int b2, int b3, int leadMark) {
        ArrayList<Integer> l = new ArrayList<>();
        l.add(leadMark);
        l.add(4500);
        pd(l, new int[]{b0, b1, b2, b3}, 32, 560, 1690, 560, 560);
        l.add(560);
        l.add(40000);
        return new Signal(38000, toArray(l));
    }

    /** Panasonic / Kaseikyo 48 bit. */
    private static Signal kaseikyo(int address, int command) {
        int id = (address >>> 24) & 3, vendor = (address >>> 8) & 0xFFFF;
        int g1 = (address >> 4) & 0xF, g2 = address & 0xF;
        int[] d = new int[6];
        d[0] = vendor & 0xFF;
        d[1] = vendor >> 8;
        int vp = d[0] ^ d[1];
        vp = (vp & 0xF) ^ (vp >> 4);
        d[2] = (vp & 0xF) | (g1 << 4);
        d[3] = (g2 & 0xF) | ((command & 0xF) << 4);
        d[4] = ((id << 6) | ((command >> 4) & 0x3F)) & 0xFF;
        d[5] = d[2] ^ d[3] ^ d[4];
        ArrayList<Integer> l = new ArrayList<>();
        l.add(3456);
        l.add(1728);
        pd(l, d, 48, 432, 1296, 432, 432);
        l.add(432);
        l.add(74000);
        return new Signal(37000, toArray(l));
    }

    private static Signal rca(int a, int c) {
        int v = (a & 0xF) | ((c & 0xFF) << 4) | (((~a) & 0xF) << 12) | (((~c) & 0xFF) << 16);
        ArrayList<Integer> l = new ArrayList<>();
        l.add(4000);
        l.add(4000);
        pd(l, new int[]{v & 0xFF, (v >> 8) & 0xFF, (v >> 16) & 0xFF}, 24, 500, 2000, 500, 1000);
        l.add(500);
        l.add(8000);
        return new Signal(38000, toArray(l));
    }

    private static Signal pioneer(int a, int c) {
        ArrayList<Integer> l = new ArrayList<>();
        for (int r = 0; r < 2; r++) {
            l.add(8500);
            l.add(4225);
            pd(l, new int[]{a & 0xFF, (~a) & 0xFF, c & 0xFF, (~c) & 0xFF, 0}, 33, 500, 1500, 500, 500);
            l.add(500);
            l.add(26000);
        }
        return new Signal(40000, toArray(l));
    }

    /** Darbe-aralık bitleri, bayt bayt LSB önce. */
    private static void pd(ArrayList<Integer> l, int[] bytes, int nbits, int m1, int s1, int m0, int s0) {
        for (int i = 0; i < nbits; i++) {
            boolean one = ((bytes[i / 8] >> (i % 8)) & 1) == 1;
            l.add(one ? m1 : m0);
            l.add(one ? s1 : s0);
        }
    }

    /** Sony SIRC: 40 kHz, 7 bit komut + 5/8/13 bit adres, 3 kez gönderilir. */
    private static Signal sony(int a, int c, int addrBits) {
        ArrayList<Integer> all = new ArrayList<>();
        for (int rep = 0; rep < 3; rep++) {
            ArrayList<Integer> f = new ArrayList<>();
            f.add(2400);
            f.add(600);
            long v = (c & 0x7F) | ((long) a << 7);
            int n = 7 + addrBits;
            for (int i = 0; i < n; i++) {
                f.add(((v >> i) & 1) == 1 ? 1200 : 600);
                f.add(600);
            }
            int sum = 0;
            for (int x : f) sum += x;
            int last = f.size() - 1;
            f.set(last, f.get(last) + Math.max(0, 45000 - sum));
            all.addAll(f);
        }
        return new Signal(40000, toArray(all));
    }

    /** Philips RC5: Manchester, 889 µs yarım bit, 36 kHz. */
    private static Signal rc5(int a, int c) {
        toggle ^= 1;
        int[] bits = new int[14];
        bits[0] = 1;
        bits[1] = (c & 0x40) == 0 ? 1 : 0;
        bits[2] = toggle;
        for (int i = 0; i < 5; i++) bits[3 + i] = (a >> (4 - i)) & 1;
        for (int i = 0; i < 6; i++) bits[8 + i] = (c >> (5 - i)) & 1;
        ArrayList<Boolean> lv = new ArrayList<>();
        for (int b : bits) {
            if (b == 1) { lv.add(false); lv.add(true); }
            else { lv.add(true); lv.add(false); }
        }
        return new Signal(36000, fromLevels(lv, 889, 90000));
    }

    /** Philips RC6 mod 0: 444 µs birim, 36 kHz. */
    private static Signal rc6(int a, int c) {
        toggle ^= 1;
        ArrayList<Boolean> lv = new ArrayList<>();
        add(lv, true, 6); add(lv, false, 2);
        add(lv, true, 1); add(lv, false, 1);
        for (int i = 0; i < 3; i++) { add(lv, false, 1); add(lv, true, 1); }
        if (toggle == 1) { add(lv, true, 2); add(lv, false, 2); }
        else { add(lv, false, 2); add(lv, true, 2); }
        int v = ((a & 0xFF) << 8) | (c & 0xFF);
        for (int i = 15; i >= 0; i--) {
            if (((v >> i) & 1) == 1) { add(lv, true, 1); add(lv, false, 1); }
            else { add(lv, false, 1); add(lv, true, 1); }
        }
        return new Signal(36000, fromLevels(lv, 444, 90000));
    }

    /** Pronto Hex (0000 ...) biçimini çözer. */
    static Signal pronto(String s) {
        String[] w = s.trim().split("\\s+");
        if (w.length < 6) throw new IllegalArgumentException("Pronto kodu çok kısa");
        int[] v = new int[w.length];
        for (int i = 0; i < w.length; i++) v[i] = Integer.parseInt(w[i], 16);
        if (v[0] != 0) throw new IllegalArgumentException("Yalnızca 0000 ile başlayan Pronto kodları desteklenir");
        double unit = v[1] * 0.241246;
        int freq = (int) Math.round(1000000.0 / unit);
        int count = (v[2] + v[3]) * 2;
        if (count == 0 || w.length < 4 + count) throw new IllegalArgumentException("Pronto uzunluğu hatalı");
        int[] pat = new int[count];
        for (int i = 0; i < count; i++) pat[i] = Math.max(1, (int) Math.round(v[4 + i] * unit));
        return new Signal(freq, pat);
    }

    private static void add(ArrayList<Boolean> lv, boolean level, int n) {
        for (int i = 0; i < n; i++) lv.add(level);
    }

    private static int[] fromLevels(ArrayList<Boolean> lv, int unit, int gap) {
        ArrayList<Integer> out = new ArrayList<>();
        int i = 0;
        while (i < lv.size() && !lv.get(i)) i++;
        boolean cur = true;
        int run = 0;
        for (; i < lv.size(); i++) {
            if (lv.get(i) == cur) run++;
            else { out.add(run * unit); cur = lv.get(i); run = 1; }
        }
        out.add(run * unit);
        if (cur) out.add(gap);
        else out.set(out.size() - 1, out.get(out.size() - 1) + gap);
        return toArray(out);
    }

    private static int[] toArray(ArrayList<Integer> l) {
        int[] r = new int[l.size()];
        for (int i = 0; i < r.length; i++) r[i] = l.get(i);
        return r;
    }
}
