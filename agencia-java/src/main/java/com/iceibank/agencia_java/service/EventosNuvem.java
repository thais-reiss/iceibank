package com.iceibank.agencia_java.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.iceibank.agencia_java.config.AgenciaConfig;
import com.iceibank.agencia_java.config.AgenciaEstado;
import com.iceibank.agencia_java.model.Coordenacao;
import com.iceibank.agencia_java.model.Operacao;
import com.iceibank.agencia_java.model.ParticipanteCoordenacao;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.SnsClientBuilder;
import software.amazon.awssdk.services.sns.model.PublishRequest;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Service
public class EventosNuvem {

    private static final Duration TIMEOUT = Duration.ofSeconds(2);

    private final AgenciaConfig agenciaConfig;
    private final AgenciaEstado estado;
    private final String topico;
    private final SnsClient cliente;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final ObjectMapper mapper = new ObjectMapper();

    public EventosNuvem(AgenciaConfig agenciaConfig, AgenciaEstado estado,
                        @Value("${SNS_TOPIC_ARN:}") String topico,
                        @Value("${AWS_ENDPOINT_URL:}") String endpoint) {
        this.agenciaConfig = agenciaConfig;
        this.estado = estado;
        this.topico = topico;
        this.cliente = topico.isBlank() ? null : criarCliente(endpoint);
    }

    private SnsClient criarCliente(String endpoint) {
        SnsClientBuilder builder = SnsClient.builder()
                .httpClientBuilder(UrlConnectionHttpClient.builder()
                        .connectionTimeout(TIMEOUT)
                        .socketTimeout(TIMEOUT))
                .overrideConfiguration(c -> c.apiCallTimeout(TIMEOUT).retryStrategy(r -> r.maxAttempts(1)));
        if (!endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint));
        }
        return builder.build();
    }

    public void publicarDecisao(Coordenacao coord) {
        if (cliente == null) {
            return;
        }
        Operacao debito = operacao(coord, "DEBITO");
        Operacao credito = operacao(coord, "CREDITO");

        Map<String, Object> evento = new LinkedHashMap<>();
        evento.put("txId", coord.getTxId());
        evento.put("resultado", coord.getDecisao());
        evento.put("idOrigem", debito.idConta());
        evento.put("idDestino", credito.idConta());
        evento.put("valor", debito.valor());
        evento.put("coordenador", agenciaConfig.getIdAgencia());
        evento.put("decididaEm", Instant.now().toString());

        executor.submit(() -> publicar(coord.getTxId(), evento));
    }

    private void publicar(String txId, Map<String, Object> evento) {
        try {
            cliente.publish(PublishRequest.builder()
                    .topicArn(topico)
                    .message(mapper.writeValueAsString(evento))
                    .build());
            registrar("NUVEM_EVENTO_PUBLICADO", Map.of("txId", txId));
        } catch (JsonProcessingException | RuntimeException erro) {
            registrar("NUVEM_PUBLICACAO_FALHOU", Map.of("txId", txId, "erro", erro.getClass().getSimpleName()));
        }
    }

    private Operacao operacao(Coordenacao coord, String tipo) {
        return coord.getParticipantes().stream()
                .map(ParticipanteCoordenacao::getOperacao)
                .filter(o -> tipo.equals(o.tipo()))
                .findFirst()
                .orElseThrow();
    }

    private void registrar(String tipo, Map<String, Object> detalhes) {
        try {
            estado.getRegistro().registrar(tipo, estado.getRelogio().eventoLocal(), detalhes);
        } catch (IOException erro) {
            System.err.println("Falha ao registrar o evento " + tipo + ": " + erro.getMessage());
        }
    }

    @PreDestroy
    public void encerrar() {
        executor.shutdownNow();
        if (cliente != null) {
            cliente.close();
        }
    }
}
