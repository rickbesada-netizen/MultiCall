package com.multicall.testplayer;

import android.app.*;
import android.content.Intent;
import android.media.*;
import android.os.IBinder;
import android.util.Log;

/** Behaves like a normal music app: asks for focus, pauses when it is taken away, resumes when it returns. */
public class Player extends Service {
    AudioTrack track;

    @Override public int onStartCommand(Intent i, int f, int id) {
        if (track != null) return START_NOT_STICKY;
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("p", "p", NotificationManager.IMPORTANCE_LOW));
        startForeground(1, new Notification.Builder(this, "p").setSmallIcon(android.R.drawable.ic_media_play).build());

        AudioAttributes attrs = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
        short[] pcm = new short[44100];
        for (int n = 0; n < pcm.length; n++) pcm[n] = (short) (8000 * Math.sin(2 * Math.PI * 440 * n / 44100));
        track = new AudioTrack.Builder().setAudioAttributes(attrs).setTransferMode(AudioTrack.MODE_STATIC)
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(44100).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(pcm.length * 2).build();
        track.write(pcm, 0, pcm.length);
        track.setLoopPoints(0, pcm.length, -1);

        AudioFocusRequest req = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attrs)
                .setOnAudioFocusChangeListener(new AudioManager.OnAudioFocusChangeListener() {
                    @Override public void onAudioFocusChange(int c) {
                        Log.i("TESTPLAYER", "FOCUS " + c);
                        if (c < 0) track.pause(); else track.play();
                    }
                    // Android identifies focus clients by this text; keep it unique per launch.
                    @Override public String toString() { return "player-" + android.os.Process.myPid(); }
                }).build();
        int r = getSystemService(AudioManager.class).requestAudioFocus(req);
        Log.i("TESTPLAYER", "REQUEST " + r);
        if (r == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) track.play();
        return START_NOT_STICKY;
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
