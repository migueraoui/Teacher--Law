exec(open('test.py').read().split('\ndef same(')[0])
PREF=f'/data/data/{P}/shared_prefs/site.xml'
code=lambda:(re.findall(r'versionCode=(\d+)',sh(f'dumpsys package {P}')) or ['?'])[0]
prefs=lambda:' '.join(sh('cat '+PREF).split())
def root(): adb('root'); time.sleep(5); adb('wait-for-device')
def wait(f,t):
    e=time.time()+t
    while time.time()<e:
        if f(): return True
        time.sleep(2)
    return False
def button(*names):
    for n in ui():
        if (n.get('text','').strip().lower() in names) and 'Button' in n.get('class',''): return n
TITLE='نسخة جديدة من التطبيق'
def main():
    for _ in range(60):
        if '1' in sh('getprop sys.boot_completed') and 'package:android' in sh('pm list packages'): break
        time.sleep(3)
    time.sleep(12); sh('settings put global hide_error_dialogs 1'); sh('wm dismiss-keyguard'); sh('input keyevent 82'); adb('logcat','-G','8M'); adb('logcat','-c'); root()
    if API<26: sh('settings put secure install_non_market_apps 1')
    R.append(['device',True,sh('getprop ro.build.version.release').strip()])
    # 1. تعديل الموقع يظهر في الفتح نفسه
    ok,m=install('out/first.apk'); log('install 1.2',ok and code()=='3',m)
    launch(); shot('first-open'); log('site change shown in the same opening',wait(lambda:'"cur"' in prefs() and '"trial"' not in prefs(),60),prefs()[-300:])
    # 2. نافذة النسخة الجديدة
    d=find(TITLE,60); time.sleep(1); shot('dialog'); log('new version offered',d,prefs()[-200:]); log('still 1.2 before the tap',code()=='3')
    tap(find('لاحقا',5)); tap(find('المادة 2',6) or {'bounds':'[500,1060][580,1140]'}); time.sleep(1); tap(find('حفظ المادة',5) or {'bounds':'[65,90][145,170]'}); shot('article-saved')
    sh('am force-stop '+P); launch(); time.sleep(9); log('not asked twice the same day',not any(TITLE in txt(n) for n in ui()))
    sh('am force-stop '+P); time.sleep(1); sh(f"sed '/\"told\"/d' {PREF} > /data/local/tmp/p.xml && cat /data/local/tmp/p.xml > {PREF}"); launch(); d=find(TITLE,40); tap(find('تحديث',5,exact=True)); time.sleep(3); shot('after-update-tap')
    # 3. السماح مرة واحدة
    if API>=26:
        t=top(); log('asks for the one-time permission','com.android.settings' in t,t.strip()[:120])
        sw=find('Allow from this source',6); tap(sw); time.sleep(2); shot('permission'); log('permission is on',sh(f'appops get {P} REQUEST_INSTALL_PACKAGES').strip().split(';')[0].endswith('allow'),sh(f'appops get {P} REQUEST_INSTALL_PACKAGES').strip()[:100])
        if P not in top(): back()
        if P not in top() and 'packageinstaller' not in top(): launch()
        time.sleep(3); shot('back-in-app')
    asked=False
    for _ in range(25):
        if code()=='4': break
        b=button('update','install','تحديث')
        if b and 'packageinstaller' in b.get('package',''): asked=True; shot('system-confirm'); tap(b)
        time.sleep(2)
    log('1.3 installed itself',wait(lambda:code()=='4',40),f'version code {code()}, system asked to confirm: {asked}')
    if API>=31: log('no system question on Android 12+',not asked)
    time.sleep(4); launch(); time.sleep(6); shot('after'); log('new version opens',P in top()); x=prefs(); x=x[:180]+' ... '+sh(f'ls -l /data/data/{P}/no_backup/apk') if '"apk"' in x else x; log('update files cleaned','"apk"' not in x and not sh(f'ls /data/data/{P}/no_backup/apk').strip().endswith('.apk'),x[-200:])
    log('saved article kept','25-54-2' in sh(f'grep -rah -o "25-54-2" /data/data/{P}/app_webview | head -1'))
    j=sh(f'dumpsys jobscheduler | grep -c "{P}/.Daily"'); log('background check is scheduled',int(re.sub(r'\D','',j) or 0)>0,j.strip())
    w=find('حول النصوص',1); 
    # 4. القراءة لا تنقطع: التحديث يصل في الخلفية ثم يعود المستعمل إلى مكانه
    adb('uninstall',P); sh('svc wifi disable'); sh('svc data disable'); time.sleep(4); install('out/first.apk'); launch(); time.sleep(3); tap(find('المادة 2',8) or {'bounds':'[500,1060][580,1140]'}); time.sleep(2); sh('input swipe 500 1300 500 800 400'); time.sleep(2); a=shot('reading')
    sh('svc wifi enable'); sh('svc data enable'); time.sleep(15); sh(f'cmd jobscheduler run -f {P} 1'); log('background check gets the site change',wait(lambda:'"next"' in prefs(),60),prefs()[-200:]); log('page not touched while reading','"cur"' not in prefs())
    sh('input keyevent 3'); time.sleep(3); launch(); time.sleep(5); b=shot('back-to-reading'); log('change applied on return','"cur"' in prefs() and '"trial"' not in prefs(),prefs()[-200:])
    f=lambda i:list(i.crop((0,200,1080,1500)).convert('L').resize((90,120)).getdata()); df=sum(abs(x-y) for x,y in zip(f(a),f(b)))/10800 if a and b else 999; log('same article, same place',df<10,round(df,1))
    # 5. التطبيق مغلق: يثبّت النظام النسخة الجديدة وحده
    if API>=31:
        adb('uninstall',P); install('out/first.apk'); launch(); time.sleep(4); sh(f'appops set {P} REQUEST_INSTALL_PACKAGES allow'); sh('input keyevent 3'); time.sleep(4); sh('am kill '+P); time.sleep(3)
        log('closed, still 1.2',code()=='3' and not sh('pidof '+P).strip(),sh('pidof '+P)); sh(f'cmd jobscheduler run -f {P} 1'); log('installed alone while closed',wait(lambda:code()=='4',90),'version code '+code()); shot('home-screen')
        launch(); time.sleep(5); shot('after-silent'); log('opens after the silent update',P in top())
    c,con=crashes(); log('no crash',not c,c[:2]); log('no page errors',not con,con[:3])
try: main()
except Exception:
    import traceback; log('script error',False,traceback.format_exc()[-300:]); shot('error')
json.dump(R,open(f'{D}/result.json','w'),ensure_ascii=False,indent=0)
open(f'{D}/logcat.txt','w').write('\n'.join(l for l in adb('logcat','-d',t=60).splitlines() if re.search(r'chromium|AndroidRuntime|teacherlaw|WebView|PackageInstaller|JobScheduler',l))[-80000:])
sys.exit(0 if all(r[1] for r in R) else 1)
