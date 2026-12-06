import java.io.PrintStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class Transacoes {

    private static final int NUMERO_AGENCIAS = 3;
    private static final int OFFSET = 22;

    public static void main(String[] args) {
        PrintStream saida = System.console() != null
                ? System.out
                : new PrintStream(System.out, true, StandardCharsets.UTF_8);

        String token = System.getenv().getOrDefault("TOKEN_INTERNO", "");
        int portaBase = Integer.parseInt(System.getenv().getOrDefault("PORTA_BASE", String.valueOf(4000 + OFFSET)));
        String[] hosts = System.getenv().getOrDefault("AGENCIAS_HOSTS", "localhost,localhost,localhost").split(",");

        HttpClient cliente = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();

        for (int id = 0; id < NUMERO_AGENCIAS; id++) {
            String url = "http://" + hosts[id].trim() + ":" + (portaBase + id);
            saida.println();
            saida.println("=== Agência " + id + " (" + url + ") ===");
            try {
                HttpRequest requisicao = HttpRequest.newBuilder(URI.create(url + "/2pc/transacoes"))
                        .header("x-token-interno", token)
                        .timeout(Duration.ofSeconds(2))
                        .GET()
                        .build();
                HttpResponse<String> resposta = cliente.send(requisicao, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (resposta.statusCode() != 200) {
                    saida.println("  resposta " + resposta.statusCode() + " (token interno correto?)");
                    continue;
                }

                Map<?, ?> dados = (Map<?, ?>) new LeitorJson(resposta.body()).ler();
                List<?> coordenacoes = (List<?>) dados.get("coordenacoes");
                List<?> participacoes = (List<?>) dados.get("participacoes");

                for (Object item : coordenacoes) {
                    Map<?, ?> c = (Map<?, ?>) item;
                    saida.println("  [coordenador] " + curto(c.get("txId")) + "  estado=" + c.get("estado")
                            + "  decisao=" + c.get("decisao"));
                }
                for (Object item : participacoes) {
                    Map<?, ?> p = (Map<?, ?>) item;
                    Map<?, ?> operacao = (Map<?, ?>) p.get("operacao");
                    saida.println("  [participante] " + curto(p.get("txId")) + "  " + operacao.get("tipo")
                            + " conta " + numero(operacao.get("idConta")) + " valor " + numero(operacao.get("valor"))
                            + "  estado=" + p.get("estado"));
                }
                if (coordenacoes.isEmpty() && participacoes.isEmpty()) {
                    saida.println("  (nenhuma transação)");
                }
            } catch (Exception erro) {
                saida.println("  fora do ar");
            }
        }
    }

    private static String curto(Object txId) {
        String texto = String.valueOf(txId);
        return texto.length() > 8 ? texto.substring(0, 8) : texto;
    }

    private static String numero(Object valor) {
        if (valor instanceof Double d && d == Math.rint(d)) {
            return String.valueOf(d.longValue());
        }
        return String.valueOf(valor);
    }

    private static class LeitorJson {
        private final String texto;
        private int posicao;

        LeitorJson(String texto) {
            this.texto = texto;
        }

        Object ler() {
            pularEspacos();
            char c = texto.charAt(posicao);
            if (c == '{') return lerObjeto();
            if (c == '[') return lerLista();
            if (c == '"') return lerTexto();
            if (texto.startsWith("true", posicao)) { posicao += 4; return true; }
            if (texto.startsWith("false", posicao)) { posicao += 5; return false; }
            if (texto.startsWith("null", posicao)) { posicao += 4; return null; }
            return lerNumero();
        }

        private Map<String, Object> lerObjeto() {
            Map<String, Object> mapa = new LinkedHashMap<>();
            posicao++;
            pularEspacos();
            if (texto.charAt(posicao) == '}') { posicao++; return mapa; }
            while (true) {
                pularEspacos();
                String chave = lerTexto();
                pularEspacos();
                posicao++;
                mapa.put(chave, ler());
                pularEspacos();
                if (texto.charAt(posicao++) == '}') return mapa;
            }
        }

        private List<Object> lerLista() {
            List<Object> lista = new ArrayList<>();
            posicao++;
            pularEspacos();
            if (texto.charAt(posicao) == ']') { posicao++; return lista; }
            while (true) {
                lista.add(ler());
                pularEspacos();
                if (texto.charAt(posicao++) == ']') return lista;
            }
        }

        private String lerTexto() {
            StringBuilder sb = new StringBuilder();
            posicao++;
            while (true) {
                char c = texto.charAt(posicao++);
                if (c == '"') return sb.toString();
                if (c == '\\') {
                    char escapado = texto.charAt(posicao++);
                    switch (escapado) {
                        case 'n' -> sb.append('\n');
                        case 't' -> sb.append('\t');
                        case 'r' -> sb.append('\r');
                        case 'b' -> sb.append('\b');
                        case 'f' -> sb.append('\f');
                        case 'u' -> {
                            sb.append((char) Integer.parseInt(texto.substring(posicao, posicao + 4), 16));
                            posicao += 4;
                        }
                        default -> sb.append(escapado);
                    }
                } else {
                    sb.append(c);
                }
            }
        }

        private Double lerNumero() {
            int inicio = posicao;
            while (posicao < texto.length() && "+-0123456789.eE".indexOf(texto.charAt(posicao)) >= 0) {
                posicao++;
            }
            return Double.parseDouble(texto.substring(inicio, posicao));
        }

        private void pularEspacos() {
            while (posicao < texto.length() && Character.isWhitespace(texto.charAt(posicao))) {
                posicao++;
            }
        }
    }
}
