O=/tmp/out; P=com.grabermusik.fitness
adb shell wm size 1248x1828; adb shell wm density 400
adb install -r $(ls app/build/outputs/apk/debug/*.apk); adb install -r $(ls app/build/outputs/apk/androidTest/debug/*.apk)
adb shell pm grant $P android.permission.POST_NOTIFICATIONS || true; adb shell svc wifi disable; adb shell svc data disable
timeout 120 adb shell am instrument -w $P.test/androidx.test.runner.AndroidJUnitRunner | tail -8 | tee -a $O/log.txt
adb logcat -c
shot() { sleep 5; timeout 20 adb exec-out screencap -p > $O/$1.png; }
go() { adb shell am force-stop $P; adb shell am start -n $P/.MainActivity --es route "$1" > /dev/null; }
seed() { timeout 120 adb shell am instrument -w $P.test/androidx.test.runner.AndroidJUnitRunner > /dev/null; }
adb shell am force-stop $P; adb shell am start -n $P/.MainActivity > /dev/null; sleep 9; shot heute1; adb shell input swipe 600 1500 600 300 600; shot heute2; adb shell input swipe 600 1500 600 300 600; shot heute3
adb shell input tap 730 1700; shot fit1; adb shell input swipe 600 1500 600 300 600; shot fit2; adb shell input swipe 600 1500 600 300 600; shot fit3
go verlauf; sleep 8; adb shell input swipe 600 1500 600 500 600; shot verlauf3; adb shell input swipe 600 400 600 1600 300; sleep 1; adb shell input tap 730 740; shot monat
go ki; sleep 8; shot ki1; go geraet:x; sleep 8; adb shell input keyevent 4; shot geraet
adb logcat -d | grep -E "FATAL|AndroidRuntime: |Fatal signal" | head -30 | cut -c1-250 >> $O/log.txt; echo fertig >> $O/log.txt
