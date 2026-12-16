# Erzeugt die drei Zifferblätter (Zahlen, Ringe, Karten) samt Vorschau. Aufruf im Projektordner: python3 zifferblatt/gen.py
import math, os
from PIL import Image, ImageDraw, ImageFont
P='com.grabermusik.fitness/com.grabermusik.fitness.'
ACC='[CONFIGURATION.akzent.0]'
FR='(([COMPLICATION.RANGED_VALUE_VALUE] - [COMPLICATION.RANGED_VALUE_MIN]) * 1.0) / ([COMPLICATION.RANGED_VALUE_MAX] - [COMPLICATION.RANGED_VALUE_MIN] + 0.0001)'
FRC=f'clamp({FR}, 0.02, 1)'
ACCS=[("c_gruen","#FF5FD4A0"),("c_blau","#FF6FA8FF"),("c_orange","#FFF2B544"),("c_pink","#FFFF6FA5"),("c_violett","#FFB08CFF"),("c_weiss","#FFFFFFFF"),("c_rot","#FFFF6B5E"),("c_tuerkis","#FF4DD8E6"),("c_gelb","#FFFFE066"),("c_limette","#FFB6F23C")]
BGS=[("b_nacht","#FF0A1622"),("b_schwarz","#FF000000"),("b_wald","#FF0C2A1E"),("b_wein","#FF331018"),("b_aubergine","#FF1C1030"),("b_anthrazit","#FF202327"),("b_ozean","#FF06262E"),("b_kaffee","#FF2E1D10")]
FONTS=[("f_outfit","outfit_semibold","outfit_light",136),("f_rajdhani","rajdhani_semibold","rajdhani_light",152),("f_bebas","bebas","bebas",156),("f_orbitron","orbitron_bold","orbitron_regular",84),("f_playfair","playfair_bold","playfair_regular",122),("f_system","SYNC_TO_DEVICE","SYNC_TO_DEVICE",128)]
BLUE="#FF6FA8FF"; ORANGE="#FFF2B544"; GREY="#FF9AA4AE"; nl="\n"
def txt(x,y,w,h,size,color,expr,fam="outfit_medium",align="CENTER",extra=""):
    return f'<PartText x="{x}" y="{y}" width="{w}" height="{h}"><Text align="{align}" ellipsis="TRUE"{extra}><Font family="{fam}" size="{size}" color="{color}"><Template>%s<Parameter expression="{expr}" /></Template></Font></Text></PartText>'
def cond(fn):
    # Farbe nach Bewertung wurde auf der Uhr nicht gezeichnet – darum die Akzentfarbe
    return fn(ACC)
