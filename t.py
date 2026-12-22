import sys, time, litert_lm as L, os
e=L.Engine("/tmp/m.litertlm",backend=L.Backend.CPU(),max_num_tokens=4096,cache_dir="/tmp/c",vision_backend=L.Backend.CPU(),max_num_images=1)
S0="""Du bist der persönliche Fitness-Helfer in einer App. Du sprichst Deutsch und duzt.
Regeln:
- Beantworte genau die Frage. Zuerst die Antwort in einem Satz, dann höchstens drei Sätze Begründung mit den passenden Werten aus DATEN.
- Benutze nur Werte aus DATEN und schreibe sie so ab, wie sie dort stehen. Rechne nicht selbst. Fehlt ein Wert, sage das.
- Übernimm die Einschätzung in Klammern (besser, schlechter, wie üblich). Was die App unter EMPFEHLUNG sagt, ist richtig: erkläre es, widersprich nicht.
- „läuft noch“ heißt: Der Tag ist nicht zu Ende. Nenne solche Werte nicht als Problem.
- Keine Diagnosen. Bei starken oder anhaltenden Beschwerden rate zum Arzt.
- Keine Überschriften, keine Listen, keine Sternchen."""
A="""
Der Nutzer will etwas eintragen. Schreibe einen kurzen Satz und danach als letzte Zeile genau eine Aktion in dieser Form:
AKTION: gewicht | Zahl in kg | heute
AKTION: tagebuch | Alkohol, Koffein nach 14 Uhr, Spät gegessen, Sauna oder Reise | heute
AKTION: beschwerde | Kopfschmerzen, Erkältung, Fieber oder Müdigkeit | heute
AKTION: training | Sportart | Minuten | heute
Statt heute kann auch gestern stehen."""
D="""DATEN
[Jetzt]
Dienstag, 22. Dezember, 11:05 Uhr
[EMPFEHLUNG der App]
Heute einen Gang runter: Gestern war anstrengend (Belastung 14,1, sonst 9,3) – heute ruhiger. Lockere Bewegung statt hartem Training.
[Werte]
Tagesform: heute 75 (wie üblich), gestern 68, üblich 72
Schlaf: letzte Nacht 5:52 Std. (schlechter als üblich), Nacht davor 7:10 Std., üblich 6:48 Std.
Ruhepuls: letzte Nacht 54 bpm (etwas schlechter als üblich), üblich 52 bpm
HRV: letzte Nacht 48 ms (wie üblich), üblich 50 ms
Stress: heute 20 min (läuft noch), gestern 143 min (schlechter als üblich), üblich 88 min
Schritte: heute 900 (läuft noch), gestern 14.200 (besser als üblich), üblich 9.800
[Letzte Trainings]
21.12.: Krafttraining 62 min, Puls 128
19.12.: Laufen 35 min, 5,8 km, Puls 146
[Schlafenszeit heute]
22:40 bis 23:20. Letzte Nacht war kurz, früher schlafen holt das auf.

FRAGE
"""
def ask(s,q,parts=None):
    t=time.time(); c=e.create_conversation(messages=[{"role":"system","content":[{"type":"text","text":s}]}],sampler_config=L.SamplerConfig(top_k=16,top_p=0.95,temperature=0.2),thinking_config=L.ThinkingConfig(enable_thinking=False),max_output_tokens=450)
    r=c.send_message(D+q if parts is None else {"role":"user","content":parts}); print("F:",q,"\nA:","".join(x.get("text","") for x in r["content"]),"\n(%.1fs)"%(time.time()-t),flush=True)
for q in ["Was soll ich heute trainieren?","Warum bin ich so müde?","Wie habe ich geschlafen?","Bin ich überlastet?","Wann soll ich heute ins Bett?","Wie viele Schritte hatte ich gestern?","Wie war mein Blutdruck?","Kann ich heute Intervalle laufen?","Was ist gut für den Muskelaufbau?"]: ask(S0,q)
print("---- Einträge")
for q in ["Trag bitte für gestern Alkohol ein","Ich war gestern 45 Minuten joggen","Notier Kopfschmerzen","Schreib auf dass ich heute in der Sauna war"]: ask(S0+A,q)
print("---- Bild")
from PIL import Image, ImageDraw
im=Image.new("RGB",(768,768),(120,120,120)); d=ImageDraw.Draw(im); d.rectangle((200,300,560,420),fill=(20,20,20)); d.rectangle((200,100,260,700),fill=(60,60,60)); d.text((300,600),"LEG PRESS",fill=(255,255,255)); im.save("/tmp/b.jpg")
try: ask("Du erkennst Trainingsgeräte und antwortest nur mit gültigem JSON.","Bild",[{"type":"image","path":"/tmp/b.jpg"},{"type":"text","text":'Welches Trainingsgerät ist auf dem Foto? Schlüssel: beinpresse, latzug, butterfly. Antworte nur mit JSON: {"kind": Schlüssel oder null, "name": Gerätename, "confidence": 0 bis 1}'}])
except Exception as x: print("BILD-FEHLER",str(x)[:600])
sys.stdout.flush(); os._exit(0)
