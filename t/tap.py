import re,subprocess,sys
x=subprocess.run(['adb','shell','uiautomator dump /sdcard/u.xml >/dev/null; cat /sdcard/u.xml'],capture_output=True,text=True).stdout
m=re.findall(r'content-desc="'+re.escape(sys.argv[1])+r'[^"]*"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
print('tap',sys.argv[1],len(m))
if m:
    a=list(map(int,m[int(sys.argv[3]) if len(sys.argv)>3 else 0]));c=f'input tap {(a[0]+a[2])//2} {(a[1]+a[3])//2}'
    subprocess.run(['adb','shell',';'.join([c]*int(sys.argv[2] if len(sys.argv)>2 else 1))])
