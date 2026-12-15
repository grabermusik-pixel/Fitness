# Erzeugt die drei Zifferblätter (Zahlen, Ringe, Karten) samt Vorschau. Aufruf im Projektordner: python3 zifferblatt/gen.py
import math, os
from PIL import Image, ImageDraw, ImageFont
P='com.grabermusik.fitness/com.grabermusik.fitness.'
ACC='[CONFIGURATION.akzent.0]'
FR='([COMPLICATION.RANGED_VALUE_VALUE] - [COMPLICATION.RANGED_VALUE_MIN]) / ([COMPLICATION.RANGED_VALUE_MAX] - [COMPLICATION.RANGED_VALUE_MIN])'
FRC=f'clamp({FR}, 0.02, 1)'
ACCS=[("c_gruen","#FF5FD4A0"),("c_blau","#FF6FA8FF"),("c_orange","#FFF2B544"),("c_pink","#FFFF6FA5"),("c_violett","#FFB08CFF"),("c_weiss","#FFFFFFFF"),("c_rot","#FFFF6B5E"),("c_tuerkis","#FF4DD8E6"),("c_gelb","#FFFFE066"),("c_limette","#FFB6F23C")]
BGS=[("b_nacht","#FF0A1622"),("b_schwarz","#FF000000"),("b_wald","#FF0C2A1E"),("b_wein","#FF331018"),("b_aubergine","#FF1C1030"),("b_anthrazit","#FF202327"),("b_ozean","#FF06262E"),("b_kaffee","#FF2E1D10")]
FONTS=[("f_outfit","outfit_semibold","outfit_light",136),("f_rajdhani","rajdhani_semibold","rajdhani_light",152),("f_bebas","bebas","bebas",156),("f_orbitron","orbitron_bold","orbitron_regular",84),("f_playfair","playfair_bold","playfair_regular",122),("f_system","SYNC_TO_DEVICE","SYNC_TO_DEVICE",128)]
BLUE="#FF6FA8FF"; ORANGE="#FFF2B544"; GREY="#FF9AA4AE"; nl="\n"
def txt(x,y,w,h,size,color,expr,fam="outfit_medium",align="CENTER",extra=""):
    return f'<PartText x="{x}" y="{y}" width="{w}" height="{h}"><Text align="{align}" ellipsis="TRUE"{extra}><Font family="{fam}" size="{size}" color="{color}"><Template>%s<Parameter expression="{expr}" /></Template></Font></Text></PartText>'
def cond(fn):
    return f'''<Condition>
            <Expressions>
              <Expression name="gut"><![CDATA[{FR} >= 0.7]]></Expression>
              <Expression name="mittel"><![CDATA[{FR} >= 0.5]]></Expression>
            </Expressions>
            <Compare expression="gut">{fn(ACC)}</Compare>
            <Compare expression="mittel">{fn("#FFF2B544")}</Compare>
            <Default>{fn("#FFEF6B5E")}</Default>
          </Condition>'''
def policy(prov,ptype,sysprov="STEP_COUNT",systype="SHORT_TEXT"):
    return f'<DefaultProviderPolicy defaultSystemProvider="{sysprov}" defaultSystemProviderType="{systype}" primaryProvider="{P}{prov}" primaryProviderType="{ptype}" />'
