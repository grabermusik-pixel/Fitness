import sys, time, litert_lm as L, os
t0=time.time(); e=L.Engine("/tmp/m.litertlm",backend=L.Backend.CPU(),max_num_tokens=4096,cache_dir="/tmp/c",vision_backend=L.Backend.CPU(),max_num_images=1)
print("START %.1fs"%(time.time()-t0),flush=True)
S0="""Du bist der persönliche Fitness-Helfer in einer App. Du sprichst natürliches Deutsch und duzt.
Regeln:
- Beantworte genau die Frage in höchstens drei kurzen Sätzen. Der erste Satz ist die Antwort, danach der wichtigste Grund.
- Nenne nur ein bis zwei passende Werte aus DATEN und schreibe sie genau ab. Rechne nicht selbst. Fehlt ein Wert, sage das.
- Was unter EMPFEHLUNG steht, gilt: erkläre es, widersprich nicht.
- „läuft noch“ heißt: Der Tag ist nicht zu Ende. Solche Werte sind kein Problem und nicht mit ganzen Tagen vergleichbar.
- Fragt der Nutzer etwas Allgemeines, antworte allgemein und ohne Werte.
- Keine Diagnosen. Bei starken oder anhaltenden Beschwerden rate zum Arzt.
- Keine Klammern, keine Listen, keine Sternchen."""
A="""Du trägst in einer Fitness-App ein, was der Nutzer sagt. Antworte nur mit einer Zeile in genau einer dieser Formen:
AKTION: gewicht | Zahl in kg | Tag
AKTION: tagebuch | Eintrag | Tag
AKTION: beschwerde | Beschwerde | Tag
AKTION: tagschlaf | HH:MM–HH:MM | Tag
AKTION: training | Sportart | Minuten | Tag
AKTION: keine
Einträge fürs Tagebuch: Alkohol, Koffein nach 14 Uhr, Spät gegessen, Bildschirm im Bett, Training am Abend, Auftritt / lange Nacht, Stress bei der Arbeit, Meditation, Sauna, Draußen gewesen, Reise, Krank.
Beschwerden: Erkältung, Halsschmerzen, Kopfschmerzen, Müdigkeit, Fieber, Gliederschmerzen, Magen-Darm, Allergie, Migräne, Rückenschmerzen.
Tag ist heute, gestern oder vorgestern. Passt nichts, schreibe AKTION: keine."""
D="""DATEN
[Jetzt]
Dienstag, 22. Dezember, 11:05 Uhr
[EMPFEHLUNG]
Heute einen Gang runter: Gestern war anstrengend, Belastung 14,1 statt sonst 9,3. Lockere Bewegung statt hartem Training.
[Werte]
Tagesform: heute 75, das ist wie üblich. Gestern 68, üblich 72.
Schlaf: letzte Nacht 5 Stunden 52 Minuten, das ist schlechter als üblich. Nacht davor 7 Stunden 10 Minuten, üblich 6 Stunden 48 Minuten
Ruhepuls: letzte Nacht 54 bpm, das ist schlechter als üblich. Üblich 52 bpm.
HRV: letzte Nacht 48 ms, das ist wie üblich. Üblich 50 ms.
Stress: heute bisher 20 min, läuft noch. Gestern 143 min, das ist schlechter als üblich. Üblich 88 min.
Schritte: heute bisher 900, läuft noch. Gestern 14.200, das ist besser als üblich. Üblich 9.800.
[Letzte Trainings]
21.12.: Krafttraining 62 min, Puls 128
19.12.: Laufen 35 min, 5,8 km, Puls 146
[Empfohlene Schlafenszeit für heute Abend]
zwischen 22:40 und 23:20 einschlafen. Letzte Nacht war kurz, früher schlafen holt das auf.

FRAGE
"""
def ask(s,q,parts=None):
    t=time.time(); c=e.create_conversation(messages=[{"role":"system","content":[{"type":"text","text":s}]}],sampler_config=L.SamplerConfig(top_k=16,top_p=0.95,temperature=0.2),thinking_config=L.ThinkingConfig(enable_thinking=False),max_output_tokens=450)
    r=c.send_message(D+q if parts is None else {"role":"user","content":parts}); print("F:",q,"\nA:","".join(x.get("text","") for x in r["content"]),"\n(%.1fs)"%(time.time()-t),flush=True)
for q in ["Was soll ich heute trainieren?","Warum bin ich so müde?","Wie habe ich geschlafen?","Bin ich überlastet?","Wann soll ich heute ins Bett?","Wie viele Schritte hatte ich gestern?","Wie war mein Blutdruck?","Kann ich heute Intervalle laufen?","Was ist gut für den Muskelaufbau?"]: ask(S0,q)
print("---- Einträge")
for q in ["Trag bitte für gestern Alkohol ein","Ich war gestern 45 Minuten joggen","Notier Kopfschmerzen","Schreib auf dass ich heute in der Sauna war","Ich habe heute von 14 bis halb 3 geschlafen","Ich wiege 82,4","Hatte gestern spät noch Pizza","Danke dir"]: ask(A,"x",None if False else [{"type":"text","text":q}]); print("  ^",q)
print("---- Bild")
from PIL import Image, ImageDraw
im=Image.new("RGB",(768,768),(120,120,120)); d=ImageDraw.Draw(im); d.rectangle((200,300,560,420),fill=(20,20,20)); d.rectangle((200,100,260,700),fill=(60,60,60)); d.text((300,600),"LEG PRESS",fill=(255,255,255)); im.save("/tmp/b.jpg")
try: ask("Du erkennst Trainingsgeräte und antwortest nur mit gültigem JSON.","Bild",[{"type":"image","path":"/tmp/b.jpg"},{"type":"text","text":'Welches Trainingsgerät ist auf dem Foto? Schlüssel: beinpresse, latzug, butterfly. Antworte nur mit JSON: {"kind": Schlüssel oder null, "name": Gerätename, "confidence": 0 bis 1}'}])
except Exception as x: print("BILD-FEHLER",str(x)[:600])
sys.stdout.flush(); os._exit(0)
