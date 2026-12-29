package com.luohaowen.dayflow;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

class AlarmTone {
    private final Context context;
    private final AudioManager audioManager;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private MediaPlayer player;
    private AudioFocusRequest focusRequest;
    private boolean running;
    private int maxVolume;
    private int targetVolume;
    private boolean atMax;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (!running) {
                return;
            }
            applyVolume();
            handler.postDelayed(this, atMax ? 250L : 800L);
        }
    };

    AlarmTone(Context context) {
        this.context = context.getApplicationContext();
        this.audioManager = (AudioManager) this.context.getSystemService(Context.AUDIO_SERVICE);
    }

    void start(String soundUri) {
        start(soundUri, false);
    }

    void start(String soundUri, boolean atMax) {
        if (running) {
            return;
        }
        running = true;
        this.atMax = atMax;
        if (audioManager != null) {
            AudioAttributes attributes = DayFlowApp.alarmAttributes();
            focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(attributes)
                    .build();
            audioManager.requestAudioFocus(focusRequest);
            maxVolume = Math.max(1, audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM));
            int current = audioManager.getStreamVolume(AudioManager.STREAM_ALARM);
            targetVolume = atMax ? maxVolume : Math.min(maxVolume, Math.max(current, Math.max(1, (int) (maxVolume * 0.35f))));
            if (atMax) applyVolume();
        }
        Uri uri = DayFlowApp.defaultAlarmUri();
        if (soundUri != null && !soundUri.trim().isEmpty()) {
            try {
                uri = Uri.parse(soundUri);
            } catch (Exception ignored) {
                uri = DayFlowApp.defaultAlarmUri();
            }
        }
        if (!tryPlay(uri)) {
            tryPlay(DayFlowApp.defaultAlarmUri());
        }
        handler.post(ticker);
    }

    private boolean tryPlay(Uri uri) {
        if (uri == null) {
            return false;
        }
        MediaPlayer candidate = null;
        try {
            candidate = new MediaPlayer();
            candidate.setAudioAttributes(DayFlowApp.alarmAttributes());
            candidate.setDataSource(context, uri);
            candidate.setLooping(true);
            candidate.prepare();
            candidate.start();
            player = candidate;
            return true;
        } catch (Exception ex) {
            if (candidate != null) {
                try {
                    candidate.release();
                } catch (Exception ignored) {
                }
            }
            return false;
        }
    }

    private void applyVolume() {
        if (audioManager == null) {
            return;
        }
        try {
            int current = audioManager.getStreamVolume(AudioManager.STREAM_ALARM);
            if (targetVolume < maxVolume) {
                targetVolume++;
            }
            int desired = Math.min(maxVolume, Math.max(targetVolume, current));
            if (desired != current) {
                audioManager.setStreamVolume(AudioManager.STREAM_ALARM, desired, 0);
            }
        } catch (Exception ignored) {
        }
    }

    void stop() {
        running = false;
        handler.removeCallbacks(ticker);
        if (player != null) {
            try {
                if (player.isPlaying()) {
                    player.stop();
                }
            } catch (Exception ignored) {
            }
            try {
                player.release();
            } catch (Exception ignored) {
            }
            player = null;
        }
        if (audioManager != null && focusRequest != null) {
            try {
                audioManager.abandonAudioFocusRequest(focusRequest);
            } catch (Exception ignored) {
            }
        }
        focusRequest = null;
    }
}
