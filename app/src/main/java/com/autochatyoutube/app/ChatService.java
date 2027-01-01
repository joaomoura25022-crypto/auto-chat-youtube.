
package com.autochatyoutube.app;

import android.app.Service;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.os.SystemClock;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;

public class ChatService extends Service {

    private static final String TAG = "AutoChatYouTube";
    private static final String CHANNEL_ID = "autochat_channel";
    private static final int NOTIFICATION_ID = 1001;

    public static final String ACTION_STOP =
            "com.autochatyoutube.app.STOP";

    private volatile boolean running = false;
    private Thread worker;

    private String videoUrl;
    private String message;
    private long intervalMs;
    private ArrayList<String> accessTokens;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {

        if (intent == null) {
            stopChat();
            return START_NOT_STICKY;
        }

        if (ACTION_STOP.equals(intent.getAction())) {
            stopChat();
            return START_NOT_STICKY;
        }

        videoUrl = intent.getStringExtra("videoUrl");
        message = intent.getStringExtra("message");
        intervalMs = intent.getLongExtra("intervalMs", 60000L);
        accessTokens = intent.getStringArrayListExtra("accessTokens");

        if (videoUrl == null || message == null ||
                accessTokens == null || accessTokens.isEmpty() ||
                intervalMs < 1000L) {
            stopSelf();
            return START_NOT_STICKY;
        }

        createNotificationChannel();

        startForeground(
                NOTIFICATION_ID,
                createNotification("Conectando ao YouTube...")
        );

        if (worker == null || !worker.isAlive()) {
            running = true;
            worker = new Thread(this::runChat);
            worker.start();
        }

        return START_NOT_STICKY;
    }

    private void runChat() {

        try {
            String videoId = extractVideoId(videoUrl);

            if (videoId == null) {
                throw new Exception("Link da live inválido.");
            }

            String liveChatId = null;

            for (String token : accessTokens) {
                if (!running) return;

                try {
                    liveChatId = getLiveChatId(videoId, token);
                    if (liveChatId != null) break;
                } catch (Exception e) {
                    Log.e(TAG, "Erro ao localizar chat", e);
                }
            }

            if (liveChatId == null) {
                throw new Exception(
                        "Não foi possível localizar o chat ativo da live."
                );
            }

            updateNotification(
                    "Conectado. Contas: " + accessTokens.size()
            );

            while (running && !Thread.currentThread().isInterrupted()) {

                for (int i = 0; i < accessTokens.size(); i++) {

                    if (!running ||
                            Thread.currentThread().isInterrupted()) {
                        break;
                    }

                    String token = accessTokens.get(i);

                    try {
                        sendMessage(liveChatId, message, token);

                        updateNotification(
                                "Mensagem enviada pela conta " +
                                (i + 1) + " de " + accessTokens.size()
                        );

                        Log.i(TAG, "Mensagem enviada pela conta " + (i + 1));

                    } catch (Exception e) {
                        Log.e(TAG, "Falha na conta " + (i + 1), e);

                        updateNotification(
                                "Falha na conta " + (i + 1) +
                                ": " + e.getMessage()
                        );
                    }

                    if (running) {
                        SystemClock.sleep(intervalMs);
                    }
                }
            }

        } catch (Exception e) {
            Log.e(TAG, "Erro no serviço", e);
            updateNotification("Erro: " + e.getMessage());

        } finally {
            stopChat();
        }
    }

    private String getLiveChatId(String videoId, String token)
            throws Exception {

        String address =
                "https://www.googleapis.com/youtube/v3/videos" +
                "?part=liveStreamingDetails&id=" +
                URLEncoder.encode(videoId, "UTF-8");

        JSONObject result = request(address, token, null);
        JSONArray items = result.optJSONArray("items");

        if (items == null || items.length() == 0) {
            return null;
        }

        JSONObject details = items.getJSONObject(0)
                .optJSONObject("liveStreamingDetails");

        if (details == null) {
            return null;
        }

        return details.optString("activeLiveChatId", null);
    }

    private void sendMessage(
            String liveChatId,
            String text,
            String token
    ) throws Exception {

        String address =
                "https://www.googleapis.com/youtube/v3/liveChat/messages" +
                "?part=snippet";

        JSONObject snippet = new JSONObject();
        snippet.put("liveChatId", liveChatId);
        snippet.put("type", "textMessageEvent");

        JSONObject details = new JSONObject();
        details.put("messageText", text);

        snippet.put("textMessageDetails", details);

        JSONObject body = new JSONObject();
        body.put("snippet", snippet);

        request(address, token, body.toString());
    }

    private JSONObject request(
            String address,
            String token,
            String body
    ) throws Exception {

        HttpURLConnection connection =
                (HttpURLConnection) new URL(address).openConnection();

        try {
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(20000);

            connection.setRequestProperty(
                    "Authorization", "Bearer " + token
            );

            connection.setRequestProperty(
                    "Content-Type",
                    "application/json; charset=UTF-8"
            );

            if (body != null) {
                connection.setRequestMethod("POST");
                connection.setDoOutput(true);

                try (OutputStream output = connection.getOutputStream()) {
                    output.write(body.getBytes("UTF-8"));
                }
            } else {
                connection.setRequestMethod("GET");
            }

            int code = connection.getResponseCode();

            InputStream stream = code >= 200 && code < 300
                    ? connection.getInputStream()
                    : connection.getErrorStream();

            StringBuilder response = new StringBuilder();

            if (stream != null) {
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(stream, "UTF-8"))) {

                    String line;

                    while ((line = reader.readLine()) != null) {
                        response.append(line);
                    }
                }
            }

            if (code < 200 || code >= 300) {
                throw new Exception(
                        "YouTube HTTP " + code + ": " + response
                );
            }

            return new JSONObject(response.toString());

        } finally {
            connection.disconnect();
        }
    }

    private String extractVideoId(String url) {
        try {
            android.net.Uri uri = android.net.Uri.parse(url);

            String host = uri.getHost();
            String id = uri.getQueryParameter("v");

            if (id != null && !id.isEmpty()) {
                return id;
            }

            if ("youtu.be".equals(host)) {
                return uri.getLastPathSegment();
            }

            String path = uri.getPath();

            if (path != null && path.startsWith("/live/")) {
                return path.substring(6).split("/")[0];
            }

        } catch (Exception e) {
            Log.e(TAG, "Erro ao ler link", e);
        }

        return null;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Auto Chat YouTube",
                    NotificationManager.IMPORTANCE_LOW
            );

            NotificationManager manager =
                    getSystemService(NotificationManager.class);

            manager.createNotificationChannel(channel);
        }
    }

    private Notification createNotification(String text) {
        Notification.Builder builder;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(this, CHANNEL_ID);
        } else {
            builder = new Notification.Builder(this);
        }

        return builder
                .setContentTitle("Auto Chat YouTube")
                .setContentText(text)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setOngoing(true)
                .build();
    }

    private void updateNotification(String text) {
        NotificationManager manager =
                (NotificationManager) getSystemService(
                        NOTIFICATION_SERVICE
                );

        manager.notify(
                NOTIFICATION_ID,
                createNotification(text)
        );
    }

    private void stopChat() {
        running = false;

        if (worker != null && worker != Thread.currentThread()) {
            worker.interrupt();
        }

        stopForeground(true);
        stopSelf();
    }

    @Override
    public void onTimeout(int startId, int fgsType) {
        stopChat();
    }

    @Override
    public void onDestroy() {
        running = false;

        if (worker != null) {
            worker.interrupt();
        }

        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
