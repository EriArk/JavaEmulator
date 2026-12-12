# SPDX-License-Identifier: MIT
"""Compile stand-alone carrier games. API signatures are compile-time only."""
from pathlib import Path
import subprocess
import tempfile
from packaged import ROOT, zipped

GAMES = {'sky':['mole-pop','three-marks'], 'kddi':['brick-bend','ruby-rush'],
         'doja':['flag-drop','tile-twins'], 'star':['star-lift','pulse-ring']}

MID = 'javax.microedition.'
DOC = 'com.nttdocomo.ui.'
API = {
    'com.nttdocomo.util.Timer': '''class Timer {
        public void setTime(int t){} public void setRepeat(boolean r){}
        public void setListener(TimerListener listener){} public void start(){}
    }''',
    'com.nttdocomo.util.TimerListener': 'interface TimerListener { void timerExpired(Timer timer); }',
    MID+'midlet.MIDlet': 'abstract class MIDlet {}',
    MID+'lcdui.Display': '''class Display {
        public static Display getDisplay(javax.microedition.midlet.MIDlet m){return null;}
        public void setCurrent(Displayable d){}
    }''',
    MID+'lcdui.Displayable': 'class Displayable {}',
    MID+'lcdui.Canvas': 'abstract class Canvas extends Displayable { public int getGameAction(int k){return 0;} }',
    'com.kddi.system.PhoneSystem': 'class PhoneSystem { public static int getKeyState(boolean b){return 0;} }',
    'com.j_phone.system.DeviceControl': '''class DeviceControl {
        public static DeviceControl getDefaultDeviceControl(){return null;}
        public int getDeviceState(int d){return 0;}
    }''',
    DOC+'IApplication': 'abstract class IApplication {}',
    'com.docomostar.StarApplication':'abstract class StarApplication extends com.nttdocomo.ui.IApplication {}',
    DOC+'Display':'class Display { public static void setCurrent(Frame f){} }',
    DOC+'Frame':'class Frame {}',
    DOC+'Canvas':'abstract class Canvas extends Frame {}'
}
for pkg in (DOC,MID+'lcdui.'):
    API[pkg+'Graphics']='''class Graphics {
        public void setColor(int c){}
        public void fillRect(int x,int y,int w,int h){}
        public void drawString(String s,int x,int y''' + ('' if pkg==DOC else ',int a') + '){} }'
    API[pkg+'Canvas']=API[pkg+'Canvas'][:-1]+'''
        public void repaint(){}
        public int getWidth(){return 0;}
        public int getHeight(){return 0;}
    }'''

def compile_game(slug, target, temp):
    name=slug.title().replace('-','')
    folder=ROOT/slug
    files={'LICENSE':(folder/'LICENSE').read_bytes()}
    if target in ('sky','kddi'):
        carrier='MIDlet-OCL: JOCL-1.0\nJ-PHONE-Application: 1.0\n' if target=='sky' else ''
        profile='MIDP-1.0' if target=='sky' else 'KDDIP-1.0'
        files['META-INF/MANIFEST.MF']=f'''Manifest-Version: 1.0
MIDlet-Name: {name}
MIDlet-Vendor: AbyssME contributors
MIDlet-Version: 1.0.0
MIDlet-1: {name}, , {name}
MicroEdition-Configuration: CLDC-1.0
MicroEdition-Profile: {profile}
{carrier}
'''.replace('\n','\r\n').encode()
        source=f'''import javax.microedition.lcdui.*;
public class {name} extends javax.microedition.midlet.MIDlet {{
    private Board board;
    public void startApp(){{
        if(board==null)board=new Board();
        Display.getDisplay(this).setCurrent(board);
    }}
    public void pauseApp(){{}}
    public void destroyApp(boolean b){{}}
    static class Board extends Canvas {{
        void label(Graphics g,String s,int x,int y){{g.drawString(s,x,y,68);}}
        public void keyPressed(int code){{
            int keys='''+('com.j_phone.system.DeviceControl.getDefaultDeviceControl().getDeviceState(3)' if target=='sky' else 'com.kddi.system.PhoneSystem.getKeyState(false)')+''';
            int action=getGameAction(code);
            if((keys&8192)!=0||code==52||action==2)input(-1,0);
            else if((keys&16384)!=0||code==54||action==5)input(1,0);
            else if((keys&4096)!=0||code==50||action==1)input(0,-1);
            else if((keys&32768)!=0||code==56||action==6)input(0,1);
            else if(code==53||action==8)input(0,0);
        }
'''
    else:
        base,entry=('IApplication','start') if target=='doja' else ('com.docomostar.StarApplication','started')
        source=f'''import com.nttdocomo.ui.*;
public class {name} extends {base} {{
    public void {entry}(){{Display.setCurrent(new Board());}}
    static class Board extends Canvas {{
        void label(Graphics g,String s,int x,int y){{g.drawString(s,x,y);}}
        public void processEvent(int kind,int key){{
            if(kind!=0)return;
            if(key==16||key==4)input(-1,0);
            if(key==17||key==2)input(0,-1);
            if(key==18||key==6)input(1,0);
            if(key==19||key==8)input(0,1);
            if(key==20||key==5)input(0,0);
        }}
'''
    if slug=='pulse-ring':
        source=source.replace('Display.setCurrent(new Board());',
                              'Board b=new Board();Display.setCurrent(b);b.clock.start();')
    source+=(ROOT/'microkit'/'board.inc').read_text().replace('@TITLE@',name)
    source+=(folder/'rules.inc').read_text()+'\n}}\n'
    src=temp/(name+'.java')
    src.write_text(source)
    javac(temp,[src])
    for path in temp.glob(name+'*.class'):
        files[path.name]=path.read_bytes()
    (folder/(name+'.jar')).write_bytes(zipped(files))

def javac(temp, files):
    subprocess.run(['javac','-Xlint:-options','--release','8','-g:none','-cp',str(temp),'-d',str(temp),*files],check=True)

with tempfile.TemporaryDirectory() as tmp:
    temp=Path(tmp)
    for key,body in API.items():
        pkg,name=key.rsplit('.',1)
        dest=temp/Path(*pkg.split('.'))
        dest.mkdir(exist_ok=True,parents=True)
        (dest/(name+'.java')).write_text('package '+pkg+'; public '+body)
    javac(temp,list(temp.rglob('*.java')))
    for target,slugs in GAMES.items():
        for slug in slugs:
            compile_game(slug,target,temp)