def head(bg):
    return f'''<?xml version="1.0" encoding="utf-8"?>
<WatchFace width="450" height="450">
  <Metadata key="CLOCK_TYPE" value="DIGITAL" />
  <Metadata key="PREVIEW_TIME" value="10:08:32" />
  <UserConfigurations>
    <ColorConfiguration id="akzent" displayName="akzent" defaultValue="0">
{nl.join(f'      <ColorOption id="{i}" displayName="{n}" colors="{c}" />' for i,(n,c) in enumerate(ACCS))}
    </ColorConfiguration>
    <ColorConfiguration id="hintergrund" displayName="hintergrund" defaultValue="{bg}">
{nl.join(f'      <ColorOption id="{i}" displayName="{n}" colors="{c}" />' for i,(n,c) in enumerate(BGS))}
    </ColorConfiguration>
    <ListConfiguration id="schrift" displayName="schrift" defaultValue="0">
{nl.join(f'      <ListOption id="{i}" displayName="{f[0]}" />' for i,f in enumerate(FONTS))}
    </ListConfiguration>
  </UserConfigurations>
  <Scene backgroundColor="#FF000000">
    <PartDraw x="0" y="0" width="450" height="450">
      <Variant mode="AMBIENT" target="alpha" value="0" />
      <Rectangle x="0" y="0" width="450" height="450"><Fill color="[CONFIGURATION.hintergrund.0]" /></Rectangle>
      <Ellipse x="-75" y="-140" width="600" height="600"><Fill color="#00FFFFFF"><RadialGradient centerX="300" centerY="300" radius="300" colors="#24FFFFFF #00FFFFFF" positions="0.0 1.0" /></Fill></Ellipse>
    </PartDraw>'''
def date(x,y,w,align):
    return f'''    <PartText x="{x}" y="{y}" width="{w}" height="22">
      <Text align="{align}"><Font family="outfit_medium" size="15" color="{GREY}"><Template>%s %s. %s<Parameter expression="[DAY_OF_WEEK_S]" /><Parameter expression="[DAY]" /><Parameter expression="[MONTH_S]" /></Template></Font></Text>
    </PartText>'''
def clocks(fn):
    return f'''    <ListConfiguration id="schrift">
{nl.join(f'      <ListOption id="{i}">{nl}{fn(f)}{nl}      </ListOption>' for i,f in enumerate(FONTS))}
    </ListConfiguration>'''
def wt(f): return ' weight="BOLD"' if f[1]=="SYNC_TO_DEVICE" else ''
def line_clock(y,h,scale):
    def fn(f):
        s=round(f[3]*scale)
        return f'''        <DigitalClock x="25" y="{y}" width="400" height="{h}">
          <TimeText format="hh" hourFormat="SYNC_TO_DEVICE" align="END" x="0" y="0" width="195" height="{h}" alpha="255"><Font family="{f[1]}" size="{s}"{wt(f)} color="#FFFFFFFF" /></TimeText>
          <TimeText format="mm" align="START" x="205" y="0" width="195" height="{h}" alpha="255"><Font family="{f[2]}" size="{s}" color="{ACC}" /></TimeText>
        </DigitalClock>'''
    return fn
def ask(x,y,s,filled):
    img=f'<PartImage x="{round(s*0.2)}" y="{round(s*0.2)}" width="{round(s*0.6)}" height="{round(s*0.6)}" tintColor="{"#FF000000" if filled else ACC}"><Image resource="[COMPLICATION.MONOCHROMATIC_IMAGE]" /></PartImage>'
    bgd=f'<PartDraw x="0" y="0" width="{s}" height="{s}"><Ellipse x="0" y="0" width="{s}" height="{s}"><Fill color="{ACC}" /></Ellipse></PartDraw>' if filled else ''
    return f'''
    <ComplicationSlot slotId="6" displayName="s_taste" supportedTypes="MONOCHROMATIC_IMAGE SHORT_TEXT EMPTY" x="{x}" y="{y}" width="{s}" height="{s}" isCustomizable="TRUE">
      {policy("AskComplication","MONOCHROMATIC_IMAGE","WATCH_BATTERY")}
      <BoundingOval x="0" y="0" width="{s}" height="{s}" />
      <Complication type="MONOCHROMATIC_IMAGE">
          {bgd}
          {img}
      </Complication>
      <Complication type="SHORT_TEXT">
          {bgd}
          {txt(0,round(s*0.22),s,round(s*0.56),round(s*0.4),"#FF000000" if filled else ACC,"[COMPLICATION.TEXT]","outfit_semibold")}
      </Complication>
    </ComplicationSlot>'''
