package android.media.audiopolicy;

import android.content.Context;
import android.media.AudioFocusInfo;
import android.os.Looper;

public class AudioPolicy {
    AudioPolicy() { }

    public abstract static class AudioPolicyFocusListener {
        public void onAudioFocusGrant(AudioFocusInfo afi, int requestResult) { }
        public void onAudioFocusLoss(AudioFocusInfo afi, boolean wasNotified) { }
        public void onAudioFocusRequest(AudioFocusInfo afi, int requestResult) { }
        public void onAudioFocusAbandon(AudioFocusInfo afi) { }
    }

    public static class Builder {
        public Builder(Context context) { }
        public Builder setLooper(Looper looper) { throw new RuntimeException("stub"); }
        public void setAudioPolicyFocusListener(AudioPolicyFocusListener l) { throw new RuntimeException("stub"); }
        public Builder setIsAudioFocusPolicy(boolean isFocusPolicy) { throw new RuntimeException("stub"); }
        public AudioPolicy build() { throw new RuntimeException("stub"); }
    }
}
