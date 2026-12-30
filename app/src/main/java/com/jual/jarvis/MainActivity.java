package com.jual.jarvis;

import android.app.Activity;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import java.util.Calendar;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity {
    private TextToSpeech tts;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Button button = new Button(this);
        button.setText("JARVIS, bolo");
        button.setOnClickListener(v -> greet());

        LinearLayout layout = new LinearLayout(this);
        layout.setGravity(Gravity.CENTER);
        layout.addView(button);
        setContentView(layout);

        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) setupVoice();
        }, "com.google.android.tts");
    }

    private void setupVoice() {
        tts.setLanguage(Locale.UK);
        Set<Voice> voices = tts.getVoices();
        if (voices != null) {
            for (Voice voice : voices) {
                if (voice.getName().equals("en-gb-x-rjs-local")) {
                    tts.setVoice(voice);
                }
            }
        }
        tts.setPitch(0.9f);
        tts.setSpeechRate(0.95f);
    }

    private void greet() {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String wish;
        if (hour >= 5 && hour < 12) wish = "Good morning.";
        else if (hour >= 12 && hour < 17) wish = "Good afternoon.";
        else wish = "Good evening.";

        tts.speak("Hello sir. " + wish
                + " Jarvis is online, and all systems are ready."
                + " How may I help you?",
                TextToSpeech.QUEUE_FLUSH, null, "hello");
    }

    @Override
    protected void onDestroy() {
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }
}