def small(slot,name,x,y,w,prov):
    body=txt(0,0,w,16,12,GREY,"[COMPLICATION.TITLE]")+"\n          "+txt(0,15,w,26,20,"#FFFFFFFF","[COMPLICATION.TEXT]","outfit_semibold")
    return f'''
    <ComplicationSlot slotId="{slot}" displayName="{name}" supportedTypes="SHORT_TEXT RANGED_VALUE EMPTY" x="{x}" y="{y}" width="{w}" height="42" isCustomizable="TRUE">
      {policy(prov,"SHORT_TEXT")}
      <BoundingRoundBox x="0" y="0" width="{w}" height="42" cornerRadius="12" />
      <Complication type="SHORT_TEXT">
          {body}
      </Complication>
      <Complication type="RANGED_VALUE">
          {body}
      </Complication>
    </ComplicationSlot>'''
TAIL='''
  </Scene>
</WatchFace>
'''
# ================= A: Große Zahlen
RD=432; RT=4
def face_a():
    def ring(color):
        return f'''<PartDraw x="0" y="0" width="450" height="450">
            <Arc centerX="225" centerY="225" width="{RD}" height="{RD}" startAngle="0" endAngle="360"><Transform target="endAngle" value="{FRC} * 360" /><Stroke color="{color}" thickness="{RT}" cap="ROUND" /></Arc>
          </PartDraw>
          <PartDraw x="0" y="0" width="450" height="450" pivotX="0.5" pivotY="0.5" angle="0">
            <Transform target="angle" value="{FRC} * 360" />
            <Ellipse x="218" y="2" width="14" height="14"><Fill color="{color}" /></Ellipse>
          </PartDraw>'''
    def row(slot,name,y,color,prov):
        body=f'''<PartDraw x="0" y="0" width="170" height="48"><RoundRectangle x="0" y="5" width="4" height="38" cornerRadiusX="2" cornerRadiusY="2"><Fill color="{color}" /></RoundRectangle></PartDraw>
          {txt(16,2,150,18,13,GREY,"[COMPLICATION.TITLE]","outfit_medium","START")}
          {txt(16,18,150,30,26,"#FFFFFFFF","[COMPLICATION.TEXT]","outfit_semibold","START")}'''
        return f'''
    <ComplicationSlot slotId="{slot}" displayName="{name}" supportedTypes="SHORT_TEXT RANGED_VALUE EMPTY" x="226" y="{y}" width="170" height="48" isCustomizable="TRUE">
      {policy(prov,"SHORT_TEXT")}
      <BoundingRoundBox x="0" y="0" width="170" height="48" cornerRadius="12" />
      <Complication type="SHORT_TEXT">
          {body}
      </Complication>
      <Complication type="RANGED_VALUE">
          {body}
      </Complication>
    </ComplicationSlot>'''
    def clk(f):
        return f'''        <DigitalClock x="14" y="76" width="190" height="280">
          <TimeText format="hh" hourFormat="SYNC_TO_DEVICE" align="END" x="0" y="0" width="190" height="146" alpha="255"><Font family="{f[1]}" size="{f[3]}"{wt(f)} color="#FFFFFFFF" /></TimeText>
          <TimeText format="mm" align="END" x="0" y="130" width="190" height="146" alpha="255"><Font family="{f[2]}" size="{f[3]}" color="{ACC}" /></TimeText>
        </DigitalClock>'''
    return head(0)+f'''
    <PartDraw x="0" y="0" width="450" height="450"><Arc centerX="225" centerY="225" width="{RD}" height="{RD}" startAngle="0" endAngle="360"><Stroke color="#1CFFFFFF" thickness="{RT}" /></Arc></PartDraw>
{date(226,92,170,"START")}
{clocks(clk)}
    <ComplicationSlot slotId="0" displayName="s_ring" supportedTypes="RANGED_VALUE EMPTY" x="0" y="0" width="450" height="450" isCustomizable="TRUE">
      {policy("FormComplication","RANGED_VALUE","WATCH_BATTERY","RANGED_VALUE")}
      <BoundingArc centerX="225" centerY="225" width="{RD}" height="{RD}" thickness="30" startAngle="0" endAngle="360" />
      <Complication type="RANGED_VALUE">
          {cond(ring)}
      </Complication>
    </ComplicationSlot>
{row(1,"s_z1",124,ACC,"FormComplication")}
{row(2,"s_z2",176,BLUE,"EnergyComplication")}
{row(3,"s_z3",228,ORANGE,"StrainComplication")}
{row(4,"s_z4",280,"#FFFFFFFF","NowComplication")}
    <ComplicationSlot slotId="5" displayName="s_coach" supportedTypes="LONG_TEXT SHORT_TEXT EMPTY" x="72" y="352" width="306" height="28" isCustomizable="TRUE">
      {policy("CoachComplication","LONG_TEXT","NEXT_EVENT","LONG_TEXT")}
      <BoundingRoundBox x="0" y="0" width="306" height="28" cornerRadius="14" />
      <Complication type="LONG_TEXT">
          {txt(0,2,306,24,17,"#FFFFFFFF","[COMPLICATION.TITLE]")}
      </Complication>
      <Complication type="SHORT_TEXT">
          {txt(0,2,306,24,17,"#FFFFFFFF","[COMPLICATION.TEXT]")}
      </Complication>
    </ComplicationSlot>{ask(203,384,44,False)}'''+TAIL
