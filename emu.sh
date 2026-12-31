O=/tmp/out; P=com.grabermusik.fitness
adb shell wm size 1248x1828; adb shell wm density 400
adb install -r $(ls app/build/outputs/apk/debug/*.apk); adb install -r $(ls app/build/outputs/apk/androidTest/debug/*.apk)
adb shell pm grant $P android.permission.POST_NOTIFICATIONS || true; adb shell svc wifi disable; adb shell svc data disable
timeout 120 adb shell am instrument -w $P.test/androidx.test.runner.AndroidJUnitRunner | tail -8 | tee -a $O/log.txt
shot() { sleep 3; timeout 20 adb exec-out screencap -p > $O/$1.png; }
go() { adb shell am force-stop $P; adb shell am start -n $P/.MainActivity --es route "$1" > /dev/null; }
adb logcat -d | grep KITEST | cut -c1-600 >> $O/log.txt
tap() { adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1; b=$(adb shell cat /sdcard/u.xml | tr '>' '\n' | grep -m1 "text=\"$1" | sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/'); set -- "$1" $b; if [ -z "$2" ]; then echo "TAP fehlt: $1" >> $O/log.txt; else adb shell input tap $((($2+$4)/2)) $((($3+$5)/2)); echo "TAP ok: $1" >> $O/log.txt; fi; }
adb shell wm size 1080x1920; adb shell wm density 420
adb logcat -G 16M; go heute; sleep 14; adb shell input tap 980 170; sleep 2; tap Stimmung; sleep 2; shot n_leer; tap Schlecht; sleep 2; tap Angst; tap Weitere; sleep 1; shot n_angst; for i in 1 2 3; do adb shell input swipe 500 1500 500 400 400; done; tap Streit; tap "L.schen"; sleep 1; timeout 20 adb exec-out screencap -p > $O/n_weg.png; tap R.ckg; sleep 2; shot n_wieder
go stimmung; sleep 10; shot n_seite; adb logcat -b crash -d | grep -c fitness >> $O/log.txt
adb logcat -d | grep -E "FATAL|Fatal signal" | head -30 | cut -c1-250 >> $O/log.txt; echo fertig >> $O/log.txt
