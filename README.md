# MultiCall

Keeps music playing through phone calls and meetings on Android. Needs the Shizuku app running and MultiCall allowed in it.

## Call Mode

Turn it on before a call (not during one) and calls no longer pause or mute music. It works by acting as Android's audio focus policy from a small shell process, so it isn't tied to Samsung. Needs Android 13+; Android 12 and older use a basic, untested fallback. Turn it on again after a restart.

`scripts/emulator-test.sh` checks it with a real incoming call on Android 13 to 16.

## What each control does

- **Mute (PLAY_AUDIO)**: silences the app's own sound, e.g. Duolingo.
- **Stop pausing / ducking my music (TAKE_AUDIO_FOCUS)**: the app can no longer pause or lower other audio. It still makes its own sound.
- **Restore**: puts both back to Android's default.

Quick fixes: Mute Duolingo, and stop Teams / Zoom / Meet ducking music (apply before joining the call).

Android limits media to roughly call volume during a call, so raise Call volume if music is too quiet.

## Download

https://github.com/rickbesada-netizen/MultiCall/releases/download/android-latest/MultiCall.apk
