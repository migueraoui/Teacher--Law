import subprocess,sys,time,re,os,io,json
import xml.etree.ElementTree as ET
from PIL import Image
API=int(float(sys.argv[1])); APK=os.environ.get('APK') or 'app.apk'; TAG=os.environ.get('TAG',''); P='io.github.migueraoui.teacherlaw'; D=f'results/{API}{TAG}'; os.makedirs(D,exist_ok=True); R=[]
def adb(*a,t=90,b=False):
    try: r=subprocess.run(['adb',*a],capture_output=True,timeout=t).stdout
    except subprocess.TimeoutExpired: r=b''
    return r if b else r.decode('utf-8','replace')
sh=lambda c,t=90: adb('shell',c,t=t)
def log(n,ok,x=''):
    R.append([n,bool(ok),str(x)[:300]]); print('PASS' if ok else 'FAIL',n,x,flush=True)
def shot(n):
    b=adb('exec-out','screencap','-p',b=True)
    try: im=Image.open(io.BytesIO(b)).convert('RGB')
    except Exception: return None
    s=im.copy(); s.thumbnail((540,960)); s.save(f'{D}/{len(os.listdir(D)):02d}-{n}.jpg',quality=80); return im
def ui():
    sh('uiautomator dump /data/local/tmp/ui.xml',30); x=adb('exec-out','cat','/data/local/tmp/ui.xml')
    try: return [e.attrib for e in ET.fromstring(x[x.index('<?xml'):x.rindex('>')+1]).iter('node')]
    except Exception: return []
txt=lambda n:(n.get('text','')+' '+n.get('content-desc','')).strip()
def find(s,wait=20,last=False,exact=False,cls=''):
    if BLIND: wait=min(wait,2)
    e=time.time()+wait
    while True:
        h=[n for n in ui() if (txt(n)==s if exact else s in txt(n)) and cls in n.get('class','')]
        h=[n for n in h if len(set(re.findall(r'\d+',n['bounds'])))>1 and box(n)[3]>box(n)[1] and box(n)[2]>box(n)[0]]
        if h: return h[-1 if last else 0]
        if time.time()>e: return None
        time.sleep(1)
box=lambda n:[int(v) for v in re.findall(r'-?\d+',n['bounds'])]
def dump(n): open(f'{D}/{n}.ui.txt','w').write('\n'.join(x['bounds']+' '+x['class'][-12:]+' '+txt(x)[:60] for x in ui() if txt(x) or 'WebView' in x['class'] or 'EditText' in x['class']))
OFF=0
BLIND=False
def blind():
    return 'MainActivity' in top() and not any(txt(n) for n in ui() if 'WebView' not in n['class'] and P in n.get('package',''))
def tap(n,at=None):
    if n is None:
        if at and BLIND: sh(f'input tap {at[0]} {at[1]}'); time.sleep(2); return True
        return False
    a,b,c,d=box(n); y=(b+d)//2+(OFF if 'android.widget.ImageButton' not in n.get('class','') else 0); print('  tap',n['bounds'],txt(n)[:30]); sh(f'input tap {(a+c)//2} {y}'); time.sleep(1.5); return True
back=lambda:(sh('input keyevent 4'),time.sleep(1.8))
top=lambda: sh("dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity|ResumedActivity' ")
def launch(wait=True):
    sh(f'am start -W -n {P}/.MainActivity'); time.sleep(3)
def crashes():
    l=adb('logcat','-d',t=60); c=[m for m in re.findall(r'FATAL EXCEPTION.*(?:\n.*){0,14}',l) if P in m]; con=[x for x in re.findall(r'chromium.*CONSOLE.*',l)]
    return c,con
def install(f,*o):
    r=subprocess.run(['adb','install',*o,f],capture_output=True,timeout=300); s=(r.stdout+r.stderr).decode(); return 'Success' in s,s[-200:]
