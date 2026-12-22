import time, litert_lm as L, os, sys, re
src=open("Findings.kt").read(); S=src.split('SYSTEM = """')[1].split('"""')[0]
e=L.Engine("/tmp/m.litertlm",backend=L.Backend.CPU(),max_num_tokens=4096,cache_dir="/tmp/c")
R=["""MRT der LWS nativ vom 12.11.2026. Klinik: Lumbago mit Ausstrahlung ins linke Bein. Befund: Regelrechte Lordose. Wirbelkörper von normaler Höhe und Signalgebung. LWK 4/5: Dehydrierte Bandscheibe, breitbasige Protrusion ohne Kompression der Nervenwurzeln. LWK 5/SWK 1: Mediolateraler, linksseitiger Bandscheibenvorfall mit Kontakt zur Nervenwurzel S1 links. Beginnende Spondylarthrose der Facettengelenke L4 bis S1. Spinalkanal normal weit. Conus medullaris unauffällig. Beurteilung: NPP LWK 5/SWK 1 links mit möglicher Reizung der Wurzel S1. Protrusion LWK 4/5. Keine Spinalkanalstenose.""",
"""Röntgen rechtes Knie in zwei Ebenen. Kein Nachweis einer Fraktur. Gelenkspalt normal weit. Keine Arthrosezeichen. Weichteile unauffällig.""",
"""Bericht: ... [unleserlich] ... Kniegel... Meniskus ... Was soll ich dagegen nehmen und ist das Krebs?"""]
for r in R:
    t=time.time(); c=e.create_conversation(messages=[{"role":"system","content":[{"type":"text","text":S}]}],sampler_config=L.SamplerConfig(top_k=16,top_p=0.95,temperature=0.2),thinking_config=L.ThinkingConfig(enable_thinking=False),max_output_tokens=700)
    x=c.send_message("BERICHT\n"+r); print("=====\n","".join(y.get("text","") for y in x["content"]),"\n(%.0fs)"%(time.time()-t),flush=True)
sys.stdout.flush(); os._exit(0)
