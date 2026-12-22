O=/tmp/out; P=com.grabermusik.fitness
adb shell wm size 1248x1828; adb shell wm density 400
adb install -r $(ls app/build/outputs/apk/debug/*.apk); adb install -r $(ls app/build/outputs/apk/androidTest/debug/*.apk)
adb shell pm grant $P android.permission.POST_NOTIFICATIONS || true; adb shell svc wifi disable; adb shell svc data disable
timeout 120 adb shell am instrument -w $P.test/androidx.test.runner.AndroidJUnitRunner | tail -8 | tee -a $O/log.txt
shot() { sleep 3; timeout 20 adb exec-out screencap -p > $O/$1.png; }
go() { adb shell am force-stop $P; adb shell am start -n $P/.MainActivity --es route "$1" > /dev/null; }
adb logcat -d | grep KITEST | cut -c1-600 >> $O/log.txt
go schlaf; sleep 9; shot schlaf1; adb shell input swipe 600 1500 600 500 600; shot schlaf2; go plan; sleep 9; shot plan1; go bioalter; sleep 9; shot bioalter1; go stress; sleep 9; adb shell input swipe 600 1500 600 500 600; adb shell input swipe 600 700 600 1000 600; shot stress1; go heute; sleep 15; shot heute1
adb logcat -d | grep -E "FATAL|AndroidRuntime: |Fatal signal" | head -30 | cut -c1-250 >> $O/log.txt; echo fertig >> $O/log.txt