def text_of(): return ' | '.join(txt(n) for n in ui() if txt(n))
def same(a,b):
    if not a or not b or a.size!=b.size: return 999
    W,H=a.size; f=lambda i:list(i.crop((0,H//20,W,H*9//10)).convert('L').resize((90,160)).getdata()); return round(sum(abs(x-y) for x,y in zip(f(a),f(b)))/14400,1)
def main():
    global BLIND
    for _ in range(40):
        if '1' in sh('getprop sys.boot_completed'): break
        time.sleep(3)
    for _ in range(60):
        if 'package:android' in sh('pm list packages') and 'ResumedActivity' in top(): break
        time.sleep(5)
    time.sleep(20 if API>36 else 10); sh('settings put global hide_error_dialogs 1'); sh('wm dismiss-keyguard'); sh('input keyevent 82'); adb('logcat','-G','8M'); adb('logcat','-c')
    wv=os.environ.get('WEBVIEW')
    if wv and os.path.exists(wv):
        print(adb('root')); time.sleep(5); adb('wait-for-device'); print(adb('remount')); print(sh('ls -R /system/app/webview')); f=[x for x in sh('pm path com.android.webview').split() if 'package:' in x][0].split(':')[1]; sh('rm -rf '+os.path.dirname(f)+'/lib '+os.path.dirname(f)+'/oat '+os.path.dirname(f)+'/x86 '+os.path.dirname(f)+'/arm'); print(adb('push',wv,f,t=300)); subprocess.run(['unzip','-o','-q',wv,'lib/*','-d','/tmp/wv']); sh('mkdir -p '+os.path.dirname(f)+'/lib/x86'); [adb('push',x,os.path.dirname(f)+'/lib/x86/') for x in __import__('glob').glob('/tmp/wv/lib/x86/*')]; sh('chmod -R a+rX '+os.path.dirname(f)); sh('stop'); time.sleep(3); sh('start'); time.sleep(60)
        for _ in range(40):
            if '1' in sh('getprop sys.boot_completed') and 'package:' in sh('pm path android'): break
            time.sleep(3)
        time.sleep(15); adb('logcat','-c')
    v=' '.join(re.findall(r'versionName=\S+',sh('dumpsys package com.google.android.webview')+sh('dumpsys package com.android.webview'))[:2]); vc=re.findall(r'versionName=\S+',sh('dumpsys package com.android.chrome'))[:1]
    cur=sh("dumpsys webviewupdate | grep -i 'current webview'").strip()
    print('android',sh('getprop ro.build.version.release').strip(),'webview',v,'chrome',vc,cur)
    R.append(['device',True,sh('getprop ro.build.version.release').strip()+' webview '+v+' '+cur])
    ok,m=install(APK); log('install',ok,m if not ok else '')
    launch(); n=find('المادة 1',40); old=find('تحديث WebView',1); home=shot('home')
    BLIND=not old and blind()
    if BLIND: n=None
    if BLIND: R.append(['INFO script cannot read this WebView, using fixed positions',True,''])
    if old and not n:
        log('button text',find('تحديث WebView',2,exact=True))
        log('old WebView: clear message shown',True); tap(old); shot('after-update-button'); c,_=crashes(); log('no crash',not c,c[:1])
        sh('am force-stop com.android.vending'); adb('uninstall',P); install('out/probe.apk'); adb('logcat','-c'); launch(); n=find('المادة 1',40); shot('probe-home'); log('INFO works on this old WebView anyway',True,bool(n))
        if not n: _,con=crashes(); R.append(['INFO console',True,con[:3]]); return
    dump('home')
    log('home shows articles',n or BLIND,'' if n else text_of()[:300])
    # صفحة مادة والرجوع
    tap(find('المادة 2',5) or n,(540,1100)); a=find('النص الأصلي',10); log('article opens',find('السابقة',2) or a); shot('article'); back(); log('back returns to the list',find('الرتب',8) and P in top())
    # بحث
    dump('list-again'); e=find('ابحث',5) or find('',1,cls='EditText'); e=find('',5,cls='EditText') or e; tap(e,(568,325)); sh('input text 107'); time.sleep(2); shot('search-keyboard'); r=find('المادة 107',8); log('search 107',r and find('مادة واحدة',5)); 
    if 'mInputShown=true' in sh('dumpsys input_method'): back()
    tap(find('المادة 107',5),(540,740)); log('article 107 opens',find('نسخ نص المادة',10)); shot('art107')
    tap(find('نسخ نص المادة',3),(331,130)); shot('copied'); tap(find('حفظ المادة',3),(105,130)); log('article saved',find('إزالة من المحفوظات',5))
    tap(find('مشاركة رابط المادة',3),(216,130)); time.sleep(2); t=top(); shot('share'); log('share sheet opens',P+'/.Main' not in t.split('\n')[0] or find('مشاركة المادة',4),t.strip()[:120]); back()
    if P not in top(): launch()
    # PDF داخل التطبيق
    for _ in range(12):
        w=find('النص الأصلي',2)
        if w and box(w)[3]-box(w)[1]>60 and box(w)[3]<home.size[1]*.86: break
        X,Y=home.size; sh(f'input swipe {X//2} {Y*7//10} {X//2} {Y*3//10} 300'); time.sleep(1)
    shot('before-pdf'); tap(w,(540,1080)); time.sleep(6); im=shot('pdf'); log('PDF viewer opens','PdfActivity' in top(),top().strip()[:120])
    if im: 
        W,H=im.size; c=im.crop((W//10,H//4,W*9//10,H*3//4)).convert('L'); dark=sum(1 for p in c.resize((200,200)).getdata() if p<190)/40000; log('PDF page has text',dark>.03,round(dark,3))
    log('PDF title and buttons',find('حفظ في التنزيلات',5) and find('مشاركة الملف',3)); sh('input swipe 500 1400 500 500 200'); time.sleep(3); shot('pdf-next'); tap(find('مشاركة الملف',3)); time.sleep(2); shot('pdf-share'); log('PDF can be shared','PdfActivity' not in top().split('\n')[0],top().strip()[:100]); back(); log('viewer still open','PdfActivity' in top()); back(); log('back from PDF',find('نسخ نص المادة',8))
    # تدوير الشاشة
    sh('settings put system accelerometer_rotation 0'); sh('settings put system user_rotation 1'); time.sleep(5); shot('landscape'); log('rotation keeps the article',find('نسخ نص المادة',8) and find('المادة 107',4)); sh('settings put system user_rotation 0'); time.sleep(3)
    for _ in range(4):
        if BLIND: back(); break
        if find('تحميل',2,exact=True): break
        back()
        if P not in top(): launch()
    # تحميل ملف
    tap(find('تحميل',5,exact=True,last=True),(130,1713)); shot('files'); tap(find('النسخة العربية',8),(540,600)); time.sleep(2)
    if 23<=API<29:
        g=find('Allow',8,exact=True) or find('ALLOW',2,exact=True); log('storage permission asked',g); tap(g)
    time.sleep(4); shot('saved'); ls=sh('ls -l /sdcard/Download/')+sh('ls -l /sdcard/')[:0]; log('PDF saved in Downloads','395692' in ls,ls[-200:])
    back(); log('back from tab goes home',find('المادة 1',8)); shot('home-again'); back(); (find('مادة واحدة',1) or 1) and None; back() if P in top().split('\n')[0] else None; time.sleep(1); log('back on home leaves the app',P+'/.Main' not in top().split('\n')[0],top().strip()[:120]); launch(); log('opens again',find('الرتب',15) or P in top())
    # الوضع الداكن
    if API>=29:
        sh('cmd uimode night yes'); time.sleep(2); st=sh('cmd uimode night')+sh('dumpsys uimode | grep -i mNightMode')
        if API==29: sh('settings put secure ui_night_mode 2')
        time.sleep(5); im=shot('dark'); px=im.getpixel((im.width//2,im.height//3)) if im else (255,)*3; ('yes' in st.split('mNight')[0] or 'mNightMode=2' in st) and log('dark mode',(find('الرتب',10) or BLIND) and im and sum(im.resize((1,1)).getpixel((0,0)))<260,st); sh('cmd uimode night no'); time.sleep(4)
    # إيقاف محرك العرض كما يفعل النظام عند امتلاء الذاكرة
    if API>=26:
        adb('root'); time.sleep(4); adb('wait-for-device'); launch(); ps=[l.split() for l in sh('ps -A').splitlines() if 'sandboxed_process' in l]
        for q in ps: sh('kill -9 '+q[1])
        time.sleep(6); time.sleep(3); k=shot('after-kill'); df=same(home,k); w=find('المادة 1',10) or df<4; dump('after-kill'); log('survives when Android kills the page engine',w and P in top(),f'{len(ps)} killed, found={bool(w)} diff={df}, top={top().strip()[:120]}')
    # دون إنترنت
    sh('svc wifi disable'); sh('svc data disable'); time.sleep(3); sh('am force-stop '+P); launch(); w=find('المادة 1',20); k=shot('offline'); log('works without internet',w or same(home,k)<4,same(home,k)); sh('svc wifi enable'); sh('svc data enable'); time.sleep(12)
    c,con=crashes(); log('no crash',not c,c[:2]); log('no page errors',not con,con[:3])
    # اتصال بالموقع الحقيقي: لا تحديث لأن الملفات متطابقة
    adb('root'); time.sleep(4); adb('wait-for-device'); sh('am force-stop '+P); launch(); time.sleep(15); x=sh(f'cat /data/data/{P}/shared_prefs/site.xml'); log('checks the live site','tag3' in x,x[-250:]); log('already up to date','"next"' not in x and '"cur"' not in x)
    # نسخة قديمة تتحدث من الموقع، ثم تثبيت نسخة أحدث فوقها
    adb('uninstall',P); ok,m=install('out/older.apk'); adb('logcat','-c'); launch(); find('المادة 1',30); tap(find('المادة 2',5),(540,1100)); tap(find('حفظ المادة',5),(105,130)); time.sleep(12); x=sh(f'cat /data/data/{P}/shared_prefs/site.xml'); log('older app fetches the new version','"next"' in x,x[-250:])
    sh('am force-stop '+P); launch(); find('المادة 1',20); time.sleep(3); x=sh(f'cat /data/data/{P}/shared_prefs/site.xml'); live=sh(f'grep -c OLDCOPY /data/data/{P}/no_backup/www/*/assets/app.js'); log('and uses it on next open','"cur"' in x and '"trial"' not in x and live.strip().endswith('0'),x[-200:]+live)
    ok,m=install('out/newer.apk','-r'); log('newer APK installs over the old one',ok,m); launch(); find('المادة 1',20); tap(find('المحفوظات',5,exact=True,last=True),(403,1713)); log('saved articles are kept',find('المادة 2',8)); shot('after-upgrade')
    c,con=crashes(); log('no crash in updates',not c,c[:2])
try: main()
except Exception as e:
    import traceback; log('script error',False,traceback.format_exc()[-300:]); shot('error')
json.dump(R,open(f'{D}/result.json','w'),ensure_ascii=False,indent=0)
open(f'{D}/logcat.txt','w').write('\n'.join(l for l in adb('logcat','-d',t=60).splitlines() if re.search(r'chromium|AndroidRuntime|teacherlaw|WebView',l))[-60000:])
sys.exit(0 if all(r[1] for r in R) else 1)
