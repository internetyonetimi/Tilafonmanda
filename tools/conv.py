import os, re, json, sys
SRC = sys.argv[1]; OUT = sys.argv[2]
CATS = [("TVs","Televizyon","tv"),("ACs","Klima","ac"),("Fans","Vantilatör","fan"),
        ("Air_Purifiers","Hava temizleyici","air"),("SoundBars","Soundbar","audio"),
        ("Audio_and_Video_Receivers","Ses sistemi / Amfi","audio"),("Speakers","Hoparlör","audio"),
        ("Projectors","Projeksiyon","proj"),("Streaming_Devices","Medya oynatıcı","box"),
        ("Cable_Boxes","Uydu / Set üstü kutu","box"),("DVB-T","Uydu / Set üstü kutu","box"),
        ("Heaters","Isıtıcı","heat"),("Humidifiers","Nemlendirici","air"),
        ("LED_Lighting","LED aydınlatma","light")]
LBL = {"power":"Güç","on":"Aç","off":"Kapat","power_on":"Aç","power_off":"Kapat",
 "vol_up":"Ses +","vol_dn":"Ses −","vol_down":"Ses −","mute":"Sessiz",
 "ch_next":"Kanal +","ch_prev":"Kanal −","ch_up":"Kanal +","ch_dn":"Kanal −","ch_down":"Kanal −",
 "up":"Yukarı","down":"Aşağı","left":"Sol","right":"Sağ","ok":"OK","enter":"OK","select":"OK",
 "menu":"Menü","exit":"Çıkış","back":"Geri","return":"Geri","info":"Bilgi","source":"Kaynak","input":"Kaynak",
 "home":"Ana ekran","play":"Oynat","pause":"Duraklat","play_pause":"Oynat/Durdur","stop":"Durdur",
 "guide":"Rehber","epg":"Rehber","sleep":"Uyku","settings":"Ayarlar","rewind":"Geri sar","rew":"Geri sar",
 "fast_forward":"İleri sar","ff":"İleri sar","forward":"İleri sar","next":"Sonraki","prev":"Önceki","previous":"Önceki",
 "record":"Kayıt","rec":"Kayıt","subtitle":"Altyazı","cc":"Altyazı","text":"Teletekst","teletext":"Teletekst",
 "list":"Liste","ch_list":"Kanal listesi","fav":"Favori","red":"Kırmızı","green":"Yeşil","yellow":"Sarı","blue":"Mavi",
 "fan_up":"Fan +","fan_down":"Fan −","fan_dn":"Fan −","speed":"Hız","speed_up":"Fan +","speed_down":"Fan −",
 "temp_up":"Sıcaklık +","temp_down":"Sıcaklık −","temp_dn":"Sıcaklık −","mode":"Mod","swing":"Salınım",
 "oscillate":"Salınım","rotate":"Salınım","timer":"Zamanlayıcı","auto":"Oto","brightness":"Işık","light":"Işık",
 "time_up":"Süre +","time_down":"Süre −","cool":"Soğutma","heat":"Isıtma","dry":"Nem alma","dh":"Nem alma",
 "cool_hi":"Soğutma yüksek","cool_lo":"Soğutma düşük","heat_hi":"Isıtma yüksek","heat_lo":"Isıtma düşük",
 "audio":"Ses dili","picture":"Görüntü","aspect":"Ekran oranı","display":"Ekran","options":"Seçenekler",
 "tools":"Araçlar","tv":"TV","last":"Son kanal","eco":"Eko","night":"Gece","turbo":"Turbo","eject":"Çıkar",
 "bass_up":"Bas +","bass_down":"Bas −","bass_dn":"Bas −","bright_up":"Işık +","bright_dn":"Işık −","bright_down":"Işık −",
 "white":"Beyaz","flash":"Flaş","fade":"Geçiş","smooth":"Yumuşak","strobe":"Çakar","info_":"Bilgi"}
SIMPLE = {"NEC","Samsung32","RC5","RC6","SIRC","SIRC15","SIRC20","Kaseikyo","RCA","Pioneer"}
def le(s): b=[int(x,16) for x in s.split()]; return b[0]|b[1]<<8|b[2]<<16|b[3]<<24
def label(n):
    k=n.strip().lower().replace(" ","_").replace("-","_").replace("+","_up")
    return LBL.get(k, n.strip().replace("_"," "))
def parse(path):
    out=[]; seen=set(); cur={}
    def flush():
        if not cur.get("name"): return
        L=label(cur["name"])
        if L in seen: return
        t=cur.get("type"); e=None
        try:
            if t=="parsed":
                p=cur["protocol"]; a=le(cur["address"]); c=le(cur["command"])
                if p=="NECext":
                    lo,hi=c&0xFF,(c>>8)&0xFF
                    e=[L,"NECext",a&0xFFFF, lo|0x10000 if hi==0 else lo|hi<<8]
                elif p=="RC5X": e=[L,"RC5",a,(c&0x3F)|0x40]
                elif p=="SIRC": e=[L,"SIRC12",a,c]
                elif p in SIMPLE: e=[L,p,a,c]
            elif t=="raw":
                f=int(float(cur["frequency"])); d=[int(x) for x in cur["data"].split()]
                if 4<=len(d)<=1200 and sum(d)<1900000 and all(x>0 for x in d): e=[L,"RAW",f,d]
        except Exception: e=None
        if e: out.append(e); seen.add(L)
    for line in open(path,encoding="utf-8",errors="ignore"):
        line=line.strip()
        if line.startswith("#"): flush(); cur={}; continue
        if ":" in line:
            k,v=line.split(":",1); k=k.strip()
            if k=="name" and cur.get("name"): flush(); cur={}
            cur[k]=v.strip()
    flush(); return out
os.makedirs(OUT,exist_ok=True); index=[]
merged={}
for d,tr,ic in CATS:
    base=os.path.join(SRC,d)
    if not os.path.isdir(base): continue
    cat=merged.setdefault(tr,{"n":tr,"i":ic,"b":{}})
    for root,_,files in os.walk(base):
        for f in sorted(files):
            if not f.endswith(".ir"): continue
            rel=os.path.relpath(os.path.join(root,f),base).split(os.sep)
            brand=rel[0].replace("_"," ") if len(rel)>1 else "Diğer"
            model=os.path.splitext(f)[0].replace("_"," ")
            ks=parse(os.path.join(root,f))
            if not ks: continue
            cat["b"].setdefault(brand,[]).append({"n":model,"k":ks})
for i,(tr,cat) in enumerate(merged.items()):
    brands=[{"n":b,"m":sorted(ms,key=lambda m:m["n"].lower())} for b,ms in sorted(cat["b"].items(),key=lambda x:x[0].lower())]
    fn="c%d.json"%i
    json.dump({"n":tr,"b":brands},open(os.path.join(OUT,fn),"w",encoding="utf-8"),ensure_ascii=False,separators=(",",":"))
    nm=sum(len(b["m"]) for b in brands)
    index.append({"n":tr,"i":cat["i"],"f":fn,"brands":len(brands),"models":nm})
    print(tr,len(brands),nm,os.path.getsize(os.path.join(OUT,fn))//1024,"KB")
json.dump(index,open(os.path.join(OUT,"index.json"),"w",encoding="utf-8"),ensure_ascii=False)
