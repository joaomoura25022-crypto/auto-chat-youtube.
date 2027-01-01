
package com.autochatyoutube.app;

import android.app.Activity;
import android.content.Intent;
import android.content.IntentSender;
import android.os.Bundle;
import android.os.Build;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.*;
import android.text.InputType;

import com.google.android.gms.auth.api.identity.AuthorizationRequest;
import com.google.android.gms.auth.api.identity.AuthorizationResult;
import com.google.android.gms.auth.api.identity.Identity;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.common.api.Scope;

import java.util.Arrays;

public class MainActivity extends Activity {

    private static final int RC_AUTHORIZATION = 2001;

    private static final String YOUTUBE_SCOPE =
            "https://www.googleapis.com/auth/youtube.force-ssl";

    private EditText mensagem, tempo, link;
    private Button iniciar, parar;
    private TextView status;
    private Spinner unidade;

    private long intervaloMillis;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout tela = new LinearLayout(this);
        tela.setOrientation(LinearLayout.VERTICAL);
        tela.setPadding(30, 30, 30, 30);
        tela.setBackgroundColor(Color.WHITE);

        TextView titulo = new TextView(this);
        titulo.setText("AUTO CHAT YOUTUBE");
        titulo.setTextSize(25);
        titulo.setTextColor(Color.RED);
        titulo.setGravity(Gravity.CENTER);
        tela.addView(titulo);

        link = new EditText(this);
        link.setHint("Link da live do YouTube");
        tela.addView(link);

        mensagem = new EditText(this);
        mensagem.setHint("Digite sua mensagem");
        tela.addView(mensagem);

        TextView tituloTempo = new TextView(this);
        tituloTempo.setText("TEMPO ENTRE MENSAGENS");
        tituloTempo.setTextColor(Color.BLACK);
        tela.addView(tituloTempo);

        tempo = new EditText(this);
        tempo.setHint("Digite o tempo");
        tempo.setInputType(InputType.TYPE_CLASS_NUMBER);
        tela.addView(tempo);

        unidade = new Spinner(this);

        String[] unidades = {
                "Milissegundos (ms)",
                "Segundos",
                "Minutos"
        };

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                unidades
        );

        adapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item
        );

        unidade.setAdapter(adapter);
        tela.addView(unidade);

        iniciar = new Button(this);
        iniciar.setText("INICIAR");
        tela.addView(iniciar);

        parar = new Button(this);
        parar.setText("PARAR");
        tela.addView(parar);

        status = new TextView(this);
        status.setText("Aguardando...");
        status.setTextColor(Color.BLACK);
        tela.addView(status);

        iniciar.setOnClickListener(v -> iniciarProcesso());
        parar.setOnClickListener(v -> pararProcesso());

        setContentView(tela);
    }

    private void iniciarProcesso() {

        String valor = tempo.getText().toString().trim();
        String texto = mensagem.getText().toString().trim();
        String url = link.getText().toString().trim();

        if (valor.isEmpty() || texto.isEmpty() || url.isEmpty()) {
            status.setText("Preencha todos os campos.");
            return;
        }

        try {
            long numero = Long.parseLong(valor);

            switch (unidade.getSelectedItemPosition()) {
                case 0:
                    intervaloMillis = numero;
                    break;

                case 1:
                    intervaloMillis = Math.multiplyExact(numero, 1000L);
                    break;

                case 2:
                    intervaloMillis = Math.multiplyExact(numero, 60000L);
                    break;

                default:
                    status.setText("Escolha uma unidade.");
                    return;
            }

            if (intervaloMillis < 1000L) {
                status.setText("Intervalo mínimo: 1000 ms.");
                return;
            }

            if (!url.startsWith("https://") &&
                    !url.startsWith("http://")) {
                status.setText("Informe um link válido.");
                return;
            }

            solicitarAutorizacao();

        } catch (NumberFormatException | ArithmeticException e) {
            status.setText("Intervalo inválido.");
        }
    }

    private void solicitarAutorizacao() {

        status.setText("Solicitando autorização Google...");

        AuthorizationRequest request =
                AuthorizationRequest.builder()
                        .setRequestedScopes(
                                Arrays.asList(new Scope(YOUTUBE_SCOPE))
                        )
                        .build();

        Identity.getAuthorizationClient(this)
                .authorize(request)
                .addOnSuccessListener(this, result -> {

                    if (result.hasResolution()) {
                        try {
                            startIntentSenderForResult(
                                    result.getPendingIntent().getIntentSender(),
                                    RC_AUTHORIZATION,
                                    null,
                                    0,
                                    0,
                                    0
                            );
                        } catch (IntentSender.SendIntentException e) {
                            status.setText(
                                    "Não foi possível abrir a autorização."
                            );
                        }
                    } else {
                        iniciarServicoComToken(result.getAccessToken());
                    }
                })
                .addOnFailureListener(this, e -> {
                    status.setText(
                            "Erro na autorização: " + e.getMessage()
                    );
                });
    }

    @Override
    protected void onActivityResult(
            int requestCode,
            int resultCode,
            Intent data) {

        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == RC_AUTHORIZATION) {

            if (resultCode != RESULT_OK || data == null) {
                status.setText("Autorização cancelada.");
                return;
            }

            try {
                AuthorizationResult result =
                        Identity.getAuthorizationClient(this)
                                .getAuthorizationResultFromIntent(data);

                iniciarServicoComToken(result.getAccessToken());

            } catch (ApiException e) {
                status.setText(
                        "Erro ao receber autorização: " +
                        e.getStatusCode()
                );
            }
        }
    }

    private void iniciarServicoComToken(String token) {

        if (token == null || token.isEmpty()) {
            status.setText("Google não forneceu o token.");
            return;
        }

        Intent intent = new Intent(this, ChatService.class);

        intent.putExtra(
                "videoUrl",
                link.getText().toString().trim()
        );

        intent.putExtra(
                "message",
                mensagem.getText().toString().trim()
        );

        intent.putExtra("intervalMs", intervaloMillis);
        intent.putExtra("accessToken", token);

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent);
            } else {
                startService(intent);
            }

            status.setText("Serviço iniciado. Verificando live...");

        } catch (Exception e) {
            status.setText(
                    "Erro ao iniciar serviço: " + e.getMessage()
            );
        }
    }

    private void pararProcesso() {

        Intent intent = new Intent(this, ChatService.class);
        intent.setAction(ChatService.ACTION_STOP);

        startService(intent);

        status.setText("PARADO");
    }
}
