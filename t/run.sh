AB=$(which adb); adb() { timeout 60 $AB "$@" < /dev/null || echo "TIMEOUT/ERR $? adb $1 $2 $3 $4"; }; set -x
K=com.afrousapl.polperro30l; mkdir -p shots; python3 -u t/fake.py > fake.log 2>&1 &
adb root; sleep 3; timeout 60 $AB wait-for-device; adb install -r -g app/build/outputs/apk/debug/app-debug.apk
adb shell appwidget grantbind --package $K --user 0
adb shell "run-as $K mkdir -p shared_prefs"; echo '<map><string name="ip">10.0.2.2</string><string name="mac">aabbcc112233</string><string name="mid">13805</string><string name="ver">V1.2.1</string></map>' > u.xml; adb push u.xml /data/local/tmp/u.xml; adb shell chmod 644 /data/local/tmp/u.xml; adb shell "run-as $K sh -c 'cat /data/local/tmp/u.xml > shared_prefs/unit.xml'"
T() { timeout 60 $AB shell "uiautomator dump /sdcard/u.xml >/dev/null; cat /sdcard/u.xml" | grep -oE 'text="[^"]+"' | tr '\n' ' '; echo; }
P() { timeout 90 python3 - "$1" <<'Y'
import re,subprocess,sys
x=subprocess.run(['adb','shell','uiautomator dump /sdcard/u.xml >/dev/null; cat /sdcard/u.xml'],capture_output=True,text=True).stdout
m=re.search(r'text="'+sys.argv[1]+r'"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x,re.I);print('press',sys.argv[1],bool(m))
if m:
    a=list(map(int,m.groups()));subprocess.run(['adb','shell',f'input tap {(a[0]+a[2])//2} {(a[1]+a[3])//2}'])
Y
}
adb shell settings put secure install_non_market_apps 1
adb shell am start -n $K/.MainActivity; sleep 15; T; adb exec-out screencap -p > shots/a.png; P "Download and install"; sleep 14; T; adb exec-out screencap -p > shots/b.png; P "Next"; sleep 1; P "Install"; sleep 12; T; adb exec-out screencap -p > shots/c.png
adb shell settings put secure install_non_market_apps 0; adb shell am force-stop $K; adb shell am start -n $K/.MainActivity; sleep 14; T; P "Download and install"; sleep 14; T; adb exec-out screencap -p > shots/d.png
adb shell run-as $K cat files/log.txt