# ================= B: Ringe
RINGS=[(213,"s_r1","FormComplication",None,150),(197,"s_r2","EnergyComplication",BLUE,225),(181,"s_r3","StrainComplication",ORANGE,300)]
def face_b():
    def ringslot(i,r,name,prov,color,lx):
        d=2*r
        def draw(c): return f'''<PartDraw x="0" y="0" width="450" height="450" pivotX="0.5" pivotY="0.5" angle="225">
            <Arc centerX="225" centerY="225" width="{d}" height="{d}" startAngle="0" endAngle="270"><Transform target="endAngle" value="{FRC} * 270" /><Stroke color="{c}" thickness="11" cap="ROUND" /></Arc>
          </PartDraw>
          <PartDraw x="{lx-24}" y="299" width="12" height="12"><Ellipse x="0" y="0" width="12" height="12"><Fill color="{c}" /></Ellipse></PartDraw>'''
        lab=txt(lx-8,292,56,26,21,"#FFFFFFFF","[COMPLICATION.TEXT]","outfit_semibold","START")+"\n          "+txt(lx-36,317,72,16,11,GREY,"[COMPLICATION.TITLE]")
        return f'''
    <ComplicationSlot slotId="{i}" displayName="{name}" supportedTypes="RANGED_VALUE EMPTY" x="0" y="0" width="450" height="450" isCustomizable="TRUE">
      {policy(prov,"RANGED_VALUE","WATCH_BATTERY","RANGED_VALUE")}
      <BoundingArc centerX="225" centerY="225" width="{d}" height="{d}" thickness="14" startAngle="0" endAngle="360" />
      <Complication type="RANGED_VALUE">
          {cond(draw) if color is None else draw(color)}
          {lab}
      </Complication>
    </ComplicationSlot>'''
    tracks="\n".join(f'      <Arc centerX="225" centerY="225" width="{2*r}" height="{2*r}" startAngle="0" endAngle="270"><Stroke color="#1AFFFFFF" thickness="11" cap="ROUND" /></Arc>' for r,*_ in RINGS)
    return head(4)+f'''
    <PartDraw x="0" y="0" width="450" height="450" pivotX="0.5" pivotY="0.5" angle="225">
{tracks}
    </PartDraw>
{date(125,100,200,"CENTER")}
{clocks(line_clock(118,112,104/136))}
{"".join(ringslot(i,*x) for i,x in enumerate(RINGS))}
    <ComplicationSlot slotId="5" displayName="s_coach" supportedTypes="LONG_TEXT SHORT_TEXT EMPTY" x="80" y="226" width="290" height="48" isCustomizable="TRUE">
      {policy("CoachComplication","LONG_TEXT","NEXT_EVENT","LONG_TEXT")}
      <BoundingRoundBox x="0" y="0" width="290" height="48" cornerRadius="14" />
      <Complication type="LONG_TEXT">
          {txt(0,0,290,24,17,"#FFFFFFFF","[COMPLICATION.TITLE]","outfit_semibold")}
          {txt(0,24,290,22,14,GREY,"[COMPLICATION.TEXT]")}
      </Complication>
      <Complication type="SHORT_TEXT">
          {txt(0,10,290,28,19,"#FFFFFFFF","[COMPLICATION.TEXT]","outfit_semibold")}
      </Complication>
    </ComplicationSlot>{small(4,"s_oben",170,54,110,"NowComplication")}{ask(201,350,48,True)}'''+TAIL
