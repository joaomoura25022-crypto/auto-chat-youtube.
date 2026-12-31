package com.autochatyoutube.app;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.*;
import android.text.InputType;

public class MainActivity extends Activity {

    EditText mensagem, intervalo, link;
    Button iniciar, parar;
    TextView status;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout tela = new LinearLayout(this);
        tela.setOrientation(1);
        tela.setPadding(30,30,30,30);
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

        intervalo = new EditText(this);
        intervalo.setHint("Intervalo em segundos");
        intervalo.setInputType(InputType.TYPE_CLASS_NUMBER);
        tela.addView(intervalo);

        iniciar = new Button(this);
        iniciar.setText("INICIAR");
        tela.addView(iniciar);

        parar = new Button(this);
        parar.setText("PARAR");
        tela.addView(parar);

        status = new TextView(this);
        status.setText("Aguardando...");
        tela.addView(status);

        iniciar.setOnClickListener(v ->
            status.setText("Tela configurada. Envio automático ainda não conectado.")
        );

        parar.setOnClickListener(v ->
            status.setText("PARADO")
        );

        setContentView(tela);
    }
}
