# Erzeugt res/raw/watchface.xml und die Vorschau. Aufruf: python3 zifferblatt/gen.py (im Projektordner)
import math
P='com.grabermusik.fitness/com.grabermusik.fitness.'
ACC='[CONFIGURATION.akzent.0]'
FR='([COMPLICATION.RANGED_VALUE_VALUE] - [COMPLICATION.RANGED_VALUE_MIN]) / ([COMPLICATION.RANGED_VALUE_MAX] - [COMPLICATION.RANGED_VALUE_MIN])'
D=426; TH=12
def txt(x,y,w,h,size,color,expr,fam="outfit_medium",extra=""):
    return f'<PartText x="{x}" y="{y}" width="{w}" height="{h}"><Text align="CENTER" ellipsis="TRUE"{extra}><Font family="{fam}" size="{size}" color="{color}"><Template>%s<Parameter expression="{expr}" /></Template></Font></Text></PartText>'
def arcs(ox,oy,a0,a1,color,prog=True):
    cx=225-ox; cy=225-oy
    s=f'<Arc centerX="{cx}" centerY="{cy}" width="{D}" height="{D}" startAngle="{a0}" endAngle="{a1}"><Stroke color="#30FFFFFF" thickness="{TH}" cap="ROUND" /></Arc>'
    if prog: s+=f'\n            <Arc centerX="{cx}" centerY="{cy}" width="{D}" height="{D}" startAngle="{a0}" endAngle="{a1}"><Transform target="endAngle" value="{a0} + clamp({FR}, 0.02, 1) * {a1-a0}" /><Stroke color="{color}" thickness="{TH}" cap="ROUND" /></Arc>'
    return f'<PartDraw x="0" y="0" width="225" height="225">\n            {s}\n          </PartDraw>'
def edge(slot,name,ox,oy,a0,a1,lx,ly,prov,sysprov,systype,form=False):
    if form:
        rv=f'''<Condition>
            <Expressions>
              <Expression name="gut"><![CDATA[{FR} >= 0.7]]></Expression>
              <Expression name="mittel"><![CDATA[{FR} >= 0.5]]></Expression>
            </Expressions>
            <Compare expression="gut">{arcs(ox,oy,a0,a1,"#FF5FD4A0")}</Compare>
            <Compare expression="mittel">{arcs(ox,oy,a0,a1,"#FFF2B544")}</Compare>
            <Default>{arcs(ox,oy,a0,a1,"#FFEF6B5E")}</Default>
          </Condition>'''
    else: rv=arcs(ox,oy,a0,a1,ACC)
    lab=txt(lx-ox-45,ly-oy-30,90,38,31,"#FFFFFFFF","[COMPLICATION.TEXT]","outfit_semibold")+"\n          "+txt(lx-ox-50,ly-oy+8,100,20,14,"#FF9A9A9A","[COMPLICATION.TITLE]","outfit_medium")
    return f'''
    <ComplicationSlot slotId="{slot}" displayName="{name}" supportedTypes="RANGED_VALUE SHORT_TEXT EMPTY" x="{ox}" y="{oy}" width="225" height="225" isCustomizable="TRUE">
      <DefaultProviderPolicy defaultSystemProvider="{sysprov}" defaultSystemProviderType="{systype}" primaryProvider="{P}{prov}" primaryProviderType="RANGED_VALUE" />
      <BoundingArc centerX="{225-ox}" centerY="{225-oy}" width="{D}" height="{D}" thickness="46" startAngle="{a0}" endAngle="{a1}" />
      <Complication type="RANGED_VALUE">
          {rv}
          {lab}
      </Complication>
      <Complication type="SHORT_TEXT">
          {arcs(ox,oy,a0,a1,ACC,False)}
          {lab}
      </Complication>
    </ComplicationSlot>'''
