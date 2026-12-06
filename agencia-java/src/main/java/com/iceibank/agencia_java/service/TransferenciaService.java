package com.iceibank.agencia_java.service;

import com.iceibank.agencia_java.config.AgenciaConfig;
import com.iceibank.agencia_java.config.AgenciaEstado;
import com.iceibank.agencia_java.model.ContaModel;
import com.iceibank.agencia_java.model.ResultadoTransferencia;
import com.iceibank.agencia_java.security.AutenticacaoInternaFilter;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class TransferenciaService {

    private static final int TIMEOUT_ENCAMINHAMENTO_MS = 15000;

    private final AgenciaConfig agenciaConfig;
    private final AgenciaEstado estado;
    private final BullyService bully;
    private final CoordenadorService coordenador;
    private final AlertaSaldoBaixo alertaSaldoBaixo;
    private final RestClient restClient;

    public TransferenciaService(AgenciaConfig agenciaConfig, AgenciaEstado estado, BullyService bully,
                                CoordenadorService coordenador, AlertaSaldoBaixo alertaSaldoBaixo) {
        this.agenciaConfig = agenciaConfig;
        this.estado = estado;
        this.bully = bully;
        this.coordenador = coordenador;
        this.alertaSaldoBaixo = alertaSaldoBaixo;

        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(TIMEOUT_ENCAMINHAMENTO_MS);
        fabrica.setReadTimeout(TIMEOUT_ENCAMINHAMENTO_MS);
        this.restClient = RestClient.builder()
                .requestFactory(fabrica)
                .defaultHeader(AutenticacaoInternaFilter.CABECALHO, agenciaConfig.getTokenInterno())
                .build();
    }

    private ResultadoTransferencia erro(int status, String mensagem) {
        return new ResultadoTransferencia(status, Map.of("erro", mensagem));
    }

    public ResultadoTransferencia executar(int idOrigem, int idDestino, double valor) {
        if (valor <= 0) {
            return erro(400, "O valor da transferência deve ser maior que zero.");
        }
        if (idOrigem == idDestino) {
            return erro(400, "Origem e destino devem ser diferentes.");
        }

        Integer lider = bully.obterLiderAtual();
        if (lider == null) {
            return erro(503, "Sem líder eleito no momento. Tente novamente.");
        }

        ResultadoTransferencia resultado;
        if (lider == agenciaConfig.getIdAgencia()) {
            resultado = comStatus(coordenador.coordenar(idOrigem, idDestino, valor));
        } else {
            resultado = encaminharAoLider(lider, idOrigem, idDestino, valor);
        }
        return completarParaClientes(resultado, idOrigem);
    }

    public static ResultadoTransferencia comStatus(Map<String, Object> resumo) {
        return new ResultadoTransferencia("COMMIT".equals(resumo.get("resultado")) ? 200 : 422, resumo);
    }

    @SuppressWarnings("unchecked")
    private ResultadoTransferencia encaminharAoLider(int lider, int idOrigem, int idDestino, double valor) {
        try {
            ResponseEntity<Map> resposta = restClient.post()
                    .uri(agenciaConfig.buscarAgencia(lider).getUrl() + "/2pc/coordenar")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("idOrigem", idOrigem, "idDestino", idDestino, "valor", valor))
                    .retrieve()
                    .onStatus(status -> true, (requisicao, respostaHttp) -> { })
                    .toEntity(Map.class);
            Map<String, Object> corpo = resposta.getBody() == null ? Map.of() : resposta.getBody();
            return new ResultadoTransferencia(resposta.getStatusCode().value(), corpo);
        } catch (RestClientException erro) {
            return erro(503, "Coordenador indisponível. O resultado pode ainda ser aplicado; confira o saldo antes de tentar de novo.");
        }
    }

    private ResultadoTransferencia completarParaClientes(ResultadoTransferencia resultado, int idOrigem) {
        Map<String, Object> corpo = new LinkedHashMap<>(resultado.corpo());
        Object decisao = corpo.get("resultado");

        if ("COMMIT".equals(decisao)) {
            ContaModel contaOrigem = estado.getContas().get(idOrigem);
            corpo.put("mensagem", "Transferência concluída.");
            corpo.put("saldoBaixo", contaOrigem != null && alertaSaldoBaixo.saldoEstaBaixo(contaOrigem));
        } else if ("ABORT".equals(decisao) && !corpo.containsKey("erro")) {
            Object motivos = corpo.get("motivos");
            String texto = motivos instanceof List<?> lista && !lista.isEmpty()
                    ? String.join(" ", lista.stream().map(String::valueOf).toList())
                    : "Transferência não realizada.";
            corpo.put("erro", texto);
        }
        return new ResultadoTransferencia(resultado.status(), corpo);
    }
}
