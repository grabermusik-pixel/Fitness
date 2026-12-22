O=/tmp/out; P=com.grabermusik.fitness
adb shell wm size 1248x1828; adb shell wm density 400
adb install -r $(ls app/build/outputs/apk/debug/*.apk); adb install -r $(ls app/build/outputs/apk/androidTest/debug/*.apk)
adb shell pm grant $P android.permission.POST_NOTIFICATIONS || true; adb shell svc wifi disable; adb shell svc data disable
timeout 120 adb shell am instrument -w $P.test/androidx.test.runner.AndroidJUnitRunner | tail -8 | tee -a $O/log.txt
shot() { sleep 3; timeout 20 adb exec-out screencap -p > $O/$1.png; }
go() { adb shell am force-stop $P; adb shell am start -n $P/.MainActivity --es route "$1" > /dev/null; }
adb logcat -d | grep KITEST | cut -c1-600 >> $O/log.txt
go heute; sleep 7; shot heute1; adb shell input swipe 600 1500 600 350 600; shot heute2
go vital; sleep 7; shot vital1; adb shell input swipe 600 1500 600 350 600; shot vital2
go gesund; sleep 7; shot gesund1; adb shell input swipe 600 1500 600 350 600; shot gesund2
go ziele; sleep 7; shot ziele1; adb shell input swipe 600 1500 600 350 600; shot ziele2
go form; sleep 7; shot form1; adb shell input swipe 600 1500 600 350 600; shot form2
go koerper; sleep 7; shot koerper1; adb shell input swipe 600 1500 600 350 600; shot koerper2
go coach; sleep 7; shot coach1; adb shell input swipe 600 1500 600 350 600; shot coach2
go brain; sleep 7; shot brain1; adb shell input swipe 600 1500 600 350 600; shot brain2
go workout:hc-rad; sleep 7; shot workout1; adb shell input swipe 600 1500 600 350 600; shot workout2
go schlaf; sleep 7; shot schlaf1; adb shell input swipe 600 1500 600 350 600; shot schlaf2
go stress; sleep 7; shot stress1; adb shell input swipe 600 1500 600 350 600; shot stress2
go woche; sleep 7; shot woche1; adb shell input swipe 600 1500 600 350 600; shot woche2
go bioalter; sleep 7; shot bioalter1; adb shell input swipe 600 1500 600 350 600; shot bioalter2
go plan; sleep 7; shot plan1; adb shell input swipe 600 1500 600 350 600; shot plan2
adb logcat -d | grep -E "FATAL|AndroidRuntime: |Fatal signal" | head -30 | cut -c1-250 >> $O/log.txt; echo fertig >> $O/log.txt