L=dict(tl=(108,108),tr=(342,108),br=(352,336),bl=(98,336))
ACCS=[("c_gruen","#FF5FD4A0"),("c_blau","#FF6FA8FF"),("c_orange","#FFF2B544"),("c_pink","#FFFF6FA5"),("c_violett","#FFB08CFF"),("c_weiss","#FFFFFFFF"),("c_rot","#FFFF6B5E"),("c_tuerkis","#FF4DD8E6"),("c_gelb","#FFFFE066"),("c_limette","#FFB6F23C")]
BGS=[("b_schwarz","#FF000000"),("b_nacht","#FF0B1A33"),("b_wald","#FF0C2A1E"),("b_wein","#FF331018"),("b_aubergine","#FF24123A"),("b_anthrazit","#FF202327"),("b_ozean","#FF06303A"),("b_kaffee","#FF2E1D10")]
# Name, Schrift Stunden, Schrift Minuten, Größe
FONTS=[("f_outfit","outfit_semibold","outfit_light",100),("f_rajdhani","rajdhani_semibold","rajdhani_light",112),("f_bebas","bebas","bebas",112),("f_orbitron","orbitron_bold","orbitron_regular",74),("f_playfair","playfair_bold","playfair_regular",94),("f_system","SYNC_TO_DEVICE","SYNC_TO_DEVICE",98)]
ACCOPT="\n".join(f'      <ColorOption id="{i}" displayName="{n}" colors="{c}" />' for i,(n,c) in enumerate(ACCS))
BGOPT="\n".join(f'      <ColorOption id="{i}" displayName="{n}" colors="{c}" />' for i,(n,c) in enumerate(BGS))
FONTOPT="\n".join(f'      <ListOption id="{i}" displayName="{f[0]}" />' for i,f in enumerate(FONTS))
def clock(i,f):
    wt=' weight="BOLD"' if f[1]=="SYNC_TO_DEVICE" else ''
    return f'''      <ListOption id="{i}">
        <DigitalClock x="45" y="120" width="360" height="110">
          <TimeText format="hh" hourFormat="SYNC_TO_DEVICE" align="END" x="0" y="0" width="175" height="110" alpha="255">
            <Font family="{f[1]}" size="{f[3]}"{wt} color="#FFFFFFFF" />
          </TimeText>
          <TimeText format="mm" align="START" x="185" y="0" width="175" height="110" alpha="255">
            <Font family="{f[2]}" size="{f[3]}" color="{ACC}" />
          </TimeText>
        </DigitalClock>
      </ListOption>'''