def cond_old(fn):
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
def line_clock(y,h,scale,light=False):
    def fn(f):
        s=round(f[3]*scale)
        if light: f=(f[0],f[2],f[2],f[3])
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
RD=402; RT=8
def face_a():
    def ring(color):
        return f'''<PartDraw x="0" y="0" width="450" height="450">
            <Arc centerX="225" centerY="225" width="{RD}" height="{RD}" startAngle="0" endAngle="360"><Transform target="endAngle" value="{FRC} * 360" /><Stroke color="{color}" thickness="{RT}" cap="ROUND" /></Arc>
          </PartDraw>
          <PartDraw x="0" y="0" width="450" height="450" pivotX="0.5" pivotY="0.5" angle="0">
            <Transform target="angle" value="{FRC} * 360" />
            <Ellipse x="216" y="15" width="18" height="18"><Fill color="{color}" /></Ellipse>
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
    <PartDraw x="0" y="0" width="450" height="450"><Arc centerX="225" centerY="225" width="{RD}" height="{RD}" startAngle="0" endAngle="360"><Stroke color="#33FFFFFF" thickness="{RT}" /></Arc></PartDraw>
{date(226,92,170,"START")}
{clocks(clk)}
    <ComplicationSlot slotId="0" displayName="s_ring" supportedTypes="RANGED_VALUE EMPTY" x="0" y="0" width="450" height="450" isCustomizable="TRUE">
      {policy("FormComplication","RANGED_VALUE","WATCH_BATTERY","RANGED_VALUE")}
      <BoundingArc centerX="225" centerY="225" width="{RD}" height="{RD}" thickness="30" startAngle="1" endAngle="359" />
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
RINGS=[(198,"s_r1","FormComplication",None,150),(182,"s_r2","EnergyComplication",BLUE,225),(166,"s_r3","StrainComplication",ORANGE,300)]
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
      <BoundingArc centerX="225" centerY="225" width="{d}" height="{d}" thickness="14" startAngle="1" endAngle="359" />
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

# ================= D: Analog
def ringdial(slot,name,cx,cy,prov,color):
    s=92
    def draw(c): return f'<PartDraw x="0" y="0" width="{s}" height="{s}"><Arc centerX="46" centerY="46" width="84" height="84" startAngle="0" endAngle="360"><Stroke color="#22FFFFFF" thickness="6" /></Arc><Arc centerX="46" centerY="46" width="84" height="84" startAngle="0" endAngle="360"><Transform target="endAngle" value="{FRC} * 360" /><Stroke color="{c}" thickness="6" cap="ROUND" /></Arc></PartDraw>'
    lab=txt(8,22,76,32,26,"#FFFFFFFF","[COMPLICATION.TEXT]","outfit_semibold")+"\n          "+txt(12,53,68,16,11,GREY,"[COMPLICATION.TITLE]")
    return f'''
    <ComplicationSlot slotId="{slot}" displayName="{name}" supportedTypes="RANGED_VALUE SHORT_TEXT EMPTY" x="{cx-46}" y="{cy-46}" width="{s}" height="{s}" isCustomizable="TRUE">
      {policy(prov,"RANGED_VALUE")}
      <BoundingOval x="0" y="0" width="{s}" height="{s}" />
      <Complication type="RANGED_VALUE">
          {cond(draw) if color is None else draw(color)}
          {lab}
      </Complication>
      <Complication type="SHORT_TEXT">
          <PartDraw x="0" y="0" width="{s}" height="{s}"><Arc centerX="46" centerY="46" width="84" height="84" startAngle="0" endAngle="360"><Stroke color="#22FFFFFF" thickness="6" /></Arc></PartDraw>
          {lab}
      </Complication>
    </ComplicationSlot>'''
def coachline(x,y,w,size=16):
    return f'''
    <ComplicationSlot slotId="5" displayName="s_coach" supportedTypes="LONG_TEXT SHORT_TEXT EMPTY" x="{x}" y="{y}" width="{w}" height="28" isCustomizable="TRUE">
      {policy("CoachComplication","LONG_TEXT","NEXT_EVENT","LONG_TEXT")}
      <BoundingRoundBox x="0" y="0" width="{w}" height="28" cornerRadius="14" />
      <Complication type="LONG_TEXT">
          {txt(0,2,w,24,size,"#FFFFFFFF","[COMPLICATION.TITLE]")}
      </Complication>
      <Complication type="SHORT_TEXT">
          {txt(0,2,w,24,size,"#FFFFFFFF","[COMPLICATION.TEXT]")}
      </Complication>
    </ComplicationSlot>'''
def face_d():
    ticks=[]
    for i in range(60):
        a=math.radians(i*6); big=i%5==0; r0=204; r1=186 if big else 197
        col=ACC if i==0 else ("#CCFFFFFF" if big else "#44FFFFFF")
        ticks.append(f'      <Line startX="{225+r0*math.sin(a):.1f}" startY="{225-r0*math.cos(a):.1f}" endX="{225+r1*math.sin(a):.1f}" endY="{225-r1*math.cos(a):.1f}"><Stroke color="{col}" thickness="{4 if big else 2}" cap="ROUND" /></Line>')
    fontcfg='    <ListConfiguration id="schrift" displayName="schrift" defaultValue="0">\n'+nl.join(f'      <ListOption id="{i}" displayName="{f[0]}" />' for i,f in enumerate(FONTS))+'\n    </ListConfiguration>\n'
    h=head(5); assert fontcfg in h
    return h.replace(fontcfg,'')+f'''
    <PartDraw x="0" y="0" width="450" height="450">
{nl.join(ticks)}
    </PartDraw>
{date(125,74,200,"CENTER")}
{ringdial(1,"s_d1",120,232,"FormComplication",None)}{ringdial(2,"s_d2",330,232,"EnergyComplication",BLUE)}{ringdial(3,"s_d3",225,330,"StrainComplication",ORANGE)}{coachline(105,98,240,15)}{ask(205,128,40,False)}
    <AnalogClock x="0" y="0" width="450" height="450">
      <HourHand resource="hand_hour" x="213" y="95" width="24" height="150" pivotX="0.5" pivotY="0.8667" />
      <MinuteHand resource="hand_minute" x="217" y="35" width="16" height="210" pivotX="0.5" pivotY="0.9048" />
      <SecondHand resource="hand_second" x="222" y="25" width="6" height="230" pivotX="0.5" pivotY="0.8696" tintColor="{ACC}">
        <Variant mode="AMBIENT" target="alpha" value="0" />
        <Sweep frequency="15" />
      </SecondHand>
    </AnalogClock>
    <PartDraw x="213" y="213" width="24" height="24"><Ellipse x="0" y="0" width="24" height="24"><Fill color="{ACC}" /></Ellipse><Ellipse x="8" y="8" width="8" height="8"><Fill color="#FF000000" /></Ellipse></PartDraw>'''+TAIL
# ================= E: Minimal
def face_e():
    def bar(c): return f'<PartDraw x="0" y="0" width="200" height="4"><RoundRectangle x="0" y="0" width="200" height="4" cornerRadiusX="2" cornerRadiusY="2"><Transform target="width" value="{FRC} * 200" /><Fill color="{c}" /></RoundRectangle></PartDraw>'
    return head(1)+f'''
{date(125,96,200,"CENTER")}
{clocks(line_clock(118,130,1.02,True))}
    <ComplicationSlot slotId="5" displayName="s_coach" supportedTypes="LONG_TEXT SHORT_TEXT EMPTY" x="70" y="252" width="310" height="50" isCustomizable="TRUE">
      {policy("CoachComplication","LONG_TEXT","NEXT_EVENT","LONG_TEXT")}
      <BoundingRoundBox x="0" y="0" width="310" height="50" cornerRadius="14" />
      <Complication type="LONG_TEXT">
          {txt(0,0,310,26,18,ACC,"[COMPLICATION.TITLE]")}
          {txt(0,26,310,22,14,GREY,"[COMPLICATION.TEXT]")}
      </Complication>
      <Complication type="SHORT_TEXT">
          {txt(0,10,310,28,19,ACC,"[COMPLICATION.TEXT]")}
      </Complication>
    </ComplicationSlot>
    <ComplicationSlot slotId="1" displayName="s_balken" supportedTypes="RANGED_VALUE EMPTY" x="125" y="316" width="200" height="34" isCustomizable="TRUE">
      {policy("FormComplication","RANGED_VALUE","WATCH_BATTERY","RANGED_VALUE")}
      <BoundingRoundBox x="0" y="0" width="200" height="34" cornerRadius="10" />
      <Complication type="RANGED_VALUE">
          <PartDraw x="0" y="0" width="200" height="4"><RoundRectangle x="0" y="0" width="200" height="4" cornerRadiusX="2" cornerRadiusY="2"><Fill color="#28FFFFFF" /></RoundRectangle></PartDraw>
          {cond(bar)}
          <PartText x="0" y="10" width="200" height="22"><Text align="CENTER" ellipsis="TRUE"><Font family="outfit_medium" size="14" color="{GREY}"><Template>%s %s<Parameter expression="[COMPLICATION.TITLE]" /><Parameter expression="[COMPLICATION.TEXT]" /></Template></Font></Text></PartText>
      </Complication>
    </ComplicationSlot>{small(4,"s_oben",165,46,120,"NowComplication")}{ask(203,362,44,False)}'''+TAIL
# ================= F: Tacho
def face_f():
    def gauge(c): return f'''<PartDraw x="0" y="0" width="450" height="450" pivotX="0.5" pivotY="0.5" angle="270">
            <Arc centerX="225" centerY="225" width="384" height="384" startAngle="0" endAngle="180"><Transform target="endAngle" value="{FRC} * 180" /><Stroke color="{c}" thickness="16" cap="ROUND" /></Arc>
          </PartDraw>'''
    def pill(slot,name,x,prov,color):
        body=f'<PartDraw x="0" y="0" width="92" height="52"><RoundRectangle x="0" y="0" width="92" height="52" cornerRadiusX="18" cornerRadiusY="18"><Fill color="#17FFFFFF" /></RoundRectangle><Ellipse x="12" y="10" width="8" height="8"><Fill color="{color}" /></Ellipse></PartDraw>'+"\n          "+txt(24,5,62,18,12,GREY,"[COMPLICATION.TITLE]","outfit_medium","START")+"\n          "+txt(6,22,80,28,22,"#FFFFFFFF","[COMPLICATION.TEXT]","outfit_semibold")
        return f'''
    <ComplicationSlot slotId="{slot}" displayName="{name}" supportedTypes="SHORT_TEXT RANGED_VALUE EMPTY" x="{x}" y="304" width="92" height="52" isCustomizable="TRUE">
      {policy(prov,"SHORT_TEXT")}
      <BoundingRoundBox x="0" y="0" width="92" height="52" cornerRadius="18" />
      <Complication type="SHORT_TEXT">
          {body}
      </Complication>
      <Complication type="RANGED_VALUE">
          {body}
      </Complication>
    </ComplicationSlot>'''
    return head(5)+f'''
    <PartDraw x="0" y="0" width="450" height="450" pivotX="0.5" pivotY="0.5" angle="270">
      <Arc centerX="225" centerY="225" width="384" height="384" startAngle="0" endAngle="180"><Stroke color="#1AFFFFFF" thickness="16" cap="ROUND" /></Arc>
    </PartDraw>
    <ComplicationSlot slotId="0" displayName="s_tacho" supportedTypes="RANGED_VALUE EMPTY" x="0" y="0" width="450" height="450" isCustomizable="TRUE">
      {policy("FormComplication","RANGED_VALUE","WATCH_BATTERY","RANGED_VALUE")}
      <BoundingRoundBox x="155" y="50" width="140" height="84" cornerRadius="20" />
      <Complication type="RANGED_VALUE">
          {cond(gauge)}
          {txt(155,50,140,62,56,"#FFFFFFFF","[COMPLICATION.TEXT]","outfit_semibold")}
          {txt(155,112,140,20,14,GREY,"[COMPLICATION.TITLE]")}
      </Complication>
    </ComplicationSlot>
{date(125,140,200,"CENTER")}
{clocks(line_clock(158,104,92/136))}{coachline(75,266,300,16)}{pill(1,"s_p1",75,"EnergyComplication",BLUE)}{pill(2,"s_p2",179,"StrainComplication",ORANGE)}{pill(3,"s_p3",283,"NowComplication","#FFFFFFFF")}{ask(203,364,44,False)}'''+TAIL

# ================= G: Balken
def face_g():
    def barslot(slot,name,cx,prov,color):
        track='<RoundRectangle x="19" y="0" width="34" height="140" cornerRadiusX="17" cornerRadiusY="17"><Fill color="#17FFFFFF" /></RoundRectangle>'
        def fill(c): return f'<PartDraw x="19" y="0" width="34" height="140" pivotX="0.5" pivotY="0.5" angle="180"><RoundRectangle x="0" y="0" width="34" height="140" cornerRadiusX="17" cornerRadiusY="17"><Transform target="height" value="clamp({FR}, 0.25, 1) * 140" /><Fill color="{c}" /></RoundRectangle></PartDraw>'
        lab=txt(0,144,72,28,21,"#FFFFFFFF","[COMPLICATION.TEXT]","outfit_semibold")+"\n          "+txt(0,171,72,16,11,GREY,"[COMPLICATION.TITLE]")
        return f'''
    <ComplicationSlot slotId="{slot}" displayName="{name}" supportedTypes="RANGED_VALUE SHORT_TEXT EMPTY" x="{cx-36}" y="182" width="72" height="190" isCustomizable="TRUE">
      {policy(prov,"RANGED_VALUE")}
      <BoundingRoundBox x="0" y="0" width="72" height="190" cornerRadius="18" />
      <Complication type="RANGED_VALUE">
          <PartDraw x="0" y="0" width="72" height="140">{track}</PartDraw>
          {cond(fill) if color is None else fill(color)}
          {lab}
      </Complication>
      <Complication type="SHORT_TEXT">
          <PartDraw x="0" y="0" width="72" height="140">{track}</PartDraw>
          {lab}
      </Complication>
    </ComplicationSlot>'''
    return head(4)+f'''
{date(125,36,200,"CENTER")}
{clocks(line_clock(52,92,86/136))}{coachline(72,148,306,16)}{barslot(1,"s_b1",117,"FormComplication",None)}{barslot(2,"s_b2",189,"EnergyComplication",BLUE)}{barslot(3,"s_b3",261,"StrainComplication",ORANGE)}{barslot(4,"s_b4",333,"StepsComplication","#FF4DD8E6")}{ask(205,384,40,False)}'''+TAIL
# ================= H: Orbit
ORBITS=[(198,"s_r1","FormComplication",None,150),(180,"s_r2","EnergyComplication",BLUE,225),(162,"s_r3","StrainComplication",ORANGE,300)]
def face_h():
    def orbit(i,r,name,prov,color,lx):
        def draw(c): return f'''<PartDraw x="0" y="0" width="450" height="450">
            <Arc centerX="225" centerY="225" width="{2*r}" height="{2*r}" startAngle="0" endAngle="360"><Transform target="endAngle" value="{FRC} * 360" /><Stroke color="{c}" thickness="3" cap="ROUND" /></Arc>
          </PartDraw>
          <PartDraw x="0" y="0" width="450" height="450" pivotX="0.5" pivotY="0.5" angle="0">
            <Transform target="angle" value="{FRC} * 360" />
            <Ellipse x="216" y="{225-r-9}" width="18" height="18"><Fill color="{c}" /></Ellipse>
          </PartDraw>
          <PartDraw x="{lx-24}" y="299" width="12" height="12"><Ellipse x="0" y="0" width="12" height="12"><Fill color="{c}" /></Ellipse></PartDraw>'''
        lab=txt(lx-8,292,56,26,21,"#FFFFFFFF","[COMPLICATION.TEXT]","outfit_semibold","START")+"\n          "+txt(lx-36,317,72,16,11,GREY,"[COMPLICATION.TITLE]")
        return f'''
    <ComplicationSlot slotId="{i}" displayName="{name}" supportedTypes="RANGED_VALUE EMPTY" x="0" y="0" width="450" height="450" isCustomizable="TRUE">
      {policy(prov,"RANGED_VALUE","WATCH_BATTERY","RANGED_VALUE")}
      <BoundingArc centerX="225" centerY="225" width="{2*r}" height="{2*r}" thickness="16" startAngle="1" endAngle="359" />
      <Complication type="RANGED_VALUE">
          {cond(draw) if color is None else draw(color)}
          {lab}
      </Complication>
    </ComplicationSlot>'''
    tracks="\n".join(f'      <Arc centerX="225" centerY="225" width="{2*r}" height="{2*r}" startAngle="0" endAngle="360"><Stroke color="#24FFFFFF" thickness="2" /></Arc>' for r,*_ in ORBITS)
    return head(0)+f'''
    <PartDraw x="0" y="0" width="450" height="450">
{tracks}
    </PartDraw>
{date(125,104,200,"CENTER")}
{clocks(line_clock(122,108,98/136))}
{"".join(orbit(i,*x) for i,x in enumerate(ORBITS))}
    <ComplicationSlot slotId="5" displayName="s_coach" supportedTypes="LONG_TEXT SHORT_TEXT EMPTY" x="85" y="228" width="280" height="48" isCustomizable="TRUE">
      {policy("CoachComplication","LONG_TEXT","NEXT_EVENT","LONG_TEXT")}
      <BoundingRoundBox x="0" y="0" width="280" height="48" cornerRadius="14" />
      <Complication type="LONG_TEXT">
          {txt(0,0,280,24,17,"#FFFFFFFF","[COMPLICATION.TITLE]","outfit_semibold")}
          {txt(0,24,280,22,14,GREY,"[COMPLICATION.TEXT]")}
      </Complication>
      <Complication type="SHORT_TEXT">
          {txt(0,10,280,28,19,"#FFFFFFFF","[COMPLICATION.TEXT]","outfit_semibold")}
      </Complication>
    </ComplicationSlot>{small(4,"s_oben",170,62,110,"NowComplication")}{ask(203,346,44,False)}'''+TAIL
# ================= I: Segmente
def face_i():
    DASH='dashIntervals="14.2 7.58"'
    def seg(c): return f'<PartDraw x="0" y="0" width="450" height="450"><Arc centerX="225" centerY="225" width="392" height="392" startAngle="0" endAngle="360"><Transform target="endAngle" value="{FRC} * 360" /><Stroke color="{c}" thickness="20" {DASH} /></Arc></PartDraw>'
    def pill(slot,name,x,prov,color):
        body=f'<PartDraw x="0" y="0" width="92" height="52"><RoundRectangle x="0" y="0" width="92" height="52" cornerRadiusX="18" cornerRadiusY="18"><Fill color="#17FFFFFF" /></RoundRectangle><Ellipse x="12" y="10" width="8" height="8"><Fill color="{color}" /></Ellipse></PartDraw>'+"\n          "+txt(24,5,62,18,12,GREY,"[COMPLICATION.TITLE]","outfit_medium","START")+"\n          "+txt(6,22,80,28,22,"#FFFFFFFF","[COMPLICATION.TEXT]","outfit_semibold")
        return f'''
    <ComplicationSlot slotId="{slot}" displayName="{name}" supportedTypes="SHORT_TEXT RANGED_VALUE EMPTY" x="{x}" y="316" width="92" height="52" isCustomizable="TRUE">
      {policy(prov,"SHORT_TEXT")}
      <BoundingRoundBox x="0" y="0" width="92" height="52" cornerRadius="18" />
      <Complication type="SHORT_TEXT">
          {body}
      </Complication>
      <Complication type="RANGED_VALUE">
          {body}
      </Complication>
    </ComplicationSlot>'''
    return head(1)+f'''
    <PartDraw x="0" y="0" width="450" height="450"><Arc centerX="225" centerY="225" width="392" height="392" startAngle="0" endAngle="360"><Stroke color="#20FFFFFF" thickness="20" {DASH} /></Arc></PartDraw>
    <ComplicationSlot slotId="0" displayName="s_ring" supportedTypes="RANGED_VALUE EMPTY" x="0" y="0" width="450" height="450" isCustomizable="TRUE">
      {policy("FormComplication","RANGED_VALUE","WATCH_BATTERY","RANGED_VALUE")}
      <BoundingRoundBox x="170" y="52" width="110" height="66" cornerRadius="16" />
      <Complication type="RANGED_VALUE">
          {cond(seg)}
          {txt(170,52,110,44,38,"#FFFFFFFF","[COMPLICATION.TEXT]","outfit_semibold")}
          {txt(170,96,110,18,13,GREY,"[COMPLICATION.TITLE]")}
      </Complication>
    </ComplicationSlot>
{date(125,124,200,"CENTER")}
{clocks(line_clock(142,108,100/136))}
    <ComplicationSlot slotId="5" displayName="s_coach" supportedTypes="LONG_TEXT SHORT_TEXT EMPTY" x="80" y="254" width="290" height="48" isCustomizable="TRUE">
      {policy("CoachComplication","LONG_TEXT","NEXT_EVENT","LONG_TEXT")}
      <BoundingRoundBox x="0" y="0" width="290" height="48" cornerRadius="14" />
      <Complication type="LONG_TEXT">
          {txt(0,0,290,24,17,"#FFFFFFFF","[COMPLICATION.TITLE]","outfit_semibold")}
          {txt(0,24,290,22,14,GREY,"[COMPLICATION.TEXT]")}
      </Complication>
      <Complication type="SHORT_TEXT">
          {txt(0,10,290,28,19,"#FFFFFFFF","[COMPLICATION.TEXT]","outfit_semibold")}
      </Complication>
    </ComplicationSlot>{pill(1,"s_p1",127,"EnergyComplication",BLUE)}{pill(2,"s_p3",231,"StrainComplication",ORANGE)}{ask(205,372,36,False)}'''+TAIL
# Zeiger

# ================= J: Heute (wie die Startseite der App: Kalorienbogen, fünf Kreise)
HB=[(0,"s_h1","FormComplication"),(1,"s_h2","SleepComplication"),(2,"s_h3","ActivityComplication"),(3,"s_h4","PulseComplication"),(4,"s_h5","StressComplication")]
HX=[69,147,225,303,381]; HY=258; HD=70
def bubble(slot,name,cx,prov):
    w=HD+8; h=HD+24; o=4; r=HD//2
    circ=f'<PartDraw x="0" y="0" width="{w}" height="{h}"><Ellipse x="{o}" y="0" width="{HD}" height="{HD}"><Fill color="#24FFFFFF" /></Ellipse></PartDraw><PartDraw x="0" y="0" width="{w}" height="{h}"><Arc centerX="{o+r}" centerY="{r}" width="{HD-1}" height="{HD-1}" startAngle="0" endAngle="360"><Stroke color="#38FFFFFF" thickness="1.5" /></Arc></PartDraw>'
    ring=f'<PartDraw x="0" y="0" width="{w}" height="{h}"><Arc centerX="{o+r}" centerY="{r}" width="{HD-4}" height="{HD-4}" startAngle="0" endAngle="360"><Transform target="endAngle" value="{FRC} * 360" /><Stroke color="{ACC}" thickness="3" cap="ROUND" /></Arc></PartDraw>'
    val=txt(o,r-17,HD,32,24,"#FFFFFFFF","[COMPLICATION.TEXT]","outfit_medium")
    lab=txt(0,HD+3,w,19,13,"#FFDDE3E8","[COMPLICATION.TITLE]","outfit_medium")
    return f'''
    <ComplicationSlot slotId="{slot}" displayName="{name}" supportedTypes="RANGED_VALUE SHORT_TEXT EMPTY" x="{cx-w//2}" y="{HY-r}" width="{w}" height="{h}" isCustomizable="TRUE">
      {policy(prov,"RANGED_VALUE")}
      <BoundingOval x="{o}" y="0" width="{HD}" height="{HD}" />
      <Complication type="RANGED_VALUE">
          {circ}
          {ring}
          {val}
          {lab}
      </Complication>
      <Complication type="SHORT_TEXT">
          {circ}
          {val}
          {lab}
      </Complication>
    </ComplicationSlot>'''
def face_j():
    def clk(f):
        s=round(f[3]*0.62)
        return f'''        <DigitalClock x="25" y="96" width="400" height="{s+8}">
          <TimeText format="hh" hourFormat="SYNC_TO_DEVICE" align="END" x="0" y="0" width="195" height="{s+8}" alpha="255"><Font family="{f[1]}" size="{s}"{wt(f)} color="#FFFFFFFF" /></TimeText>
          <TimeText format="mm" align="START" x="205" y="0" width="195" height="{s+8}" alpha="255"><Font family="{f[2]}" size="{s}" color="#FFFFFFFF" /></TimeText>
        </DigitalClock>'''
    dots=''.join(f'<Ellipse x="{round(225+205*math.sin(math.radians(a))-3)}" y="{round(225-205*math.cos(math.radians(a))-3)}" width="6" height="6"><Fill color="#CCFFFFFF" /></Ellipse>' for a in (-36,-12,12,36))
    kcal=f'''
    <ComplicationSlot slotId="7" displayName="s_kcal" supportedTypes="RANGED_VALUE EMPTY" x="0" y="0" width="450" height="100" isCustomizable="TRUE">
      {policy("KcalComplication","RANGED_VALUE","STEP_COUNT","RANGED_VALUE")}
      <BoundingRoundBox x="60" y="0" width="330" height="100" cornerRadius="30" />
      <Complication type="RANGED_VALUE">
          <PartDraw x="0" y="0" width="450" height="450" pivotX="0.5" pivotY="0.5" angle="-60">
            <Arc centerX="225" centerY="225" width="388" height="388" startAngle="0" endAngle="120"><Stroke color="#B3FFFFFF" thickness="1.5" /></Arc>
          </PartDraw>
          <PartDraw x="0" y="0" width="450" height="450" pivotX="0.5" pivotY="0.5" angle="-60">
            <Arc centerX="225" centerY="225" width="388" height="388" startAngle="0" endAngle="120"><Transform target="endAngle" value="{FRC} * 120" /><Stroke color="#FFFFFFFF" thickness="5" cap="ROUND" /></Arc>
          </PartDraw>
          {txt(125,44,200,26,22,"#FFFFFFFF","[COMPLICATION.TEXT]","outfit_medium")}
          {txt(125,68,200,18,11,"#FFDDE3E8","[COMPLICATION.TITLE]","outfit_semibold")}
      </Complication>
    </ComplicationSlot>'''
    sky='''
    <PartDraw x="0" y="0" width="450" height="450">
      <Variant mode="AMBIENT" target="alpha" value="0" />
      <Ellipse x="-125" y="250" width="700" height="500"><Fill color="#00FFFFFF"><RadialGradient centerX="225" centerY="500" radius="330" colors="#44E8A27A #00E8A27A" positions="0.0 1.0" /></Fill></Ellipse>
    </PartDraw>'''
    return head(6)+sky+f'''
    <PartDraw x="0" y="0" width="450" height="450"><Variant mode="AMBIENT" target="alpha" value="0" />{dots}</PartDraw>
{clocks(clk)}
{date(100,180,250,"CENTER")}
{kcal}
{"".join(bubble(sl,n,x,p) for (sl,n,p),x in zip(HB,HX))}
{coachline(80,318,290,15)}{ask(203,354,44,False)}'''+TAIL
def hands():
    d0='zifferblatt/src/main/res/drawable-nodpi'; os.makedirs(d0,exist_ok=True)
    def hand(name,w,h,inset,bottom,hollow):
        k=4; im=Image.new('RGBA',(w*k,h*k),(0,0,0,0)); dr=ImageDraw.Draw(im)
        dr.rounded_rectangle([inset*k,0,(w-inset)*k-1,bottom*k],radius=(w-2*inset)*k//2,fill=(255,255,255,255))
        if hollow: dr.rounded_rectangle([(inset+4)*k,6*k,(w-inset-4)*k-1,(bottom-46)*k],radius=3*k,fill=(0,0,0,150))
        im.resize((w,h),Image.LANCZOS).save(f'{d0}/{name}.png')
    hand('hand_hour',24,150,5,140,True); hand('hand_minute',16,210,3,200,True); hand('hand_second',6,230,2,230,False)
hands()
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
def ringp(d,cx,cy,fr,c,v,l):
    d.arc([(cx-45)*K,(cy-45)*K,(cx+45)*K,(cy+45)*K],0,360,fill=(255,255,255,34),width=6*K); d.arc([(cx-45)*K,(cy-45)*K,(cx+45)*K,(cy+45)*K],-90,-90+360*fr,fill=c,width=6*K)
    T(d,cx,cy-8,v,'semibold',26,Wc); T(d,cx,cy+15,l,'medium',11,G)
def prev_d():
    im,d=canvas((32,35,39))
    for i in range(60):
        a=math.radians(i*6); big=i%5==0; r0=204; r1=186 if big else 197
        d.line([((225+r0*math.sin(a))*K,(225-r0*math.cos(a))*K),((225+r1*math.sin(a))*K,(225-r1*math.cos(a))*K)],fill=A if i==0 else ((255,255,255,204) if big else (255,255,255,68)),width=(4 if big else 2)*K)
    T(d,225,85,'Di 15. Dez','medium',15,G); T(d,225,112,'Guter Tag fürs Training','medium',15,Wc); spark(d,225,148,12,A)
    ringp(d,120,232,.84,A,'84','Form'); ringp(d,330,232,.71,Bc,'71','Energie'); ringp(d,225,330,.45,Oc,'9,4','Belastung')
    def hand(ang,l,w,col,tail=10):
        a=math.radians(ang); d.line([((225-tail*math.sin(a))*K,(225+tail*math.cos(a))*K),((225+l*math.sin(a))*K,(225-l*math.cos(a))*K)],fill=col,width=w*K)
    hand(304,130,14,Wc); hand(48,190,10,Wc); hand(192,200,3,A,30)
    d.ellipse([213*K,213*K,237*K,237*K],fill=A); d.ellipse([221*K,221*K,229*K,229*K],fill=(0,0,0)); return fin(im,'analog')
def prev_e():
    im,d=canvas((0,0,0)); T(d,225,56,'fehlen','medium',12,G); T(d,225,76,'3,2k','semibold',20,Wc); T(d,225,107,'Di 15. Dez','medium',15,G)
    T(d,220,183,'10','light',139,Wc,'rm'); T(d,230,183,'08','light',139,A,'lm')
    T(d,225,265,'Guter Tag fürs Training','medium',18,A); T(d,225,289,'Tagesform 84. Belastungsziel 10–14.','medium',14,G)
    d.rounded_rectangle([125*K,316*K,325*K,320*K],radius=2*K,fill=(255,255,255,40)); d.rounded_rectangle([125*K,316*K,(125+200*.84)*K,320*K],radius=2*K,fill=A)
    T(d,225,337,'Form 84','medium',14,G); spark(d,225,384,13,A); return fin(im,'minimal')
def prev_f():
    im,d=canvas((32,35,39)); arc(d,192,270,450,(255,255,255,26),16); arc(d,192,270,270+180*.84,A,16)
    T(d,225,80,'84','semibold',56,Wc); T(d,225,122,'Form','medium',14,G); T(d,225,151,'Di 15. Dez','medium',15,G)
    T(d,220,210,'10','semibold',92,Wc,'rm'); T(d,230,210,'08','light',92,A,'lm'); T(d,225,280,'Guter Tag fürs Training','medium',16,Wc)
    for x,l,v,c in ((75,'Energie','71',Bc),(179,'Last','9,4',Oc),(283,'fehlen','3,2k',Wc)):
        d.rounded_rectangle([x*K,304*K,(x+92)*K,356*K],radius=18*K,fill=(255,255,255,23)); d.ellipse([(x+12)*K,314*K,(x+20)*K,322*K],fill=c); T(d,x+24,318,l,'medium',12,G,'lm'); T(d,x+46,340,v,'semibold',22,Wc)
    spark(d,225,386,13,A); return fin(im,'tacho')
def prev_g():
    im,d=canvas((28,16,48)); T(d,225,47,'Di 15. Dez','medium',15,G); T(d,220,98,'10','semibold',86,Wc,'rm'); T(d,230,98,'08','light',86,A,'lm'); T(d,225,162,'Guter Tag fürs Training','medium',16,Wc)
    for cx,fr,c,v,l in ((117,.84,A,'84','Form'),(189,.71,Bc,'71','Energie'),(261,.45,Oc,'9,4','Belastung'),(333,.68,Tq,'6,8k','Schritte')):
        d.rounded_rectangle([(cx-17)*K,182*K,(cx+17)*K,322*K],radius=17*K,fill=(255,255,255,23)); d.rounded_rectangle([(cx-17)*K,(322-140*fr)*K,(cx+17)*K,322*K],radius=17*K,fill=c)
        T(d,cx,340,v,'semibold',21,Wc); T(d,cx,361,l,'medium',11,G)
    spark(d,225,404,12,A); return fin(im,'balken')
def prev_h():
    im,d=canvas((10,22,34))
    for (r,_,_,_,lx),fr,c,v,l in zip(ORBITS,(.84,.71,.45),(A,Bc,Oc),('84','71','9,4'),('Form','Energie','Belastung')):
        arc(d,r,0,360,(255,255,255,36),2,False); arc(d,r,0,360*fr,c,3,False)
        x=225+r*math.sin(math.radians(360*fr)); y=225-r*math.cos(math.radians(360*fr)); d.ellipse([(x-9)*K,(y-9)*K,(x+9)*K,(y+9)*K],fill=c)
        d.ellipse([(lx-24)*K,299*K,(lx-12)*K,311*K],fill=c); T(d,lx-8,305,v,'semibold',21,Wc,'lm'); T(d,lx,325,l,'medium',11,G)
    T(d,225,70,'fehlen','medium',12,G); T(d,225,89,'3,2k','semibold',20,Wc); T(d,225,115,'Di 15. Dez','medium',15,G); T(d,220,176,'10','semibold',98,Wc,'rm'); T(d,230,176,'08','light',98,A,'lm')
    T(d,225,240,'Guter Tag fürs Training','semibold',17,Wc); T(d,225,263,'Belastungsziel 10–14','medium',14,G); spark(d,225,368,13,A); return fin(im,'orbit')
def prev_i():
    im,d=canvas((0,0,0))
    for i in range(60):
        a0=i*6; col=A if i<50 else (255,255,255,32); arc(d,196,a0,a0+3.7,col,20,False)
    T(d,225,74,'84','semibold',38,Wc); T(d,225,105,'Form','medium',13,G); T(d,225,135,'Di 15. Dez','medium',15,G); T(d,220,196,'10','semibold',100,Wc,'rm'); T(d,230,196,'08','light',100,A,'lm')
    T(d,225,266,'Guter Tag fürs Training','semibold',17,Wc); T(d,225,289,'Belastungsziel 10–14','medium',14,G)
    for x,l,v,c in ((127,'Energie','71',Bc),(231,'Last','9,4',Oc)):
        d.rounded_rectangle([x*K,316*K,(x+92)*K,368*K],radius=18*K,fill=(255,255,255,23)); d.ellipse([(x+12)*K,326*K,(x+20)*K,334*K],fill=c); T(d,x+24,330,l,'medium',12,G,'lm'); T(d,x+46,352,v,'semibold',22,Wc)
    spark(d,225,390,11,A); return fin(im,'segmente')
def prev_j():
    im,d=canvas((6,38,46))
    sky=Image.new('RGBA',(S,S),(0,0,0,0)); sd2=ImageDraw.Draw(sky)
    for yy in range(S):
        fy=yy/S; a=0 if fy<0.45 else (int(58*(fy-0.45)/0.33) if fy<0.78 else 58+int(27*(fy-0.78)/0.22))
        m=0 if fy<0.78 else (fy-0.78)/0.22
        col=(int(232+(48-232)*m),int(162+(24-162)*m),int(122+(40-122)*m),a)
        sd2.line([(0,yy),(S,yy)],fill=col)
    im=Image.alpha_composite(im.convert('RGBA'),sky).convert('RGB'); d=ImageDraw.Draw(im,'RGBA')
    arc(d,194,300,420,(255,255,255,180),1.5,False); arc(d,194,300,300+120*0.36,Wc,5)
    for a in (-36,-12,12,36):
        x=225+205*math.sin(math.radians(a)); y=225-205*math.cos(math.radians(a)); d.ellipse([(x-3)*K,(y-3)*K,(x+3)*K,(y+3)*K],fill=(255,255,255,204))
    T(d,225,57,'141','medium',22,Wc); T(d,225,77,'KALORIEN','semibold',11,(221,227,232))
    T(d,220,138,'10','semibold',84,Wc,'rm'); T(d,230,138,'08','semibold',84,Wc,'lm'); T(d,225,191,'Mi 16. Dez','medium',15,G)
    for x,v,l,fr in zip(HX,('82','79','43','72','9m'),('Form','Schlaf','Aktivität','Puls','Stress'),(.82,.79,.43,.6,.05)):
        d.ellipse([(x-35)*K,(HY-35)*K,(x+35)*K,(HY+35)*K],fill=(255,255,255,36),outline=(255,255,255,56),width=int(1.5*K))
        d.arc([(x-33)*K,(HY-33)*K,(x+33)*K,(HY+33)*K],-90,-90+360*fr,fill=A,width=3*K)
        T(d,x,HY,v,'medium',24,Wc); T(d,x,HY+46,l,'medium',13,(221,227,232))
    T(d,225,332,'Guter Tag fürs Training','medium',15,Wc); spark(d,225,376,13,A); return fin(im,'heute')
import json, re, shutil
FACES=(('zahlen','Zahlen',face_a(),prev_a),('ringe','Ringe',face_b(),prev_b),('karten','Karten',face_c(),prev_c),('analog','Analog',face_d(),prev_d),('minimal','Minimal',face_e(),prev_e),('tacho','Tacho',face_f(),prev_f),('balken','Balken',face_g(),prev_g),('orbit','Orbit',face_h(),prev_h),('segmente','Segmente',face_i(),prev_i),('heute','Heute',face_j(),prev_j))
strs=open('zifferblatt/src/main/res/values/strings.xml').read(); names=dict(re.findall(r'<string name="(\w+)">(.*?)</string>',strs))
AS='wear/src/main/assets/faces'; shutil.rmtree(AS,ignore_errors=True); os.makedirs(AS+'/font'); os.makedirs(AS+'/img')
for fn in os.listdir('zifferblatt/src/main/res/font'): shutil.copy('zifferblatt/src/main/res/font/'+fn,AS+'/font/'+fn)
for fn in ('hand_hour','hand_minute','hand_second'): shutil.copy(f'zifferblatt/src/main/res/drawable-nodpi/{fn}.png',AS+'/img/'+fn+'.png')
open(AS+'/strings.xml','w').write(strs)
sheet=Image.new('RGB',(3*310+10,4*350+10),(18,18,18)); sd=ImageDraw.Draw(sheet); sf=ImageFont.truetype('zifferblatt/src/main/res/font/outfit_semibold.ttf',22); meta=[]
for i,(name,title,xml,pv) in enumerate(FACES):
    os.makedirs(f'zifferblatt/src/{name}/res/raw',exist_ok=True); os.makedirs(f'zifferblatt/src/{name}/res/values',exist_ok=True)
    open(f'zifferblatt/src/{name}/res/raw/watchface.xml','w').write(xml)
    open(f'zifferblatt/src/{name}/res/values/name.xml','w').write(f'<?xml version="1.0" encoding="utf-8"?>\n<resources>\n    <string name="app_name">Fitness Coach {title}</string>\n</resources>\n')
    im0=pv(); open(AS+f'/{name}.xml','w').write(xml); im0.save(AS+f'/{name}.png')
    slots=[{"id":int(a),"label":names.get(b,b),"prov":c} for a,b,c in re.findall(r'<ComplicationSlot slotId="(\d+)" displayName="(\w+)"[^>]*>\s*<DefaultProviderPolicy[^>]*primaryProvider="[^"]*\.(\w+)"',xml) if c not in ("CoachComplication","AskComplication")]
    bg=int(re.search(r'id="hintergrund" displayName="hintergrund" defaultValue="(\d+)"',xml).group(1))
    meta.append({"id":name,"title":title,"fonts":'id="schrift"' in xml,"bg":bg,"slots":slots})
    x=10+(i%3)*310; y=10+(i//3)*350; sd.text((x+4,y),title,font=sf,fill='white'); sheet.paste(im0.resize((300,300),Image.LANCZOS),(x,y+34))
json.dump({"faces":meta,"accents":[names[n] for n,_ in ACCS],"accentColors":[c for _,c in ACCS],"backgrounds":[names[n] for n,_ in BGS],"bgColors":[c for _,c in BGS],"fonts":[names[f[0]] for f in FONTS]},open(AS+'/faces.json','w'),ensure_ascii=False,indent=1)
sheet.save('/home/claude/apk/Zifferblatt-Vorschau.png')
