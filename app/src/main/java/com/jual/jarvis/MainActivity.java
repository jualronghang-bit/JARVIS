package com.jual.jarvis;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity implements RecognitionListener {
    private TextToSpeech tts;
    private SpeechRecognizer recognizer;
    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        status = new TextView(this);
        status.setText("Button dabao aur bolo");
        status.setTextSize(22);
        status.setGravity(Gravity.CENTER);
        status.setPadding(40, 40, 40, 40);

        Button button = new Button(this);
        button.setText("Bolo");
        button.setOnClickListener(v -> listen());

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.addView(status);
        layout.addView(button);
        setContentView(layout);

        tts = new TextToSpeech(this, result -> {
            if (result == TextToSpeech.SUCCESS) {
                setupVoice();
                speak("Hello sir. " + wish() + " Jarvis is online.");
            }
        }, "com.google.android.tts");

        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(this);
        hasMic();
    }

    private boolean hasMic() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED) return true;
        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
        return false;
    }

    private void listen() {
        if (!hasMic()) return;
        tts.stop();
        recognizer.cancel();
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN");
        recognizer.startListening(intent);
        status.setText("Sun raha hoon...");
    }

    private void answer(String heard) {
        String text = " " + heard.toLowerCase(Locale.ROOT) + " ";
        String reply;
        if (text.contains(" hello ") || text.contains(" hi ")) {
            reply = "Hello sir. " + wish() + " Nice to hear from you.";
        } else if (text.contains("how are you")) {
            reply = "I am doing great sir, thank you for asking.";
        } else if (text.contains("your name") || text.contains("who are you")) {
            reply = "I am Jarvis, your personal assistant, sir.";
        } else if (text.contains(" time ")) {
            reply = "Sir, the time is "
                    + new SimpleDateFormat("h:mm a", Locale.ENGLISH).format(new Date());
        } else if (text.contains(" date ")) {
            reply = "Sir, today is "
                    + new SimpleDateFormat("EEEE, d MMMM yyyy", Locale.ENGLISH).format(new Date());
        } else if (text.contains("thank")) {
            reply = "You are welcome, sir.";
        } else {
            reply = "Sorry sir, I cannot do that yet.";
        }
        status.setText("Tumne kaha: " + heard + "\n\nJARVIS: " + reply);
        speak(reply);
    }

    private String wish() {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (hour >= 5 && hour < 12) return "Good morning.";
        if (hour >= 12 && hour < 17) return "Good afternoon.";
        return "Good evening.";
    }

    private void speak(String text) {
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis");
    }

    private void setupVoice() {
        tts.setLanguage(Locale.UK);
        Set<Voice> voices = tts.getVoices();
        if (voices != null) {
            for (Voice voice : voices) {
                if (voice.getName().equals("en-gb-x-rjs-local")) tts.setVoice(voice);
            }
        }
        tts.setPitch(0.9f);
        tts.setSpeechRate(0.95f);
    }

    @Override
    public void onResults(Bundle results) {
        ArrayList<String> words =
                results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (words != null && !words.isEmpty()) answer(words.get(0));
    }

    @Override
    public void onError(int error) {
        status.setText("Sun nahi paya, dobara button dabao. Error " + error);
    }

    @Override public void onReadyForSpeech(Bundle params) {}
    @Override public void onBeginningOfSpeech() {}
    @Override public void onRmsChanged(float rms) {}
    @Override public void onBufferReceived(byte[] buffer) {}
    @Override public void onEndOfSpeech() {}
    @Override public void onPartialResults(Bundle partial) {}
    @Override public void onEvent(int type, Bundle params) {}

    @Override
    protected void onDestroy() {
        if (recognizer != null) recognizer.destroy();
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }
}
