#!/usr/bin/env bash
# AKREX TV emülatör testi: uygulamayı açar, ekran görüntüsü alır ve gerçek kanalları tek tek oynatır.
set -u
APK="$1"; PKG="$2"; IDS="$3"
mkdir -p shots
tapText() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
  b=$(python3 tools/find_text.py /tmp/ui.xml "$1")
  if [ -n "$b" ]; then adb shell input tap $b; echo "tapped $1 at $b"; return 0; fi
  return 1
}
adb root >/dev/null 2>&1; sleep 3
adb install -r "$APK"
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb logcat -c
adb shell am start -W -n "$PKG/com.akrex.tv.MainActivity"
sleep 1.2
adb exec-out screencap -p > shots/00_acilis.png
sleep 14
tapText "Wait" >/dev/null 2>&1; sleep 1
adb exec-out screencap -p > shots/01_ana_sayfa.png
if [ "${UPDATE_TEST:-false}" = "true" ]; then
  tapText "Şimdi Güncelle"; sleep 25
  adb exec-out screencap -p > shots/u1_guncelleme.png
  tapText "Allow from this source" && { sleep 2; adb shell input keyevent 4; sleep 3; }
  adb exec-out screencap -p > shots/u2_izin.png
  tapText "Şimdi Güncelle" || tapText "Kur" || true; sleep 15
  adb exec-out screencap -p > shots/u3_kurulum.png
  tapText "Update" || tapText "UPDATE" || tapText "Install" || tapText "INSTALL" || true; sleep 25
  adb exec-out screencap -p > shots/u4_sonuc.png
  echo "Kurulu sürüm: $(adb shell dumpsys package com.akrex.tv.debug | grep -m2 -E 'versionName|versionCode' | tr -s ' ' | tr '\n' ' ')" | tee -a shots/result.txt
  exit 0
fi
adb shell input swipe 540 1700 540 700 500; sleep 3
adb exec-out screencap -p > shots/02_ana_sayfa_asagi.png
adb shell input swipe 540 1700 540 700 500; sleep 3
adb exec-out screencap -p > shots/03_ana_sayfa_alt.png
adb shell input swipe 540 700 540 1900 300; adb shell input swipe 540 700 540 1900 300; sleep 2
# Alt menü: Canlı TV sekmesi (ekranın altında 2. öğe)
W=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1 | cut -dx -f1); H=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1 | cut -dx -f2)
adb shell input tap $((W*3/10)) $((H*91/100)); sleep 5
adb exec-out screencap -p > shots/04_canli_tv.png
adb shell input tap $((W*9/10)) $((H*91/100)); sleep 4
adb exec-out screencap -p > shots/05_ayarlar.png
# Arama
adb shell input tap $((W*91/100)) $((H*6/100)); sleep 2
adb shell input text "trt"; sleep 3
adb exec-out screencap -p > shots/06_arama.png
adb shell input keyevent 4; adb shell input keyevent 4; sleep 2
# Menü
adb shell input tap $((W*7/100)) $((H*6/100)); sleep 2
adb exec-out screencap -p > shots/07_menu.png
tapText "Ücretsiz Filmler"; sleep 5
adb exec-out screencap -p > shots/11_filmler.png
adb shell input keyevent 4; sleep 2
adb shell input tap $((W*7/100)) $((H*6/100)); sleep 2
tapText "Tekrar İzle"; sleep 6
adb exec-out screencap -p > shots/08_tekrar_izle.png
adb shell input swipe 540 1600 540 700 400; sleep 3
adb exec-out screencap -p > shots/09_tekrar_izle_asagi.png
adb shell input swipe 540 700 540 1700 300; sleep 2
tapText "Wait" >/dev/null 2>&1
tapText "TAM BÖLÜM" && sleep 40
adb exec-out screencap -p > shots/10_bolum_oynatici.png
adb shell dumpsys activity activities | grep -m1 -o "VideoPlayerActivity" && echo "BOLUM_OYNATICI_ACIK" | tee -a shots/result.txt
adb logcat -d -s AkrexVideo:I AkrexVideo:W chromium:I | grep -E "YT_|Uncaught|ERR" | tail -5 | tee -a shots/result.txt
adb shell dumpsys package com.google.android.webview | grep -m1 versionName | tee -a shots/result.txt
adb shell input keyevent 4; sleep 2

i=0
for id in ${IDS//,/ }; do
  i=$((i+1))
  adb shell am force-stop "$PKG" >/dev/null 2>&1
  adb logcat -c
  adb shell am start -n "$PKG/com.akrex.tv.player.PlayerActivity" --es channel_id "$id" --esal channel_ids "$id" >/dev/null
  ok=0
  for t in $(seq 1 30); do
    sleep 1
    if adb logcat -d -s AkrexPlayer:I | grep -q "PLAYING id=$id"; then ok=1; break; fi
    if adb logcat -d -s AkrexPlayer:W | grep -q "FAILED id=$id"; then break; fi
  done
  sleep 4
  safe=$(echo "$id" | tr -c 'A-Za-z0-9._-' '_')
  adb exec-out screencap -p > "shots/play_${i}_${safe}.png"
  video=$(adb logcat -d -s AkrexPlayer:I | grep -o "VIDEO id=$id [0-9x]*" | tail -1 | awk '{print $3}')
  crash=$(adb logcat -d -b crash | grep -c "FATAL EXCEPTION" || true)
  if [ "$ok" = 1 ]; then echo "OYNADI   $id ${video:-?}" | tee -a shots/result.txt
  else echo "OYNAMADI $id $(adb logcat -d -s AkrexPlayer:W | tail -2 | tr '\n' ' ')" | tee -a shots/result.txt; fi
  [ "$crash" != "0" ] && echo "ÇÖKME $id" | tee -a shots/result.txt
done
adb logcat -d -b crash > shots/crash_log.txt
echo "---"; cat shots/result.txt
