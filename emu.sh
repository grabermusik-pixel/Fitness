adb push /tmp/m.litertlm /data/local/tmp/m.litertlm > /dev/null; adb shell chmod 644 /data/local/tmp/m.litertlm
adb install -r $(ls app/build/outputs/apk/debug/*.apk) ; adb install -r $(ls app/build/outputs/apk/androidTest/debug/*.apk)
adb logcat -c
timeout 900 adb shell am instrument -w com.grabermusik.fitness.test/androidx.test.runner.AndroidJUnitRunner | tail -40 | tee -a /tmp/out/log.txt
adb logcat -d > /tmp/lc; grep "KITEST" /tmp/lc | cut -c1-900 >> /tmp/out/log.txt; echo "--- Abstuerze" >> /tmp/out/log.txt; grep -E "FATAL|AndroidRuntime: |Fatal signal|KI  +: |litert.*ERROR" /tmp/lc | head -40 | cut -c1-300 >> /tmp/out/log.txt
adb exec-out screencap -p > /tmp/out/screen.png || true
