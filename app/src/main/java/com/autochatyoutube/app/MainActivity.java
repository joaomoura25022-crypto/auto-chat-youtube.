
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
            status.setText("O tempo mínimo é 1.");
            return;
        }

        switch (unidade.getSelectedItemPosition()) {

            case 0:
                // Milissegundos
                intervaloMillis = numero;
                break;

            case 1:
                // Segundos
                intervaloMillis =
                        Math.multiplyExact(numero, 1000L);
                break;

            case 2:
                // Minutos
                intervaloMillis =
                        Math.multiplyExact(numero, 60000L);
                break;

            default:
                status.setText("Selecione uma unidade de tempo.");
                return;
        }

        if (intervaloMillis < 1000L) {
            status.setText(
                    "Para envio automático, o mínimo é 1 segundo."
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
