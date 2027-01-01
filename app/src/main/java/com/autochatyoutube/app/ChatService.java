
package com.autochatyoutube.app;

import android.app.Service;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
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

    private volatile boolean running = false;
    private Thread worker;

    private String videoUrl;
    private String message;
    private long intervalMs;
    private ArrayList<String> accessTokens;

    @Override
    public void onCreate() {
        super.onCreate();
        criarCanalNotificacao();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {

        if (intent == null) {
            stopSelf();
            return START_NOT_STICKY;
        }

        videoUrl = intent.getStringExtra("videoUrl");
        message = intent.getStringExtra("message");
        intervalMs = intent.getLongExtra("intervalMs", 5000L);
        accessTokens = intent.getStringArrayListExtra("accessTokens");

        if (videoUrl == null || message == null ||
                accessTokens == null || accessTokens.isEmpty()) {
            stopSelf();
            return START_NOT_STICKY;
        }

        if (intervalMs < 1000L) {
            intervalMs = 1000L;
        }

        iniciarNotificacao("Preparando envio de mensagens...");

        if (worker != null && worker.isAlive()) {
            running = false;
            worker.interrupt();
        }

        running = true;

        worker = new Thread(this::executarChat);
        worker.start();

        return START_NOT_STICKY;
    }

    private void executarChat() {

        try {
            String videoId = extrairVideoId(videoUrl);

            if (videoId == null) {
                atualizarNotificacao("Link do YouTube inválido.");
                pararServico();
                return;
            }

            String liveChatId = obterLiveChatId(videoId);

            if (liveChatId == null) {
                atualizarNotificacao(
                        "Não foi encontrado chat ao vivo ativo."
                );
                pararServico();
                return;
            }

            atualizarNotificacao("Chat conectado. Enviando mensagens...");

            while (running) {

                for (int i = 0; i < accessTokens.size(); i++) {

                    if (!running) {
                        break;
                    }

                    String token = accessTokens.get(i);

                    if (token == null || token.isEmpty()) {
                        continue;
                    }

                    try {
                        enviarMensagem(liveChatId, message, token);

                        Log.i(TAG, "Mensagem enviada pela conta " + (i + 1));

                        atualizarNotificacao(
                                "Mensagem enviada. Conta " + (i + 1)
                        );

                    } catch (Exception e) {
                        Log.e(TAG,
                                "Erro na conta " + (i + 1),
                                e
                        );

                        atualizarNotificacao(
                                "Erro na conta " + (i + 1) +
                                ": " + e.getMessage()
                        );
                    }

                    if (running) {
                        Thread.sleep(intervalMs);
                    }
                }
            }

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();

        } catch (Exception e) {
            Log.e(TAG, "Erro no serviço", e);
            atualizarNotificacao("Erro: " + e.getMessage());

        } finally {
            if (running) {
                pararServico();
            }
        }
    }

    private String obterLiveChatId(String videoId) throws Exception {

        String endpoint =
                "https://www.googleapis.com/youtube/v3/videos" +
                "?part=liveStreamingDetails&id=" +
                URLEncoder.encode(videoId, "UTF-8");

        HttpURLConnection connection = abrirConexao(endpoint, null);
        connection.setRequestMethod("GET");

        try {
            int responseCode = connection.getResponseCode();
            String resposta = lerResposta(connection, responseCode);

            verificarResposta(responseCode, resposta);

            JSONObject json = new JSONObject(resposta);
            JSONArray items = json.optJSONArray("items");

            if (items == null || items.length() == 0) {
                return null;
            }

            JSONObject details = items.getJSONObject(0)
                    .optJSONObject("liveStreamingDetails");

            if (details == null) {
                return null;
            }

            return details.optString("activeLiveChatId", null);

        } finally {
            connection.disconnect();
        }
    }

    private void enviarMensagem(
            String liveChatId,
            String texto,
            String token
    ) throws Exception {

        URL url = new URL(
                "https://www.googleapis.com/youtube/v3/liveChat/messages" +
                "?part=snippet"
        );

        HttpURLConnection connection =
                abrirConexao(url.toString(), token);

        connection.setRequestMethod("POST");
        connection.setDoOutput(true);
        connection.setRequestProperty(
                "Content-Type",
                "application/json; charset=UTF-8"
        );

        JSONObject snippet = new JSONObject();
        snippet.put("liveChatId", liveChatId);
        snippet.put("type", "textMessageEvent");

        JSONObject details = new JSONObject();
        details.put("messageText", texto);

        snippet.put("textMessageDetails", details);

        JSONObject body = new JSONObject();
        body.put("snippet", snippet);

        try {
            byte[] dados = body.toString().getBytes("UTF-8");

            try (OutputStream output = connection.getOutputStream()) {
                output.write(dados);
                output.flush();
            }

            int responseCode = connection.getResponseCode();
            String resposta = lerResposta(connection, responseCode);

            verificarResposta(responseCode, resposta);

            Log.i(TAG, "Resposta do YouTube: " + resposta);

        } finally {
            connection.disconnect();
        }
    }

    private HttpURLConnection abrirConexao(
            String endereco,
            String token
    ) throws Exception {

        URL url = new URL(endereco);

        HttpURLConnection connection =
                (HttpURLConnection) url.openConnection();

        connection.setConnectTimeout(15000);
        connection.setReadTimeout(20000);

        if (token != null) {
            connection.setRequestProperty(
                    "Authorization",
                    "Bearer " + token
            );
        }

        return connection;
    }

    private String lerResposta(
            HttpURLConnection connection,
            int responseCode
    ) throws Exception {

        InputStream stream;

        if (responseCode >= 200 && responseCode < 300) {
            stream = connection.getInputStream();
        } else {
            stream = connection.getErrorStream();
        }

        if (stream == null) {
            return "";
        }

        StringBuilder resultado = new StringBuilder();

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, "UTF-8"))) {

            String linha;

            while ((linha = reader.readLine()) != null) {
                resultado.append(linha);
            }
        }

        return resultado.toString();
    }

    private void verificarResposta(
            int responseCode,
            String resposta
    ) throws Exception {

        if (responseCode < 200 || responseCode >= 300) {

            String motivo = "HTTP " + responseCode;

            try {
                JSONObject json = new JSONObject(resposta);
                JSONObject error = json.optJSONObject("error");

                if (error != null) {
                    motivo += ": " + error.optString("message", resposta);
                }
            } catch (Exception ignored) {
                motivo += ": " + resposta;
            }

            throw new Exception(motivo);
        }
    }

    private String extrairVideoId(String endereco) {

        try {
            String id = null;

            if (endereco.contains("youtu.be/")) {
                id = endereco.substring(
                        endereco.indexOf("youtu.be/") + 9
                );

            } else if (endereco.contains("v=")) {
                id = endereco.substring(
                        endereco.indexOf("v=") + 2
                );

            } else if (endereco.contains("/live/")) {
                id = endereco.substring(
                        endereco.indexOf("/live/") + 6
                );

            } else if (endereco.contains("/shorts/")) {
                id = endereco.substring(
                        endereco.indexOf("/shorts/") + 8
                );

            } else if (endereco.contains("/embed/")) {
                id = endereco.substring(
                        endereco.indexOf("/embed/") + 7
                );
            }

            if (id == null) {
                return null;
            }

            int fim = id.indexOf('&');
            if (fim >= 0) {
                id = id.substring(0, fim);
            }

            fim = id.indexOf('?');
            if (fim >= 0) {
                id = id.substring(0, fim);
            }

            fim = id.indexOf('/');
            if (fim >= 0) {
                id = id.substring(0, fim);
            }

            id = id.trim();

            if (id.matches("[a-zA-Z0-9_-]{11}")) {
                return id;
            }

        } catch (Exception e) {
            Log.e(TAG, "Erro ao extrair ID do vídeo", e);
        }

        return null;
    }

    private void criarCanalNotificacao() {

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {

            NotificationChannel channel =
                    new NotificationChannel(
                            CHANNEL_ID,
                            "Auto Chat YouTube",
                            NotificationManager.IMPORTANCE_LOW
                    );

            channel.setDescription(
                    "Notificações do envio automático de mensagens"
            );

            NotificationManager manager =
                    getSystemService(NotificationManager.class);

            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    private Notification criarNotificacao(String texto) {

        Notification.Builder builder;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(this, CHANNEL_ID);
        } else {
            builder = new Notification.Builder(this);
        }

        return builder
                .setContentTitle("Auto Chat YouTube")
                .setContentText(texto)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setOngoing(true)
                .build();
    }

    private void iniciarNotificacao(String texto) {

        startForeground(
                NOTIFICATION_ID,
                criarNotificacao(texto)
        );
    }

    private void atualizarNotificacao(String texto) {

        NotificationManager manager =
                (NotificationManager)
                getSystemService(NOTIFICATION_SERVICE);

        if (manager != null) {
            manager.notify(
                    NOTIFICATION_ID,
                    criarNotificacao(texto)
            );
        }
    }

    private void pararServico() {
        running = false;

        stopForeground(true);
        stopSelf();
    }

    private void stopChat() {
        running = false;

        if (worker != null) {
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