# ================= C: Karten
CARDS=[(1,"s_k1",64,208,157,"FormComplication",None),(2,"s_k2",229,208,157,"EnergyComplication",BLUE),(3,"s_k3",86,292,135,"StrainComplication",ORANGE),(4,"s_k4",229,292,135,"StepsComplication","#FF4DD8E6")]
def face_c():
    def card(slot,name,x,y,w,prov,color):
        bg=f'<PartDraw x="0" y="0" width="{w}" height="76"><RoundRectangle x="0" y="0" width="{w}" height="76" cornerRadiusX="22" cornerRadiusY="22"><Fill color="#17FFFFFF" /></RoundRectangle><RoundRectangle x="16" y="62" width="{w-32}" height="4" cornerRadiusX="2" cornerRadiusY="2"><Fill color="#28FFFFFF" /></RoundRectangle></PartDraw>'
        bg0=f'<PartDraw x="0" y="0" width="{w}" height="76"><RoundRectangle x="0" y="0" width="{w}" height="76" cornerRadiusX="22" cornerRadiusY="22"><Fill color="#17FFFFFF" /></RoundRectangle></PartDraw>'
        def bar(c): return f'<PartDraw x="16" y="62" width="{w-32}" height="4"><RoundRectangle x="0" y="0" width="{w-32}" height="4" cornerRadiusX="2" cornerRadiusY="2"><Transform target="width" value="{FRC} * {w-32}" /><Fill color="{c}" /></RoundRectangle></PartDraw>'
        lab=txt(16,9,w-32,20,13,GREY,"[COMPLICATION.TITLE]","outfit_medium","START")+"\n          "+txt(16,28,w-32,32,27,"#FFFFFFFF","[COMPLICATION.TEXT]","outfit_semibold","START")
        return f'''
    <ComplicationSlot slotId="{slot}" displayName="{name}" supportedTypes="RANGED_VALUE SHORT_TEXT EMPTY" x="{x}" y="{y}" width="{w}" height="76" isCustomizable="TRUE">
      {policy(prov,"RANGED_VALUE")}
      <BoundingRoundBox x="0" y="0" width="{w}" height="76" cornerRadius="22" />
      <Complication type="RANGED_VALUE">
          {bg}
          {cond(bar) if color is None else bar(color)}
          {lab}
      </Complication>
      <Complication type="SHORT_TEXT">
          {bg0}
          {lab}
      </Complication>
    </ComplicationSlot>'''
    return head(6)+f'''
    <PartDraw x="70" y="152" width="310" height="44"><RoundRectangle x="0" y="0" width="310" height="44" cornerRadiusX="22" cornerRadiusY="22"><Fill color="#17FFFFFF" /></RoundRectangle></PartDraw>
{date(125,42,200,"CENTER")}
{clocks(line_clock(58,94,84/136))}
{"".join(card(*c) for c in CARDS)}
    <ComplicationSlot slotId="5" displayName="s_coach" supportedTypes="LONG_TEXT SHORT_TEXT EMPTY" x="112" y="152" width="258" height="44" isCustomizable="TRUE">
      {policy("CoachComplication","LONG_TEXT","NEXT_EVENT","LONG_TEXT")}
      <BoundingRoundBox x="0" y="0" width="258" height="44" cornerRadius="22" />
      <Complication type="LONG_TEXT">
          {txt(0,10,250,24,16,"#FFFFFFFF","[COMPLICATION.TITLE]","outfit_medium","START")}
      </Complication>
      <Complication type="SHORT_TEXT">
          {txt(0,10,250,24,16,"#FFFFFFFF","[COMPLICATION.TEXT]","outfit_medium","START")}
      </Complication>
    </ComplicationSlot>{small(0,"s_unten",165,376,120,"NowComplication")}{ask(76,156,36,False)}'''+TAIL
