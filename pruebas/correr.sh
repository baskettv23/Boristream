mkdir -p capturas
python3 pruebas/servidor.py > capturas/servidor.txt 2>&1 &
S=$!
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell settings put global window_animation_scale 0
adb shell settings put secure show_ime_with_hard_keyboard 0
adb logcat -c
timeout 1200 python3 pruebas/recorrido.py; R=$?
adb logcat -d -v time > capturas/logcat.txt
kill $S
exit $R
