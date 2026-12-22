import sys, time, traceback, litert_lm as L
k=sys.argv[1]
def be(n):
    c=getattr(L,n,None) or getattr(L.Backend,n); return c() if isinstance(c,type) else c
def mk(b,v=None,cache="/tmp/c"):
    kw=dict(backend=be(b),max_num_tokens=4096)
    if cache: kw["cache_dir"]=cache
    if v: kw.update(vision_backend=be(v),max_num_images=1)
    return L.Engine("/tmp/m.litertlm",**kw)
S="""Du bist der persönliche Fitness-Helfer in einer App und läufst nur auf diesem Handy. Du sprichst Deutsch und duzt.
Regeln:
- Antworte kurz: zuerst die Antwort, dann höchstens drei Sätze Begründung. Keine Überschriften, keine Sternchen.
- Benutze nur Zahlen, die in DATEN stehen. Rechne nicht selbst und schätze keine Werte.
- „Läuft noch“ heißt: Der Tag ist nicht zu Ende, nicht mit ganzen Tagen vergleichen.
Will der Nutzer etwas eintragen oder eine Seite öffnen, schreibe als letzte Zeile genau eine davon:
AKTION: gewicht | 82,3 | heute
AKTION: tagebuch | Alkohol | gestern
Sonst schreibe keine AKTION."""
D="""DATEN
[Werte]
Tagesform: heute 75, gestern 68, Schnitt 7 Tage 71 (höher ist besser)
Schlaf: heute 5:52 Std., gestern 7:10 Std., Schnitt 7 Tage 6:48 Std.
Ruhepuls: heute 54 bpm, Schnitt 30 Tage 52 bpm (niedriger ist besser)
Schritte: heute 900 (läuft noch), gestern 14.200, Schnitt 7 Tage 9.800
[Ausgleich zum Vortag]
Gestern war anstrengend (Belastung 14,1, sonst 9,3) – heute ruhiger

FRAGE
"""
try:
    if k=="gpu_dann_cpu":
        try: mk("GPU","GPU"); print("GPU ging")
        except Exception as e: print("GPU-Fehler:",str(e)[:300])
    t=time.time(); e=mk("CPU","CPU" if k in("vision","gpu_dann_cpu") else None, None if k=="nocache" else "/tmp/c"); print("START ok %.1fs"%(time.time()-t))
    for q in (["Was soll ich heute trainieren?","Warum bin ich so müde?","Trag bitte für gestern Alkohol ein"] if k=="text" else ["Wie viele Schritte hatte ich gestern?"]):
        t=time.time(); c=e.create_conversation(messages=[{"role":"system","content":[{"type":"text","text":S}]}]) ; r=c.send_message(D+q)
        print("F:",q,"\nA:","".join(x.get("text","") for x in r["content"]) if isinstance(r,dict) else r,"\n(%.1fs)"%(time.time()-t))
except Exception as x: print("FEHLER",type(x).__name__,str(x)[:900])
sys.stdout.flush(); import os; os._exit(0)
