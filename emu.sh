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
go heute; sleep 14; shot m_home; tap Gut; sleep 2; shot m_sheet; tap Dankbar; tap Familie; adb shell input swipe 500 1500 500 500 400; shot m_sheet2; tap Fertig; sleep 1; shot m_home2
go stimmung; sleep 8; shot m_monat; adb shell input swipe 500 1500 500 400 500; shot m_monat2; adb shell input swipe 500 1500 500 400 500; shot m_monat3
go stimmung; sleep 6; tap Woche; sleep 1; shot m_woche; tap Jahr; sleep 1; shot m_jahr; go neu; sleep 6; tap Stimmung; sleep 2; shot m_neu; go verlauf; sleep 6; shot m_verlauf
adb shell wm size 1968x2184; go stimmung; sleep 8; shot b_stimmung; go heute; sleep 10; shot b_heute
adb logcat -d | grep -E "FATAL|Fatal signal" | head -30 | cut -c1-250 >> $O/log.txt; echo fertig >> $O/log.txt
