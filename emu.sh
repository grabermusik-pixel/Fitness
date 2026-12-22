O=/tmp/out; P=com.grabermusik.fitness
adb shell wm size 1248x1828; adb shell wm density 400
adb install -r $(ls app/build/outputs/apk/debug/*.apk); adb install -r $(ls app/build/outputs/apk/androidTest/debug/*.apk)
for x in POST_NOTIFICATIONS; do adb shell pm grant $P android.permission.$x || true; done
timeout 120 adb shell am instrument -w $P.test/androidx.test.runner.AndroidJUnitRunner | tail -8 | tee -a $O/log.txt
adb logcat -c
shot() { sleep 5; timeout 20 adb exec-out screencap -p > $O/$1.png; }
go() { adb shell am force-stop $P; adb shell am start -n $P/.MainActivity --es route "$1" > /dev/null; }
adb shell am force-stop $P; adb shell am start -n $P/.MainActivity > /dev/null; sleep 6; shot heute1; adb shell input swipe 600 1500 600 200 300; shot heute2; adb shell input swipe 600 1500 600 200 300; shot heute3
for r in fitness verlauf belastung aktivitaet ki geraet:neu studio; do go $r; shot ${r%%:*}1; adb shell input swipe 600 1500 600 250 300; shot ${r%%:*}2; done
adb logcat -d | grep -E "FATAL|AndroidRuntime: |Fatal signal" | head -30 | cut -c1-250 >> $O/log.txt; echo fertig >> $O/log.txt
