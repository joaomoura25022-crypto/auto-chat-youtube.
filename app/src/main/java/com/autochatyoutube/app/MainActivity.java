
package com.autochatyoutube.app;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.os.Build;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.*;
import android.text.InputType;

import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.auth.api.signin.GoogleSignInClient;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.common.api.Scope;

public class MainActivity extends Activity {

    private static final int RC_SIGN_IN = 1001;
    private static final String YOUTUBE_SCOPE =
            "https://www.googleapis.com/auth/youtube.force-ssl";

    EditText mensagem, tempo, link;
    Button iniciar, parar;
    TextView status;
    Spinner unidade;

    GoogleSignInClient signInClient;
    long intervaloMillis;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        GoogleSignInOptions options =
                new GoogleSignInOptions.Builder(
                        GoogleSignInOptions.DEFAULT_SIGN_IN)
                        .requestEmail()
                        .requestScopes(new Scope(YOUTUBE_SCOPE))
                        .build();

        signInClient = GoogleSignIn.getClient(this, options);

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
                status.setText("O intervalo mínimo é 1000 ms.");
                return;
            }

            if (!url.startsWith("https://") &&
                    !url.startsWith("http://")) {
                status.setText("Informe um link válido do YouTube.");
                return;
            }

            GoogleSignInAccount conta =
                    GoogleSignIn.getLastSignedInAccount(this);

            if (conta != null &&
                    conta.getGrantedScopes().contains(
                            new Scope(YOUTUBE_SCOPE))) {
                iniciarServico(conta.getEmail());
            } else {
                status.setText("Conecte sua conta Google...");
                startActivityForResult(
                        signInClient.getSignInIntent(),
                        RC_SIGN_IN
                );
            }

        } catch (ArithmeticException | NumberFormatException e) {
            status.setText("Intervalo inválido ou muito grande.");
        }
    }

    private void iniciarServico(String email) {

        Intent intent = new Intent(this, ChatService.class);

        intent.putExtra("videoUrl",
                link.getText().toString().trim());

        intent.putExtra("message",
                mensagem.getText().toString().trim());

        intent.putExtra("intervalMs", intervaloMillis);

        intent.putExtra("accountName", email);

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent);
            } else {
                startService(intent);
            }

            status.setText("Serviço iniciado. Verificando conexão...");
        } catch (Exception e) {
            status.setText("Não foi possível iniciar: " + e.getMessage());
        }
    }

    private void pararProcesso() {

        Intent intent = new Intent(this, ChatService.class);
        intent.setAction(ChatService.ACTION_STOP);
        startService(intent);

        status.setText("PARADO");
    }

    @Override
    protected void onActivityResult(
            int requestCode,
            int resultCode,
            Intent data) {

        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == RC_SIGN_IN) {
            try {
                GoogleSignInAccount conta =
                        GoogleSignIn.getSignedInAccountFromIntent(data)
                                .getResult(ApiException.class);

                if (conta != null && conta.getEmail() != null) {
                    iniciarServico(conta.getEmail());
                } else {
                    status.setText("Conta Google não identificada.");
                }

            } catch (ApiException e) {
                status.setText(
                        "Erro na autenticação Google: " +
                        e.getStatusCode()
                );
            }
        }
    }
}
