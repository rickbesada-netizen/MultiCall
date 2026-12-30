package com.multicall.audio;

import android.content.AttributionSource;
import android.content.Context;
import android.content.ContextWrapper;
import android.media.AudioAttributes;
import android.media.AudioFocusInfo;
import android.media.AudioManager;
import android.media.audiopolicy.AudioPolicy;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Call Mode. Runs as its own process with shell rights (started through Shizuku), NOT inside the app.
 *
 * Normally, when a call starts Android takes "audio focus" away from the music app (it pauses) and
 * mutes every media player. While this process is alive it is Android's audio focus policy, so it
 * answers those requests instead: calls are approved, and nobody else is told to stop.
 *
 * Android removes the policy by itself when this process ends, so killing it restores normal behaviour.
 * Needs Android 13+, where the shell user has MODIFY_AUDIO_ROUTING.
 */
public final class CallMixer {

    static final String PROCESS = "multicall_mixer";
    static final String LOG = "/data/local/tmp/multicall_mixer.log";
    static final String IN_CALL = "CALL ACTIVE";
    static final String SHELL_PACKAGE = "com.android.shell";
    static final int SHELL_UID = 2000;

    /** Shell command that starts this process detached from its parent. */
    static String startCommand(String apk) {
        return "rm -f " + LOG + "; CLASSPATH=" + apk + " setsid nohup app_process /system/bin --nice-name="
                + PROCESS + " com.multicall.audio.CallMixer >" + LOG + " 2>&1 </dev/null &";
    }

    static AudioManager audio;
    static AudioPolicy policy;
    static Method setResult, dispatch;
    /** Music / video / game apps currently playing, by focus client id. */
    static final Map<String, AudioFocusInfo> media = new LinkedHashMap<>();

    public static void main(String[] args) {
        try {
            Looper.prepareMainLooper();
            Context context = new ShellContext(systemContext());

            Constructor<AudioManager> ctor = AudioManager.class.getDeclaredConstructor(Context.class);
            ctor.setAccessible(true);
            audio = ctor.newInstance(context);
            setResult = AudioManager.class.getMethod("setFocusRequestResult",
                    AudioFocusInfo.class, int.class, AudioPolicy.class);
            dispatch = AudioManager.class.getMethod("dispatchAudioFocusChange",
                    AudioFocusInfo.class, int.class, AudioPolicy.class);

            AudioPolicy.Builder builder = new AudioPolicy.Builder(context);
            builder.setLooper(Looper.getMainLooper());
            builder.setAudioPolicyFocusListener(new Listener());
            builder.setIsAudioFocusPolicy(true);
            policy = builder.build();

            // Taking over while a call holds focus would leave that call's lock behind and block music later.
            // Android releases it a few seconds after hanging up, so allow for that.
            for (int i = 0; callHoldsFocus(); i++) {
                if (i >= 10) { log(IN_CALL); System.exit(2); }
                Thread.sleep(500);
            }

            int result = (int) AudioManager.class.getMethod("registerAudioPolicy", AudioPolicy.class)
                    .invoke(audio, policy);
            if (result != 0) throw new IllegalStateException("Android refused the audio policy (" + result + ")");
            log("READY");
            Looper.loop();
        } catch (Throwable t) {
            Throwable cause = t.getCause() != null ? t.getCause() : t;
            log("FAILED " + cause);
            t.printStackTrace();
            System.exit(1);
        }
    }

    static boolean callHoldsFocus() throws Exception {
        Process p = new ProcessBuilder("dumpsys", "audio").redirectErrorStream(true).start();
        boolean found = false;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
            String line;
            while ((line = r.readLine()) != null) {
                // Live focus entries only ("source:"), not the event history further down.
                if (line.contains("source:") && line.contains("AudioFocus_For_Phone_Ring_And_Calls")) found = true;
            }
        }
        p.waitFor();
        return found;
    }

    static final class Listener extends AudioPolicy.AudioPolicyFocusListener {
        @Override
        public void onAudioFocusRequest(AudioFocusInfo afi, int requestResult) {
            log("request " + describe(afi));
            // Answer first: the requesting app is blocked for up to 250 ms waiting for this.
            call(setResult, afi, AudioManager.AUDIOFOCUS_REQUEST_GRANTED);
            if (!isMedia(afi)) return; // calls, ringtones, notifications: nobody gets paused or lowered

            // Two music apps shouldn't play over each other, so a new one still replaces the old one.
            if (afi.getGainRequest() == AudioManager.AUDIOFOCUS_GAIN) {
                for (AudioFocusInfo other : new ArrayList<>(media.values())) {
                    if (other.getClientUid() == afi.getClientUid()) continue;
                    media.remove(other.getClientId());
                    call(dispatch, other, AudioManager.AUDIOFOCUS_LOSS);
                }
                media.put(afi.getClientId(), afi);
            }
        }

        @Override
        public void onAudioFocusAbandon(AudioFocusInfo afi) {
            log("abandon " + describe(afi));
            media.remove(afi.getClientId());
        }
    }

    static boolean isMedia(AudioFocusInfo afi) {
        AudioAttributes a = afi.getAttributes();
        int usage = a == null ? AudioAttributes.USAGE_UNKNOWN : a.getUsage();
        return usage == AudioAttributes.USAGE_MEDIA || usage == AudioAttributes.USAGE_GAME;
    }

    static void call(Method m, AudioFocusInfo afi, int value) {
        try {
            m.invoke(audio, afi, value, policy);
        } catch (Exception e) {
            log(m.getName() + " failed: " + (e.getCause() != null ? e.getCause() : e));
        }
    }

    static String describe(AudioFocusInfo afi) {
        return afi.getPackageName() + " usage=" + (afi.getAttributes() == null ? "?" : afi.getAttributes().getUsage())
                + " gain=" + afi.getGainRequest();
    }

    static void log(String s) {
        System.out.println(s);
        System.out.flush();
    }

    static Context systemContext() throws Exception {
        Class<?> at = Class.forName("android.app.ActivityThread");
        Constructor<?> c = at.getDeclaredConstructor();
        c.setAccessible(true);
        Object thread = c.newInstance();
        Field current = at.getDeclaredField("sCurrentActivityThread");
        current.setAccessible(true);
        current.set(null, thread);
        Field system = at.getDeclaredField("mSystemThread");
        system.setAccessible(true);
        system.setBoolean(thread, true);
        return (Context) at.getDeclaredMethod("getSystemContext").invoke(thread);
    }

    /** Android checks that the caller's package matches its uid, so identify as the shell. */
    static final class ShellContext extends ContextWrapper {
        ShellContext(Context base) { super(base); }
        @Override public String getPackageName() { return SHELL_PACKAGE; }
        @Override public String getOpPackageName() { return SHELL_PACKAGE; }
        @Override public Context getApplicationContext() { return this; }
        @Override public AttributionSource getAttributionSource() {
            return new AttributionSource.Builder(SHELL_UID).setPackageName(SHELL_PACKAGE).build();
        }
    }
}