CLOCKS="\n".join(clock(i,f) for i,f in enumerate(FONTS))
xml=f'''<?xml version="1.0" encoding="utf-8"?>
<WatchFace width="450" height="450">
  <Metadata key="CLOCK_TYPE" value="DIGITAL" />
  <Metadata key="PREVIEW_TIME" value="10:08:32" />
  <UserConfigurations>
    <ColorConfiguration id="akzent" displayName="akzent" defaultValue="0">
{ACCOPT}
    </ColorConfiguration>
    <ColorConfiguration id="hintergrund" displayName="hintergrund" defaultValue="0">
{BGOPT}
    </ColorConfiguration>
    <ListConfiguration id="schrift" displayName="schrift" defaultValue="0">
{FONTOPT}
    </ListConfiguration>
  </UserConfigurations>
  <Scene backgroundColor="#FF000000">
    <PartDraw x="0" y="0" width="450" height="450">
      <Variant mode="AMBIENT" target="alpha" value="0" />
      <Rectangle x="0" y="0" width="450" height="450"><Fill color="[CONFIGURATION.hintergrund.0]" /></Rectangle>
    </PartDraw>
    <PartText x="125" y="100" width="200" height="24">
      <Text align="CENTER"><Font family="outfit_medium" size="18" color="#FF9A9A9A"><Template>%s %s. %s<Parameter expression="[DAY_OF_WEEK_S]" /><Parameter expression="[DAY]" /><Parameter expression="[MONTH_S]" /></Template></Font></Text>
    </PartText>
    <ListConfiguration id="schrift">
{CLOCKS}
    </ListConfiguration>
{edge(0,"s_form",0,0,278,352,*L['tl'],"FormComplication","STEP_COUNT","SHORT_TEXT",True)}
{edge(1,"s_rechts",225,0,8,82,*L['tr'],"EnergyComplication","WATCH_BATTERY","RANGED_VALUE")}
{edge(2,"s_ur",225,225,98,172,*L['br'],"StrainComplication","STEP_COUNT","SHORT_TEXT")}
{edge(5,"s_ul",0,225,188,262,*L['bl'],"StepsComplication","STEP_COUNT","SHORT_TEXT")}
    <ComplicationSlot slotId="4" displayName="s_jetzt" supportedTypes="SHORT_TEXT RANGED_VALUE EMPTY" x="170" y="40" width="110" height="58" isCustomizable="TRUE">
      <DefaultProviderPolicy defaultSystemProvider="DAY_AND_DATE" defaultSystemProviderType="SHORT_TEXT" primaryProvider="{P}NowComplication" primaryProviderType="SHORT_TEXT" />
      <BoundingRoundBox x="0" y="0" width="110" height="58" cornerRadius="20" />
      <Complication type="SHORT_TEXT">
          {txt(0,0,110,20,14,ACC,"[COMPLICATION.TITLE]")}
          {txt(0,20,110,36,28,"#FFFFFFFF","[COMPLICATION.TEXT]","outfit_semibold")}
      </Complication>
      <Complication type="RANGED_VALUE">
          {txt(0,0,110,20,14,ACC,"[COMPLICATION.TITLE]")}
          {txt(0,20,110,36,28,"#FFFFFFFF","[COMPLICATION.TEXT]","outfit_semibold")}
      </Complication>
    </ComplicationSlot>
    <ComplicationSlot slotId="3" displayName="s_coach" supportedTypes="LONG_TEXT SHORT_TEXT EMPTY" x="60" y="234" width="330" height="74" isCustomizable="TRUE">
      <DefaultProviderPolicy defaultSystemProvider="NEXT_EVENT" defaultSystemProviderType="LONG_TEXT" primaryProvider="{P}CoachComplication" primaryProviderType="LONG_TEXT" />
      <BoundingRoundBox x="0" y="0" width="330" height="74" cornerRadius="20" />
      <Complication type="LONG_TEXT">
          {txt(0,0,330,26,20,ACC,"[COMPLICATION.TITLE]","outfit_semibold")}
          {txt(10,26,310,48,17,"#FFDCDCDC","[COMPLICATION.TEXT]","outfit_medium",' maxLines="2"')}
      </Complication>
      <Complication type="SHORT_TEXT">
          {txt(0,0,330,26,20,ACC,"[COMPLICATION.TITLE]","outfit_semibold")}
          {txt(10,26,310,40,26,"#FFDCDCDC","[COMPLICATION.TEXT]","outfit_semibold")}
      </Complication>
    </ComplicationSlot>
    <ComplicationSlot slotId="7" displayName="s_wert" supportedTypes="SHORT_TEXT RANGED_VALUE EMPTY" x="152" y="322" width="76" height="54" isCustomizable="TRUE">
      <DefaultProviderPolicy defaultSystemProvider="WATCH_BATTERY" defaultSystemProviderType="SHORT_TEXT" primaryProvider="{P}SleepComplication" primaryProviderType="SHORT_TEXT" />
      <BoundingRoundBox x="0" y="0" width="76" height="54" cornerRadius="20" />
      <Complication type="SHORT_TEXT">
          {txt(0,2,76,18,13,"#FFB4B4B4","[COMPLICATION.TITLE]")}
          {txt(0,19,76,32,25,"#FFFFFFFF","[COMPLICATION.TEXT]","outfit_semibold")}
      </Complication>
      <Complication type="RANGED_VALUE">
          {txt(0,2,76,18,13,"#FFB4B4B4","[COMPLICATION.TITLE]")}
          {txt(0,19,76,32,25,"#FFFFFFFF","[COMPLICATION.TEXT]","outfit_semibold")}
      </Complication>
    </ComplicationSlot>
    <ComplicationSlot slotId="6" displayName="s_taste" supportedTypes="MONOCHROMATIC_IMAGE SHORT_TEXT EMPTY" x="236" y="322" width="54" height="54" isCustomizable="TRUE">
      <DefaultProviderPolicy defaultSystemProvider="WATCH_BATTERY" defaultSystemProviderType="SHORT_TEXT" primaryProvider="{P}AskComplication" primaryProviderType="MONOCHROMATIC_IMAGE" />
      <BoundingOval x="0" y="0" width="54" height="54" />
      <Complication type="MONOCHROMATIC_IMAGE">
          <PartDraw x="0" y="0" width="54" height="54"><Ellipse x="0" y="0" width="54" height="54"><Fill color="{ACC}" /></Ellipse></PartDraw>
          <PartImage x="11" y="11" width="32" height="32" tintColor="#FF000000"><Image resource="[COMPLICATION.MONOCHROMATIC_IMAGE]" /></PartImage>
      </Complication>
      <Complication type="SHORT_TEXT">
          <PartDraw x="0" y="0" width="54" height="54"><Ellipse x="0" y="0" width="54" height="54"><Fill color="{ACC}" /></Ellipse></PartDraw>
          {txt(2,10,50,34,26,"#FF000000","[COMPLICATION.TEXT]","outfit_semibold")}
      </Complication>
    </ComplicationSlot>
  </Scene>
</WatchFace>
'''
open('zifferblatt/src/main/res/raw/watchface.xml','w').write(xml)
# ---- Vorschau mit denselben Maßen
from PIL import Image, ImageDraw, ImageFont
K=3; S=450*K; im=Image.new('RGB',(S,S),'#0B1A33'); d=ImageDraw.Draw(im)
def f(n,sz): return ImageFont.truetype(f'zifferblatt/src/main/res/font/outfit_{n}.ttf',int(sz*K*0.93))
A='#5FD4A0'
def arc(a0,a1,fr,col):
    r=D/2; box=[(225-r-TH/2)*K,(225-r-TH/2)*K,(225+r+TH/2)*K,(225+r+TH/2)*K]
    def seg(s,e,c):
        d.arc(box,s-90,e-90,fill=c,width=TH*K)
        for a in (s,e):
            x=225+r*math.sin(math.radians(a)); y=225-r*math.cos(math.radians(a)); d.ellipse([(x-TH/2)*K,(y-TH/2)*K,(x+TH/2)*K,(y+TH/2)*K],fill=c)
    seg(a0,a1,'#3A465A'); seg(a0,a0+(a1-a0)*fr,col)
