O=/tmp/out; P=com.grabermusik.fitness
adb shell wm size 1248x1828; adb shell wm density 400
adb install -r $(ls app/build/outputs/apk/debug/*.apk); adb install -r $(ls app/build/outputs/apk/androidTest/debug/*.apk)
adb shell pm grant $P android.permission.POST_NOTIFICATIONS || true; adb shell svc wifi disable; adb shell svc data disable
timeout 120 adb shell am instrument -w $P.test/androidx.test.runner.AndroidJUnitRunner | tail -8 | tee -a $O/log.txt
shot() { sleep 3; timeout 20 adb exec-out screencap -p > $O/$1.png; }
go() { adb shell am force-stop $P; adb shell am start -n $P/.MainActivity --es route "$1" > /dev/null; }
adb logcat -d | grep KITEST | cut -c1-600 >> $O/log.txt
tap() { adb shell uiautomator dump /sdcard/u.xml > /dev/null 2>&1; b=$(adb shell cat /sdcard/u.xml | tr '>' '\n' | grep -m1 "text=\"$1" | sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/'); set -- "$1" $b; if [ -z "$2" ]; then echo "TAP fehlt: $1" >> $O/log.txt; else adb shell input tap $((($2+$4)/2)) $((($3+$5)/2)); echo "TAP ok: $1" >> $O/log.txt; fi; }
adb shell wm size 1080x2520; adb shell wm density 420
go heute; sleep 15; shot z_heute; go neu; sleep 9; shot z_plus
go suche; sleep 8; adb shell input text Blutdrck; shot z_suche
go einstellungen; sleep 8; adb shell input swipe 500 1900 500 500 500; shot z_pos1; tap Darstellung; sleep 2; shot z_unter; adb shell input keyevent 4; shot z_pos2
go plan; sleep 9; for i in 1 2 3 4 5 6; do adb shell input swipe 500 1900 500 400 250; done; sleep 1; tap "Ziel l"; sleep 1; timeout 20 adb exec-out screencap -p > $O/z_undo1.png; tap "R.ckg"; sleep 1; go plan; sleep 8; shot z_undo2
adb shell wm size 1968x2184; adb shell wm density 420
go heute; sleep 15; shot b_heute; tap Fitness; sleep 2; shot b_fitness; tap Ziele; sleep 2; shot b_ziele; tap Vital; sleep 2; shot b_vital; tap Gesundheit; sleep 2; shot b_gesund
for r in koerper einstellungen befunde studio schlaf woche neu tagebuch; do go $r; sleep 8; shot b_$r; done
adb logcat -d | grep -E "FATAL|AndroidRuntime: |Fatal signal" | head -30 | cut -c1-250 >> $O/log.txt; echo fertig >> $O/log.txt