# ================= Vorschau
K=3; S=450*K
def f(n,sz): return ImageFont.truetype(f'zifferblatt/src/main/res/font/outfit_{n}.ttf',int(sz*K*0.93))
A=(95,212,160); Bc=(111,168,255); Oc=(242,181,68); G=(154,164,174); Wc=(255,255,255); Tq=(77,216,230)
def canvas(bg):
    im=Image.new('RGB',(S,S),bg); g=Image.new('L',(S,S),0); gd=ImageDraw.Draw(g)
    for i in range(60,0,-1):
        r=300*K*i/60; gd.ellipse([225*K-r,160*K-r,225*K+r,160*K+r],fill=int(36*(1-i/60)))
    im=Image.composite(Image.new('RGB',(S,S),(255,255,255)),im,g); return im,ImageDraw.Draw(im,'RGBA')
def T(d,x,y,s,fn,sz,col,an='mm'): d.text((x*K,y*K),s,font=f(fn,sz),fill=col,anchor=an)
def spark(d,cx,cy,rr,col):
    q=rr*0.15; d.polygon([(cx*K,(cy-rr)*K),((cx+q)*K,(cy-q)*K),((cx+rr)*K,cy*K),((cx+q)*K,(cy+q)*K),(cx*K,(cy+rr)*K),((cx-q)*K,(cy+q)*K),((cx-rr)*K,cy*K),((cx-q)*K,(cy-q)*K)],fill=col)
def arc(d,r,a0,a1,col,th,caps=True):
    d.arc([(225-r-th/2)*K,(225-r-th/2)*K,(225+r+th/2)*K,(225+r+th/2)*K],a0-90,a1-90,fill=col,width=int(th*K))
    if caps:
        for a in (a0,a1):
            x=225+r*math.sin(math.radians(a)); y=225-r*math.cos(math.radians(a)); d.ellipse([(x-th/2)*K,(y-th/2)*K,(x+th/2)*K,(y+th/2)*K],fill=col)
def fin(im,name):
    im=im.resize((450,450),Image.LANCZOS); m=Image.new('L',(450,450),0); ImageDraw.Draw(m).ellipse([0,0,450,450],fill=255); o=Image.new('RGB',(450,450),'black'); o.paste(im,mask=m)
    os.makedirs(f'zifferblatt/src/{name}/res/drawable-nodpi',exist_ok=True); o.save(f'zifferblatt/src/{name}/res/drawable-nodpi/preview.png'); return o
def prev_a():
    im,d=canvas((10,22,34)); arc(d,RD/2,0,360,(255,255,255,28),RT,False); arc(d,RD/2,0,302,A,RT)
    x=225+RD/2*math.sin(math.radians(302)); y=225-RD/2*math.cos(math.radians(302)); d.ellipse([(x-7)*K,(y-7)*K,(x+7)*K,(y+7)*K],fill=A)
    T(d,204,149,'10','semibold',136,Wc,'rm'); T(d,204,279,'08','light',136,A,'rm'); T(d,226,103,'Di 15. Dez','medium',15,G,'lm')
    for i,(l,v,c) in enumerate((('Form','84',A),('Energie','71',Bc),('Belastung','9,4',Oc),('fehlen','3,2k',Wc))):
        y0=124+i*52; d.rounded_rectangle([226*K,(y0+5)*K,230*K,(y0+43)*K],radius=2*K,fill=c); T(d,242,y0+11,l,'medium',13,G,'lm'); T(d,242,y0+33,v,'semibold',26,Wc,'lm')
    T(d,225,366,'Guter Tag fürs Training','medium',17,Wc); spark(d,225,404,15,A); return fin(im,'zahlen')