def lab(p,v,t): d.text((p[0]*K,(p[1]-11)*K),v,font=f('semibold',31),fill='white',anchor='mm'); d.text((p[0]*K,(p[1]+18)*K),t,font=f('medium',14),fill='#9A9A9A',anchor='mm')
arc(278,352,.84,A); lab(L['tl'],'84','Form'); arc(8,82,.71,A); lab(L['tr'],'71','Energie'); arc(98,172,.45,A); lab(L['br'],'9,4','Belastung'); arc(188,262,.68,A); lab(L['bl'],'6,8k','Schritte')
d.text((225*K,50*K),'fehlen',font=f('medium',14),fill=A,anchor='mm'); d.text((225*K,78*K),'3,2k',font=f('semibold',28),fill='white',anchor='mm')
d.text((225*K,112*K),'Di 15. Dez',font=f('medium',18),fill='#9A9A9A',anchor='mm')
d.text((220*K,175*K),'10',font=f('semibold',100),fill='white',anchor='rm'); d.text((230*K,175*K),'08',font=f('light',100),fill=A,anchor='lm')
d.text((225*K,247*K),'Guter Tag fürs Training',font=f('semibold',20),fill=A,anchor='mm'); d.text((225*K,272*K),'Tagesform 84.',font=f('medium',17),fill='#DCDCDC',anchor='mm'); d.text((225*K,293*K),'Belastungsziel 10–14.',font=f('medium',17),fill='#DCDCDC',anchor='mm')
d.text((190*K,332*K),'Schlaf',font=f('medium',13),fill='#B4B4B4',anchor='mm'); d.text((190*K,356*K),'81',font=f('semibold',25),fill='white',anchor='mm')
d.ellipse([236*K,322*K,290*K,376*K],fill=A); c=(263*K,349*K); r=15*K; q=2.2*K; d.polygon([(c[0],c[1]-r),(c[0]+q,c[1]-q),(c[0]+r,c[1]),(c[0]+q,c[1]+q),(c[0],c[1]+r),(c[0]-q,c[1]+q),(c[0]-r,c[1]),(c[0]-q,c[1]-q)],fill='black')
im=im.resize((450,450),Image.LANCZOS); mask=Image.new('L',(450,450),0); ImageDraw.Draw(mask).ellipse([0,0,450,450],fill=255); out=Image.new('RGB',(450,450),'black'); out.paste(im,mask=mask)
out.save('zifferblatt/src/main/res/drawable-nodpi/preview.png'); out.save('/home/claude/apk/Zifferblatt-Vorschau.png')
