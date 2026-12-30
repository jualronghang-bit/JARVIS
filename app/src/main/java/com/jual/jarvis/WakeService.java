package com.jual.jarvis;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.IBinder;
import android.os.PowerManager;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.util.Arrays;
import java.util.Collections;

public class WakeService extends Service {
    static volatile boolean paused, visible;
    private volatile boolean running = true;
    private Thread worker;
    private PowerManager.WakeLock cpu;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        try {
            getSystemService(NotificationManager.class).createNotificationChannel(
                    new NotificationChannel("wake", "JARVIS", NotificationManager.IMPORTANCE_LOW));
            startForeground(1, new Notification.Builder(this, "wake")
                    .setContentTitle("JARVIS sun raha hai")
                    .setContentText("Bolo: Hey JARVIS")
                    .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                    .build());
        } catch (Exception e) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (worker == null) {
            cpu = getSystemService(PowerManager.class)
                    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "jarvis:cpu");
            cpu.acquire();
            worker = new Thread(this::loop);
            worker.start();
        }
        return START_STICKY;
    }

    private void loop() {
        AudioRecord mic = null;
        try {
            OrtEnvironment env = OrtEnvironment.getEnvironment();
            OrtSession mel = load(env, "melspectrogram.onnx");
            OrtSession embed = load(env, "embedding_model.onnx");
            OrtSession wake = load(env, "hey_jarvis_v0.1.onnx");

            short[] chunk = new short[1280];
            float[] audio = new float[1760];
            float[] mels = new float[76 * 32];
            float[] feats = new float[16 * 96];
            int count = 0;

            while (running) {
                if (paused) {
                    if (mic != null) mic.release();
                    mic = null;
                    Thread.sleep(100);
                    continue;
                }
                if (mic == null) {
                    mic = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000,
                            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, 32000);
                    mic.startRecording();
                    Arrays.fill(audio, 0f);
                    Arrays.fill(mels, 1f);
                    count = 0;
                }
                int got = 0;
                while (got < 1280) {
                    int n = mic.read(chunk, got, 1280 - got);
                    if (n <= 0) break;
                    got += n;
                }
                if (got < 1280) {
                    mic.release();
                    mic = null;
                    Thread.sleep(500);
                    continue;
                }
                System.arraycopy(audio, 1280, audio, 0, 480);
                for (int i = 0; i < 1280; i++) audio[480 + i] = chunk[i];

                float[] m = run(env, mel, audio, 1, 1760);
                System.arraycopy(mels, m.length, mels, 0, mels.length - m.length);
                for (int i = 0; i < m.length; i++) {
                    mels[mels.length - m.length + i] = m[i] / 10f + 2f;
                }
                float[] e = run(env, embed, mels, 1, 76, 32, 1);
                System.arraycopy(feats, 96, feats, 0, feats.length - 96);
                System.arraycopy(e, 0, feats, feats.length - 96, 96);

                                if (heard(run(env, wake, feats, 1, 16, 96)[0], chunk, ++count)) {
                    paused = true;
                    mic.release();
                    mic = null;
                    wakeUp();
                    Thread.sleep(5000);
                    if (!visible) paused = false;
                }
            }
        } catch (Exception e) {
            new Handler(getMainLooper()).post(() -> Toast.makeText(this,
                    "Wake word error: " + e.getMessage(), Toast.LENGTH_LONG).show());
        } finally {
            if (mic != null) mic.release();
        }
    }
    private int best, loud;

    private boolean heard(float score, short[] chunk, int count) {
        if (count < 16) {
            best = 0;
            loud = 0;
            return false;
        }
        for (short s : chunk) loud = Math.max(loud, Math.abs(s));
        best = Math.max(best, Math.round(score * 100));
        if (count % 12 == 0) {
            getSystemService(NotificationManager.class).notify(1,
                    new Notification.Builder(this, "wake")
                            .setContentTitle("JARVIS sun raha hai")
                            .setContentText("Score: " + best + " | Awaaz: " + loud)
                            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                            .setOnlyAlertOnce(true)
                            .build());
        }
        return score > 0.25f;
    }
    private void wakeUp() {
        getSystemService(PowerManager.class).newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "jarvis:screen").acquire(10000);
        startActivity(new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra("wake", true));
    }

    private OrtSession load(OrtEnvironment env, String name) throws Exception {
        try (InputStream in = getAssets().open(name)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            return env.createSession(out.toByteArray(), new OrtSession.SessionOptions());
        }
    }

    private float[] run(OrtEnvironment env, OrtSession session, float[] data, long... shape)
            throws OrtException {
        try (OnnxTensor input = OnnxTensor.createTensor(env, FloatBuffer.wrap(data), shape);
             OrtSession.Result result = session.run(Collections.singletonMap(
                     session.getInputNames().iterator().next(), input))) {
            FloatBuffer out = ((OnnxTensor) result.get(0)).getFloatBuffer();
            float[] values = new float[out.remaining()];
            out.get(values);
            return values;
        }
    }

    @Override
    public void onDestroy() {
        running = false;
        if (cpu != null && cpu.isHeld()) cpu.release();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
