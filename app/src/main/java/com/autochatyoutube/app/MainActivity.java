
package com.autochatyoutube.app;

import android.app.Activity;
import android.accounts.Account;
import android.accounts.AccountManager;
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
import com.google.android.gms.common.AccountPicker;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.common.api.Scope;

import java.util.ArrayList;
import java.util.Arrays;

public class MainActivity extends Activity {

    private static final int RC_PICK_ACCOUNT = 1001;
    private static final int RC_AUTHORIZATION = 2001;
    private static final int RC_NOTIFICACOES = 3001;

    private static final String YOUTUBE_SCOPE =
            "https://www.googleapis.com/auth/youtube.force-ssl";

    private EditText mensagem, tempo, link;
    private TextView status, contasTexto;
    private Spinner unidade;

    private final ArrayList<String> contas = new ArrayList<>();
    private final ArrayList<String> tokens = new ArrayList<>();

    private int indiceConta = 0;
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

        tempo = new EditText(this);
        tempo.setHint("Intervalo entre mensagens");
        tempo.setInputType(InputType.TYPE_CLASS_NUMBER);
        tela.addView(tempo);

        unidade = new Spinner(this);
        unidade.setAdapter(new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_dropdown_item,
                new String[]{
                        "Milissegundos (ms)",
                        "Segundos",
                        "Minutos"
                }
        ));
        tela.addView(unidade);

        Button adicionar = new Button(this);
        adicionar.setText("ADICIONAR CONTA GOOGLE");
        tela.addView(adicionar);

        contasTexto = new TextView(this);
        contasTexto.setText("Nenhuma conta selecionada");
        contasTexto.setTextColor(Color.BLACK);
        tela.addView(contasTexto);

        Button iniciar = new Button(this);
        iniciar.setText("INICIAR");
        tela.addView(iniciar);

        Button parar = new Button(this);
        parar.setText("PARAR");
        tela.addView(parar);

        status = new TextView(this);
        status.setText("Aguardando...");
        status.setTextColor(Color.BLACK);
        tela.addView(status);

        adicionar.setOnClickListener(v -> escolherConta());
        iniciar.setOnClickListener(v -> iniciarProcesso());

        parar.setOnClickListener(v -> {
            stopService(new Intent(this, ChatService.class));
            status.setText("PARADO");
        });

        setContentView(tela);
        solicitarNotificacoes();
    }

    private void solicitarNotificacoes() {
        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(
                        android.Manifest.permission.POST_NOTIFICATIONS
                ) != android.content.pm.PackageManager.PERMISSION_GRANTED) {

            requestPermissions(
                    new String[]{
                            android.Manifest.permission.POST_NOTIFICATIONS
                    },
                    RC_NOTIFICACOES
            );
        }
    }

    private void escolherConta() {
        AccountPicker.AccountChooserOptions options =
                new AccountPicker.AccountChooserOptions.Builder()
                        .setAllowableAccountsTypes(
                                Arrays.asList("com.google")
                        )
                        .build();

        Intent intent = AccountPicker.newChooseAccountIntent(options);
        startActivityForResult(intent, RC_PICK_ACCOUNT);
    }

    @Override
    protected void onActivityResult(
            int requestCode, int resultCode, Intent data) {

        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == RC_PICK_ACCOUNT) {
            if (resultCode == RESULT_OK && data != null) {
                String email = data.getStringExtra(
                        AccountManager.KEY_ACCOUNT_NAME
                );

                if (email != null && !contas.contains(email)) {
                    contas.add(email);
                    atualizarContas();
                    status.setText("Conta adicionada: " + email);
                }
            }
            return;
        }

        if (requestCode == RC_AUTHORIZATION) {
            if (resultCode != RESULT_OK || data == null) {
                status.setText("Autorização cancelada.");
                return;
            }

            try {
                AuthorizationResult result =
                        Identity.getAuthorizationClient(this)
                                .getAuthorizationResultFromIntent(data);

                guardarToken(result.getAccessToken());

            } catch (ApiException e) {
                status.setText(
                        "Erro na autorização Google: " +
                        e.getStatusCode()
                );
            }
        }
    }

    private void atualizarContas() {
        contasTexto.setText("Contas selecionadas:\n" +
                android.text.TextUtils.join("\n", contas));
    }

    private void iniciarProcesso() {

        String valor = tempo.getText().toString().trim();
        String texto = mensagem.getText().toString().trim();
        String url = link.getText().toString().trim();

        if (valor.isEmpty() || texto.isEmpty()
                || url.isEmpty() || contas.isEmpty()) {

            status.setText(
                    "Preencha todos os campos e adicione uma conta."
            );
            return;
        }

        try {
            long numero = Long.parseLong(valor);

            if (numero < 1) {
                status.setText("Digite um número a partir de 1.");
                return;
            }

            switch (unidade.getSelectedItemPosition()) {

                case 0:
                    intervaloMillis = numero;
                    break;

                case 1:
                    intervaloMillis =
                            Math.multiplyExact(numero, 1000L);
                    break;

                case 2:
                    intervaloMillis =
                            Math.multiplyExact(numero, 60000L);
                    break;

                default:
                    status.setText("Selecione uma unidade.");
                    return;
            }

            if (intervaloMillis < 1000L) {
                status.setText(
                        "Para envio real, utilize no mínimo 1 segundo."
                );
                return;
            }

            if (!url.startsWith("https://")
                    && !url.startsWith("http://")) {

                status.setText("Link inválido.");
                return;
            }

            tokens.clear();
            indiceConta = 0;
            autorizarProximaConta();

        } catch (NumberFormatException e) {
            status.setText("Número inválido.");

        } catch (ArithmeticException e) {
            status.setText("O tempo informado é muito grande.");

        } catch (Exception e) {
            status.setText("Erro: " + e.getMessage());
        }
    }

    private void autorizarProximaConta() {

        if (indiceConta >= contas.size()) {
            iniciarServico();
            return;
        }

        String email = contas.get(indiceConta);
        status.setText("Autorizando conta " + email + "...");

        AuthorizationRequest request =
                AuthorizationRequest.builder()
                        .setAccount(new Account(email, "com.google"))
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
                                    null, 0, 0, 0
                            );
                        } catch (IntentSender.SendIntentException e) {
                            status.setText(
                                    "Não foi possível abrir a autorização."
                            );
                        }
                    } else {
                        guardarToken(result.getAccessToken());
                    }
                })
                .addOnFailureListener(this, e ->
                        status.setText(
                                "Erro Google: " + e.getMessage()
                        )
                );
    }

    private void guardarToken(String token) {
        if (token == null || token.isEmpty()) {
            status.setText("Token Google inválido.");
            return;
        }

        tokens.add(token);
        indiceConta++;

        status.setText("Conta autorizada. Continuando...");
        autorizarProximaConta();
    }

    private void iniciarServico() {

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
        intent.putStringArrayListExtra("accessTokens", tokens);

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent);
            } else {
                startService(intent);
            }

            status.setText("Contas autorizadas. Serviço iniciado.");

        } catch (Exception e) {
            status.setText("Erro ao iniciar: " + e.getMessage());
        }
    }
}
