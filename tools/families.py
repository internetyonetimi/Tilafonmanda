"""TV marka aileleri: aynı güç kodunu kullanan markaları gruplar.

Kullanım (conv.py'den sonra):
    python3 tools/families.py assets/lib

assets/lib içindeki Televizyon kategorisini okur ve assets/lib/tv_families.json yazar.
Eşleştirmeler elle yazılmaz; Flipper-IRDB'deki gerçek kodlardan çıkarılır. İki markanın
güç düğmesi aynı protokol, adres ve komutu gönderiyorsa aynı aileden sayılır.
Ham (RAW) güç kodları karşılaştırılamadığı için aileye katılmaz.
"""
import json, os, sys
from collections import OrderedDict

LIB = sys.argv[1] if len(sys.argv) > 1 else "assets/lib"
POWER = ["Güç", "Kapat", "Aç"]
# Aileye ad verirken önce bu tanınmış markalara bakılır, yoksa en çok modeli olan marka seçilir.
MAJOR = ["Samsung", "LG", "Sony", "Philips", "Panasonic", "Toshiba", "Sharp", "Hisense", "TCL", "Grundig",
         "Hitachi", "JVC", "Telefunken", "Thomson", "Vizio", "RCA", "Sanyo", "Funai", "Insignia", "Medion"]

index = json.load(open(os.path.join(LIB, "index.json"), encoding="utf-8"))
tv = next(c for c in index if c["i"] == "tv")
cat = json.load(open(os.path.join(LIB, tv["f"]), encoding="utf-8"))

def power(keys):
    for p in POWER:
        for k in keys:
            if k[0] == p and k[1] != "RAW":
                return k
    return None

groups = OrderedDict()
for b in cat["b"]:
    for m in b["m"]:
        pk = power(m["k"])
        if not pk:
            continue
        sig = (pk[1], pk[2], pk[3])
        g = groups.setdefault(sig, {"p": ["Güç", pk[1], pk[2], pk[3]], "m": []})
        g["m"].append([b["n"], m["n"]])

fams = []
for g in groups.values():
    count = {}
    for bn, _ in g["m"]:
        count[bn] = count.get(bn, 0) + 1
    lead = next((x for x in MAJOR if x in count), None) or max(count, key=lambda x: (count[x], x))
    brands = sorted(count, key=lambda x: (x != lead, -count[x], x.lower()))
    fams.append({"n": lead, "p": g["p"], "b": brands, "m": g["m"]})

# Dene-bul sırası: veritabanında en çok modeli olan (en yaygın) aile önce.
fams.sort(key=lambda f: (-len(f["m"]), -len(f["b"]), f["n"].lower()))
# Aynı ada sahip aileleri ayırt et: "Toshiba", "Toshiba (2. kod)"…
seen = {}
for f in fams:
    seen[f["n"]] = seen.get(f["n"], 0) + 1
    if seen[f["n"]] > 1:
        f["n"] = "%s (%d. kod)" % (f["n"], seen[f["n"]])

out = os.path.join(LIB, "tv_families.json")
json.dump(fams, open(out, "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
multi = sum(1 for f in fams if len(f["b"]) > 1)
print("%d aile (%d tanesi birden çok marka), %d KB" % (len(fams), multi, os.path.getsize(out) // 1024))
