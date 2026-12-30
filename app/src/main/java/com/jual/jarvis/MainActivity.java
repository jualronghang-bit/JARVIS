package com.jual.jarvis;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.Scanner;
import java.util.Set;
import org.json.JSONObject;

public class MainActivity extends Activity implements RecognitionListener {
    private TextToSpeech tts;
    private SpeechRecognizer recognizer;
    private TextView status;
    private Runnable pending;
    private String heard = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        status = new TextView(this);
        status.setText("Button dabao aur bolo");
        status.setTextSize(22);
        status.setGravity(Gravity.CENTER);
        status.setPadding(40, 40, 40, 40);

        Button talk = new Button(this);
        talk.setText("Bolo");
        talk.setOnClickListener(v -> listen());

        Button access = new Button(this);
        access.setText("Message access do");
        access.setOnClickListener(v -> startActivity(
                new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.addView(status);
        layout.addView(talk);
        layout.addView(access);
        setContentView(layout);

        tts = new TextToSpeech(this, result -> {
            if (result == TextToSpeech.SUCCESS) {
                setupVoice();
                speak("Hello sir. " + wish() + " Jarvis is online.");
            }
        }, "com.google.android.tts");

        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(this);

        requestPermissions(new String[]{
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.READ_CONTACTS,
                Manifest.permission.CALL_PHONE}, 1);
    }

    private boolean allowed(String permission) {
        return checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private void listen() {
        if (!allowed(Manifest.permission.RECORD_AUDIO)) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
            return;
        }
        tts.stop();
        recognizer.cancel();
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN");
        recognizer.startListening(intent);
        status.setText("Sun raha hoon...");
    }

    private void answer(String words) {
        heard = words;
        String t = words.toLowerCase(Locale.ROOT).trim();
        String p = " " + t + " ";

        if (pending != null) {
            Runnable action = pending;
            pending = null;
            if (t.matches("(yes|haan|han|ha|send|ok|okay)( (yes|send|karo|please|sir|it))*")) {
                action.run();
            } else {
                say("Cancelled, sir.");
            }
            return;
        }
        if (t.startsWith("send message to ")) {
            sendWhatsApp(t.substring(16));
            return;
        }
        if (t.startsWith("reply ")) {
            NotifyService.Msg msg = NotifyService.last;
            if (msg == null) {
                say("Sir, there is no new WhatsApp message to reply to.");
                return;
            }
            String text = words.trim().substring(6);
            ask("Send to " + msg.sender + ": " + text + ". Press Bolo and say yes.",
                    () -> say(NotifyService.reply(this, msg, text)
                            ? "Message sent, sir." : "Sorry sir, I could not send it."));
        } else if (t.contains("message")) {
            NotifyService.Msg msg = NotifyService.last;
            say(msg == null ? "No new message, sir."
                    : msg.sender + " says: " + msg.text);
        } else if (t.contains("youtube")) {
            youtube(t.replaceAll("\\b(youtube|open|search|play|on|for|and|karo|kholo|par|pe)\\b", " ")
                    .replaceAll("\\s+", " ").trim());
        } else if (t.startsWith("call ")) {
            call(t.substring(5));
        } else if (t.endsWith(" ko call karo")) {
            call(t.replace(" ko call karo", ""));
        } else if (t.startsWith("open ")) {
            openApp(t.substring(5));
        } else if (t.endsWith(" kholo") || t.endsWith(" open karo")) {
            openApp(t.replace(" kholo", "").replace(" open karo", ""));
        } else if (t.contains("weather") || t.contains("mausam")) {
            weather();
        } else if (p.contains(" time ")) {
            say("Sir, the time is " + now("h:mm a"));
        } else if (p.contains(" date ")) {
            say("Sir, today is " + now("EEEE, d MMMM yyyy"));
        } else if (p.contains(" hello ") || p.contains(" hi ")) {
            say("Hello sir. " + wish() + " How may I help you?");
        } else if (t.contains("who are you") || t.contains("your name")) {
            say("I am Jarvis, your personal assistant, sir.");
        } else if (t.contains("thank")) {
            say("You are welcome, sir.");
        } else {
                        askAi(words);
        }
    }
    private void sendWhatsApp(String command) {
        String[] parts = command.split(" saying ", 2);
        if (parts.length < 2) {
            say("Sir, say: send message to name, saying your message.");
            return;
        }
        if (!allowed(Manifest.permission.READ_CONTACTS)) {
            say("Sir, please allow contacts permission.");
            return;
        }
        Uri uri = Uri.withAppendedPath(Phone.CONTENT_FILTER_URI, Uri.encode(parts[0]));
        try (Cursor c = getContentResolver().query(uri,
                new String[]{Phone.DISPLAY_NAME, Phone.NUMBER}, null, null, null)) {
            if (c == null || !c.moveToFirst()) {
                say("Sorry sir, I could not find " + parts[0]);
                return;
            }
            String digits = c.getString(1).replaceAll("[^0-9]", "").replaceFirst("^0+", "");
            if (digits.length() == 10) digits = "91" + digits;
            say("Opening WhatsApp for " + c.getString(0) + ". Please press send, sir.");
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(
                    "https://wa.me/" + digits + "?text=" + Uri.encode(parts[1]))));
        }
    }    private final org.json.JSONArray chat = new org.json.JSONArray();

    private JSONObject turn(String role, String text) throws org.json.JSONException {
        return new JSONObject().put("role", role).put("parts",
                new org.json.JSONArray().put(new JSONObject().put("text", text)));
    }

    private void askAi(String question) {
        android.content.SharedPreferences prefs = getSharedPreferences("jarvis", MODE_PRIVATE);
        String key = prefs.getString("key", "");
        if (key.isEmpty()) {
            android.widget.EditText box = new android.widget.EditText(this);
            new android.app.AlertDialog.Builder(this)
                    .setTitle("Gemini API key paste karo")
                    .setView(box)
                    .setPositiveButton("Save", (d, w) -> {
                        prefs.edit().putString("key", box.getText().toString().trim()).apply();
                        askAi(question);
                    })
                    .show();
            return;
        }
        say("Let me think, sir.");
        new Thread(() -> {
            String reply = "Sorry sir, I could not connect. Please check the internet.";
            try {
                JSONObject user = turn("user", question);
                JSONObject body = new JSONObject()
                        .put("system_instruction", new JSONObject().put("parts",
                                new org.json.JSONArray().put(new JSONObject().put("text",
                                        "You are Jarvis, a friendly voice assistant. Call the user sir. "
                                        + "Reply in simple English, at most three short sentences, "
                                        + "with no markdown."))))
                        .put("contents", new org.json.JSONArray(chat.toString()).put(user));
                HttpURLConnection conn = (HttpURLConnection) new URL(
                        "https://generativelanguage.googleapis.com/v1beta/models/"
                        + "gemini-3.5-flash-lite:generateContent").openConnection();
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(30000);
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setRequestProperty("x-goog-api-key", key);
                conn.setDoOutput(true);
                conn.getOutputStream().write(body.toString().getBytes("UTF-8"));
                int code = conn.getResponseCode();
                if (code == 200) {
                    String json;
                    try (Scanner s = new Scanner(conn.getInputStream(), "UTF-8")) {
                        json = s.useDelimiter("\\A").next();
                    }
                    org.json.JSONArray parts = new JSONObject(json)
                            .getJSONArray("candidates").getJSONObject(0)
                            .getJSONObject("content").getJSONArray("parts");
                    StringBuilder text = new StringBuilder();
                    for (int i = 0; i < parts.length(); i++) {
                        text.append(parts.getJSONObject(i).optString("text"));
                    }
                    reply = text.toString();
                    JSONObject model = turn("model", reply);
                    runOnUiThread(() -> {
                        chat.put(user);
                        chat.put(model);
                        while (chat.length() > 10) chat.remove(0);
                    });
                } else if (code == 429) {
                    reply = "Sir, the free limit is reached. Please try later.";
                } else if (code == 400 || code == 403) {
                    prefs.edit().remove("key").apply();
                    reply = "Sir, the API key did not work. Ask again and paste a new key.";
                } else {
                    reply = "Sorry sir, the AI service returned error " + code;
                }
            } catch (Exception e) {
                android.util.Log.e("JARVIS", "AI error", e);
            }
            String result = reply;
            runOnUiThread(() -> say(result));
        }).start();
    }    private final android.os.Handler ticker =
            new android.os.Handler(android.os.Looper.getMainLooper());

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            WakeService.paused = status.getText().toString().startsWith("Sun raha")
                    || tts.isSpeaking();
            ticker.postDelayed(this, 200);
        }
    };

    @Override
    protected void onPostCreate(Bundle state) {
        super.onPostCreate(state);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        if (!Settings.canDrawOverlays(this)) {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        WakeService.visible = true;
        ticker.post(tick);
        if (allowed(Manifest.permission.RECORD_AUDIO)) {
            startForegroundService(new Intent(this, WakeService.class));
        }
        if (getIntent().getBooleanExtra("wake", false)) {
            getIntent().removeExtra("wake");
            ticker.postDelayed(this::listen, 1500);
        }
    }

    @Override
    protected void onPause() {
        ticker.removeCallbacks(tick);
        WakeService.visible = false;
        WakeService.paused = false;
        super.onPause();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
    }
    private void ask(String question, Runnable action) {
        pending = action;
        say(question);
    }

    private void youtube(String query) {
        if (query.isEmpty()) {
            openApp("youtube");
            return;
        }
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(
                "https://www.youtube.com/results?search_query=" + Uri.encode(query)));
        intent.setPackage("com.google.android.youtube");
        say("Searching " + query + " on YouTube, sir.");
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            intent.setPackage(null);
            startActivity(intent);
        }
    }

    private void call(String name) {
        if (!allowed(Manifest.permission.READ_CONTACTS)
                || !allowed(Manifest.permission.CALL_PHONE)) {
            say("Sir, please allow contacts and phone permission.");
            return;
        }
        Uri uri = Uri.withAppendedPath(Phone.CONTENT_FILTER_URI, Uri.encode(name));
        try (Cursor c = getContentResolver().query(uri,
                new String[]{Phone.DISPLAY_NAME, Phone.NUMBER}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                String found = c.getString(0);
                String number = c.getString(1);
                ask("Should I call " + found + "? Press Bolo and say yes.", () -> {
                    say("Calling " + found);
                    startActivity(new Intent(Intent.ACTION_CALL,
                            Uri.fromParts("tel", number, null)));
                });
            } else {
                say("Sorry sir, I could not find " + name + " in your contacts.");
            }
        }
    }

    private void openApp(String name) {
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo app : pm.queryIntentActivities(main, 0)) {
            String label = app.loadLabel(pm).toString();
                        if (label.toLowerCase(Locale.ROOT).replace(" ", "").contains(name.toLowerCase(Locale.ROOT).replace(" ", "").replace("'", ""))) {
                Intent launch = pm.getLaunchIntentForPackage(app.activityInfo.packageName);
                if (launch != null) {
                    say("Opening " + label + ", sir.");
                    startActivity(launch);
                    return;
                }
            }
        }
        say("Sorry sir, I could not find " + name);
    }

    private void weather() {
        say("Checking the weather, sir.");
        new Thread(() -> {
            String reply;
            try {
                URL url = new URL("https://api.open-meteo.com/v1/forecast"
                        + "?latitude=26.72&longitude=93.04&current=temperature_2m"
                        + "&daily=temperature_2m_max,precipitation_probability_max"
                        + "&timezone=auto&forecast_days=1");
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(10000);
                String body;
                try (Scanner s = new Scanner(conn.getInputStream(), "UTF-8")) {
                    body = s.useDelimiter("\\A").next();
                }
                JSONObject json = new JSONObject(body);
                JSONObject daily = json.getJSONObject("daily");
                reply = "Sir, in Sootea it is "
                        + Math.round(json.getJSONObject("current").getDouble("temperature_2m"))
                        + " degrees. Today's high is "
                        + Math.round(daily.getJSONArray("temperature_2m_max").getDouble(0))
                        + " degrees, and the chance of rain is "
                        + daily.getJSONArray("precipitation_probability_max").optInt(0)
                        + " percent.";
            } catch (Exception e) {
                reply = "Sorry sir, I could not get the weather. Please check the internet.";
            }
            String result = reply;
            runOnUiThread(() -> say(result));
        }).start();
    }

    private String now(String pattern) {
        return new SimpleDateFormat(pattern, Locale.ENGLISH).format(new Date());
    }

    private String wish() {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (hour >= 5 && hour < 12) return "Good morning.";
        if (hour >= 12 && hour < 17) return "Good afternoon.";
        return "Good evening.";
    }

    private void say(String reply) {
        status.setText("Tumne kaha: " + heard + "\n\nJARVIS: " + reply);
        speak(reply);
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
