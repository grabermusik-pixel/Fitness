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
go einstellungen; sleep 8; adb shell input swipe 500 1400 500 700 500; shot z_pos1; tap Darstellung; sleep 2; shot z_unter; adb shell input keyevent 4; shot z_pos2
go plan; sleep 9; for i in 1 2 3 4 5 6; do adb shell input swipe 500 1500 500 300 250; done; sleep 1; tap "Ziel l"; sleep 1; timeout 20 adb exec-out screencap -p > $O/z_undo1.png; tap "R.ckg"; sleep 1; go plan; sleep 8; shot z_undo2
go heute; sleep 12; adb shell input swipe 500 1500 500 500 500; adb shell input swipe 500 1500 500 500 500; shot h_pos1; tap Schlafenszeit; sleep 2; shot h_unter; adb shell input keyevent 4; shot h_pos2
go suche; sleep 8; adb shell input keyevent 4; adb shell input swipe 500 1500 500 300 300; shot h_suche
adb shell wm size 1968x2184; adb shell wm density 420
go heute; sleep 12; tap Vital; sleep 2; shot b_vital; tap Gesundheit; sleep 2; shot b_gesund; go plan; sleep 8; shot b_plan; go training; sleep 8; shot b_training; go tagebuch; sleep 8; shot b_tagebuch; go stress; sleep 8; shot b_stress
adb logcat -d | grep -E "FATAL|Caused by|Exception:|Fatal signal" | head -30 | cut -c1-250 >> $O/log.txt; echo fertig >> $O/log.txt
