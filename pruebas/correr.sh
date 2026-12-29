mkdir -p capturas
python3 pruebas/servidor.py > capturas/servidor.txt 2>&1 &
S=$!
adb logcat -c
# Actualizar encima de la primera versión publicada no debe romper la base de datos.
adb install anterior.apk && adb shell am start -W -n com.boristream.app/.MainActivity && sleep 10
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell am start -W -n com.boristream.app/.MainActivity && sleep 12
adb exec-out screencap -p > capturas/00-actualizada.png
if adb logcat -d -b crash | grep -q com.boristream.app || ! adb shell pidof com.boristream.app; then
  echo "FALLA actualizar desde la 1.0.6"; adb logcat -d -b crash; kill $S; exit 1
fi
echo "OK    actualizar desde la 1.0.6"
adb shell pm clear com.boristream.app
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell settings put global window_animation_scale 0
adb shell settings put secure show_ime_with_hard_keyboard 0
adb logcat -c
timeout 1200 python3 pruebas/recorrido.py; R=$?
adb logcat -d -v time > capturas/logcat.txt
kill $S
exit $R
