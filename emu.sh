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
adb shell cmd shortcut get-shortcuts --flags 15 $P | grep -E "id=|shortLabel" | cut -c1-200 >> $O/log.txt; adb shell dumpsys shortcut | grep -A3 "ShortcutInfo {id=" | grep -oE "id=[a-z]+|shortLabel=[^,]*" >> $O/log.txt
go heute; sleep 14; adb shell "input motionevent DOWN 500 700; for y in 800 900 1000 1100 1200 1300; do input motionevent MOVE 500 \$y; done"; timeout 20 adb exec-out screencap -p > $O/c_pull.png; adb shell input motionevent UP 500 1300; timeout 20 adb exec-out screencap -p > $O/c_pull2.png; sleep 5
adb shell input swipe 500 1400 500 1050 600; shot c_pos1; tap Heimtrainer; sleep 2; shot c_unter; adb shell input keyevent 4; shot c_pos2
adb shell input swipe 500 700 500 1500 200; sleep 6; adb shell input tap 980 170; shot c_plus
adb logcat -d | grep -E "FATAL|Fatal signal" | head -30 | cut -c1-250 >> $O/log.txt; echo fertig >> $O/log.txt
