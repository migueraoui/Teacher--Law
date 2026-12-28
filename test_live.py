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
    R.append(['device',True,sh('getprop ro.build.version.release').strip()]); log('live APK is the published one',os.path.exists('out/same'))
    ok,m=install('app.apk'); log('install 1.1',ok and code()=='2',m); launch(); find('المادة 2',30); log('1.1 fetches the site change',wait(lambda:'"next"' in prefs(),60),prefs()[-200:]); sh('am force-stop '+P); launch(); time.sleep(3)
    log('1.1 shows the link to the new version',find(TITLE,20)); shot('v11-link'); tap(find('المادة 2',6)); tap(find('حفظ المادة',6)); shot('saved'); back()
    tap(find(TITLE,8)); time.sleep(5); log('link leaves the app for the browser',P not in top().split('\n')[0],top().strip()[:110]); shot('browser')
    ok,m=install('out/live.apk','-r'); log('1.2 installs over 1.1',ok and code()=='3',m); launch(); find('المادة 2',30); time.sleep(12); shot('v12'); x=prefs(); log('1.2 is up to date with the live site','tag3' in x and '"next"' not in x and '"cur"' not in x and '"apk"' not in x,x[-200:]); log('no link and no question in 1.2',not any(TITLE in txt(n) for n in ui()))
    tap(find('المحفوظات',5,exact=True,last=True)); log('saved article kept',find('المادة 2',8)); shot('v12-saved')
    j=sh(f'dumpsys jobscheduler | grep -c "{P}/.Daily"'); log('background check is scheduled',int(re.sub(r'\D','',j) or 0)>0)
    c,con=crashes(); log('no crash',not c,c[:2]); log('no page errors',not con,con[:3])
try: main()
except Exception:
    import traceback; log('script error',False,traceback.format_exc()[-300:]); shot('error')
json.dump(R,open(f'{D}/result.json','w'),ensure_ascii=False,indent=0)
open(f'{D}/logcat.txt','w').write('\n'.join(l for l in adb('logcat','-d',t=60).splitlines() if re.search(r'chromium|AndroidRuntime|teacherlaw|WebView|PackageInstaller|JobScheduler',l))[-80000:])
sys.exit(0 if all(r[1] for r in R) else 1)
