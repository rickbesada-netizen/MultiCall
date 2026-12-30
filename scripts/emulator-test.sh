#!/usr/bin/env bash
# Real incoming call on an emulator, with and without Call Mode, while a music app is playing.
set -u
PLAYER=com.multicall.testplayer
adb install -r -g app/build/outputs/apk/debug/app-debug.apk
adb install -r -g testplayer/build/outputs/apk/debug/testplayer-debug.apk
APK=$(adb shell pm path com.multicall.audio | tr -d '\r' | sed 's/package://')
echo "Android API $(adb shell getprop ro.build.version.sdk) APK $APK"

player_uid() { adb shell pm list packages -U $PLAYER | tr -d '\r' | sed 's/.*uid://'; }
run_call() { # $1 = label
  adb shell am force-stop $PLAYER; adb logcat -c
  adb shell am start -n $PLAYER/.Main >/dev/null; sleep 5
  adb emu gsm call 5551234; sleep 5
  adb shell input keyevent KEYCODE_CALL; sleep 6
  echo "[$1] call state: $(adb shell dumpsys telephony.registry | grep -m1 mCallState | tr -d '\r')"
  INCALL=$(adb shell dumpsys telephony.registry | grep -c 'mCallState=2')
  adb shell dumpsys audio > dump-$1.txt
  LOG=$(adb logcat -d -s TESTPLAYER:I | tr -d '\r' | grep TESTPLAYER:); echo "$LOG"
  LINE=$(grep "AudioPlaybackConfiguration.*u/pid:$(player_uid)/" dump-$1.txt | grep -m1 state:); echo "[$1] $LINE"
  grep -E "call: muting|mMode|mode \(|External focus|MODE_IN" dump-$1.txt | tail -8
  LOSSES=$(echo "$LOG" | grep -c "FOCUS -"); PLAYING=$(echo "$LINE" | grep -c state:started)
  adb emu gsm cancel 5551234; sleep 4
}
fail=0
run_call baseline
[ "$INCALL" -gt 0 ] || { echo "FAIL: call was not active"; fail=1; }
[ "$LOSSES" -gt 0 ] || { echo "FAIL: expected Android to pause music without Call Mode"; fail=1; }

# Same command as CallMixer.startCommand()
LOGF=/data/local/tmp/multicall_mixer.log
adb shell "rm -f $LOGF; CLASSPATH=$APK setsid nohup app_process /system/bin --nice-name=multicall_mixer com.multicall.audio.CallMixer >$LOGF 2>&1 </dev/null &"
sleep 6; adb shell cat $LOGF
adb shell "grep -q READY $LOGF" || { echo "FAIL: mixer did not start"; exit 1; }
echo "running pid: $(adb shell "pgrep -f 'multicall_[m]ixer'")"
run_call callmode
adb shell cat $LOGF
[ "$INCALL" -gt 0 ] || { echo "FAIL: call was not active"; fail=1; }
[ "$LOSSES" -eq 0 ] || { echo "FAIL: music app lost focus"; fail=1; }
[ "$PLAYING" -gt 0 ] || { echo "FAIL: music app not playing during call"; fail=1; }
echo "$LINE" | grep -q "muted:.*[a-zA-Z]*[vV]olume" && { echo "FAIL: music muted"; fail=1; }

adb shell "pkill -f 'multicall_[m]ixer'"; sleep 2
[ -z "$(adb shell "pgrep -f 'multicall_[m]ixer'")" ] || { echo "FAIL: mixer still running"; fail=1; }
run_call after-off
[ "$LOSSES" -gt 0 ] || { echo "FAIL: turning Call Mode off did not restore normal behaviour"; fail=1; }

# App opens without crashing
adb logcat -c; adb shell am start -W -n com.multicall.audio/.MainActivity; sleep 4
adb exec-out screencap -p > screen.png
adb logcat -d | grep -A15 "FATAL EXCEPTION" | grep -q com.multicall.audio && { echo "FAIL: app crashed"; fail=1; }
[ $fail -eq 0 ] && echo "ALL PASSED"
exit $fail