def prev_b():
    im,d=canvas((28,16,48))
    for (r,_,_,_,lx),fr,c,v,l in zip(RINGS,(.84,.71,.45),(A,Bc,Oc),('84','71','9,4'),('Form','Energie','Belastung')):
        arc(d,r,225,495,(255,255,255,26),11); arc(d,r,225,225+270*fr,c,11)
        d.ellipse([(lx-24)*K,299*K,(lx-12)*K,311*K],fill=c); T(d,lx-8,305,v,'semibold',21,Wc,'lm'); T(d,lx,325,l,'medium',11,G)
    T(d,225,74,'fehlen 3,2k','medium',14,G); T(d,225,111,'Di 15. Dez','medium',15,G); T(d,220,174,'10','semibold',104,Wc,'rm'); T(d,230,174,'08','light',104,A,'lm')
    T(d,225,238,'Guter Tag fürs Training','semibold',17,Wc); T(d,225,261,'Belastungsziel 10–14','medium',14,G)
    d.ellipse([201*K,350*K,249*K,398*K],fill=A); spark(d,225,374,14,(0,0,0)); return fin(im,'ringe')
def prev_c():
    im,d=canvas((6,38,46)); T(d,225,53,'Di 15. Dez','medium',15,G); T(d,220,105,'10','semibold',84,Wc,'rm'); T(d,230,105,'08','light',84,A,'lm')
    d.rounded_rectangle([70*K,152*K,380*K,196*K],radius=22*K,fill=(255,255,255,23)); spark(d,94,174,11,A); T(d,112,174,'Guter Tag fürs Training','medium',16,Wc,'lm')
    for (_,_,x0,y0,w,_,_),l,v,fr,c in zip(CARDS,('Form','Energie','Belastung','Schritte'),('84','71','9,4','6,8k'),(.84,.71,.45,.68),(A,Bc,Oc,Tq)):
        d.rounded_rectangle([x0*K,y0*K,(x0+w)*K,(y0+76)*K],radius=22*K,fill=(255,255,255,23)); T(d,x0+16,y0+19,l,'medium',13,G,'lm'); T(d,x0+16,y0+44,v,'semibold',27,Wc,'lm')
        d.rounded_rectangle([(x0+16)*K,(y0+62)*K,(x0+w-16)*K,(y0+66)*K],radius=2*K,fill=(255,255,255,40)); d.rounded_rectangle([(x0+16)*K,(y0+62)*K,(x0+16+(w-32)*fr)*K,(y0+66)*K],radius=2*K,fill=c)
    T(d,225,384,'fehlen','medium',12,G); T(d,225,404,'3,2k','semibold',20,Wc); return fin(im,'karten')
out=Image.new('RGB',(490,1500),(18,18,18)); dd=ImageDraw.Draw(out); ff=ImageFont.truetype('zifferblatt/src/main/res/font/outfit_semibold.ttf',26)
for i,(name,title,xml,pv) in enumerate((('zahlen','Zahlen',face_a(),prev_a),('ringe','Ringe',face_b(),prev_b),('karten','Karten',face_c(),prev_c))):
    os.makedirs(f'zifferblatt/src/{name}/res/raw',exist_ok=True); os.makedirs(f'zifferblatt/src/{name}/res/values',exist_ok=True)
    open(f'zifferblatt/src/{name}/res/raw/watchface.xml','w').write(xml)
    open(f'zifferblatt/src/{name}/res/values/name.xml','w').write(f'<?xml version="1.0" encoding="utf-8"?>\n<resources>\n    <string name="app_name">Fitness Coach {title}</string>\n</resources>\n')
    dd.text((20,12+i*500),title,font=ff,fill='white'); out.paste(pv(),(20,46+i*500))
out.save('/home/claude/apk/Zifferblatt-Vorschau.png')
