"""BCU 원본에서 외부 전송 기능(Firebase, Drive)과 원본 서명 설정을 걷어냄. patch.py 전에 한 번 실행."""
import re, os, sys
R = sys.argv[1]
def rd(p): return open(p, encoding='utf-8').read()
def wr(p, s): open(p, 'w', encoding='utf-8').write(s)
p = R + '/app/build.gradle'; s = rd(p)
s = s.replace("    id 'com.google.firebase.crashlytics'\n    id 'com.google.gms.google-services'\n", "")
s = re.sub(r"    signingConfigs \{.*?\n    \}\n    compileSdk", "    compileSdk", s, flags=re.S)
s = s.replace("        signingConfig signingConfigs.release\n", "")
s = re.sub(r"    implementation (platform\()?'com.google.firebase.*\n", "", s)
s = re.sub(r"def getPassword\(\) \{.*?\n\}\n?", "def getPassword() { return UUID.randomUUID().toString() }\n", s, flags=re.S)
s = s.replace("    debugImplementation 'com.squareup.leakcanary:leakcanary-android:2.13'\n", "")
wr(p, s)
p = R + '/build.gradle'; s = rd(p)
s = s.replace("        classpath 'com.google.gms:google-services:4.4.1'\n", "")
s = re.sub(r"    id 'com.google.(gms|firebase).*\n", "", s)
wr(p, s)
J = R + '/app/src/main/java/com/mandarin/bcu/'
OLD = 'com.google.firebase.crashlytics.FirebaseCrashlytics'
for d, _, fs in os.walk(J):
    for f in fs:
        q = d + '/' + f; s = rd(q)
        if OLD in s: wr(q, s.replace(OLD, 'com.mandarin.bcu.androidutil.supports.FirebaseCrashlytics'))
wr(J + 'androidutil/supports/FirebaseCrashlytics.java', '''package com.mandarin.bcu.androidutil.supports;

import android.util.Log;

/** 외부 서버로 보내지 않고 기기 안 로그에만 남기는 대체 클래스 */
public final class FirebaseCrashlytics {
    private static final FirebaseCrashlytics INSTANCE = new FirebaseCrashlytics();
    private FirebaseCrashlytics() {}
    public static FirebaseCrashlytics getInstance() { return INSTANCE; }
    public void log(String msg) { Log.d("NyangPad", msg); }
    public void recordException(Throwable t) { Log.w("NyangPad", t); }
}
''')
L = '/java/com/mandarin/bcu/androidutil/supports/LeakCanaryManager.kt'
wr(R + '/app/src/debug' + L, rd(R + '/app/src/release' + L))
