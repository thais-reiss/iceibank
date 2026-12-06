package com.iceibank.agencia_java.service;

import com.iceibank.agencia_java.config.AgenciaConfig;
import com.iceibank.agencia_java.config.AgenciaEstado;
import com.iceibank.agencia_java.model.Coordenacao;
import com.iceibank.agencia_java.model.Operacao;
import com.iceibank.agencia_java.model.ParticipanteCoordenacao;
import com.iceibank.agencia_java.security.AutenticacaoInternaFilter;
import jakarta.annotation.PostConstruct;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

@Service
public class CoordenadorService {

    private static final int TIMEOUT_MS = 2000;

    private final AgenciaConfig agenciaConfig;
    private final AgenciaEstado estado;
    private final Falhas falhas;
    private final EventosNuvem eventosNuvem;
    private final RestClient restClient;
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final AtomicBoolean reentregando = new AtomicBoolean(false);

    public CoordenadorService(AgenciaConfig agenciaConfig, AgenciaEstado estado, Falhas falhas,
                              EventosNuvem eventosNuvem) {
        this.agenciaConfig = agenciaConfig;
        this.estado = estado;
        this.falhas = falhas;
        this.eventosNuvem = eventosNuvem;

        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(TIMEOUT_MS);
        fabrica.setReadTimeout(TIMEOUT_MS);
        this.restClient = RestClient.builder()
                .requestFactory(fabrica)
                .defaultHeader(AutenticacaoInternaFilter.CABECALHO, agenciaConfig.getTokenInterno())
                .build();
    }

    public record RespostaVoto(String voto, String motivo, int[] vetorEnvio) {
    }

    public record RespostaDecisao(Boolean ok, int[] vetorEnvio) {
    }

    @PostConstruct
    public void recuperar() {
        synchronized (estado) {
            boolean mudou = false;
            for (Coordenacao coord : estado.getCoordenacoes().values()) {
                if ("PREPARANDO".equals(coord.getEstado())) {
                    coord.setDecisao("ABORT");
                    coord.setEstado("DECIDIDA");
                    mudou = true;
                    registrar("2PC_ABORTO_PRESUMIDO", estado.getRelogio().eventoLocal(), Map.of("txId", coord.getTxId()));
                }
            }
            if (mudou) {
                estado.salvar();
            }
        }
    }

    public Map<String, Object> coordenar(int idOrigem, int idDestino, double valor) {
        String txId = UUID.randomUUID().toString();
        List<ParticipanteCoordenacao> participantes = new ArrayList<>();
        participantes.add(new ParticipanteCoordenacao(agenciaConfig.agenciaResponsavel(idOrigem),
                new Operacao("DEBITO", idOrigem, valor)));
        participantes.add(new ParticipanteCoordenacao(agenciaConfig.agenciaResponsavel(idDestino),
                new Operacao("CREDITO", idDestino, valor)));
        Coordenacao coord = new Coordenacao(txId, participantes);

        synchronized (estado) {
            estado.getCoordenacoes().put(txId, coord);
            estado.salvar();
        }
        registrar("2PC_INICIO", estado.getRelogio().eventoLocal(),
                Map.of("txId", txId, "idOrigem", idOrigem, "idDestino", idDestino, "valor", valor));

        emParalelo(participantes, p -> pedirVoto(txId, p));
        falhas.falhar("coordenador-antes-de-decidir");

        synchronized (estado) {
            boolean todosSim = participantes.stream().allMatch(p -> "SIM".equals(p.getVoto()));
            coord.setDecisao(todosSim ? "COMMIT" : "ABORT");
            coord.setEstado("DECIDIDA");
            estado.salvar();
        }
        registrar("2PC_DECISAO_" + coord.getDecisao(), estado.getRelogio().eventoLocal(), Map.of("txId", txId));
        falhas.falhar("coordenador-apos-decidir");
        eventosNuvem.publicarDecisao(coord);

        emParalelo(participantes, p -> entregarDecisao(coord, p));
        concluirSeTudoConfirmado(coord);
        return resumo(coord);
    }

    public Map<String, Object> statusDe(String txId) {
        Coordenacao coord = estado.getCoordenacoes().get(txId);
        if (coord == null) {
            return Map.of("decisao", "ABORT", "observacao", "transação desconhecida (aborto presumido)");
        }
        if (coord.getDecisao() != null) {
            return Map.of("decisao", coord.getDecisao());
        }
        return Map.of("decisao", "EM_ANDAMENTO");
    }

    @Scheduled(initialDelay = 3000, fixedDelay = 3000)
    public void reentregarPendentes() {
        if (!reentregando.compareAndSet(false, true)) {
            return;
        }
        try {
            List<Coordenacao> decididas = estado.getCoordenacoes().values().stream()
                    .filter(c -> "DECIDIDA".equals(c.getEstado()))
                    .toList();
            for (Coordenacao coord : decididas) {
                List<ParticipanteCoordenacao> pendentes = coord.getParticipantes().stream()
                        .filter(p -> !p.isConfirmou())
                        .toList();
                emParalelo(pendentes, p -> entregarDecisao(coord, p));
                concluirSeTudoConfirmado(coord);
            }
        } finally {
            reentregando.set(false);
        }
    }

    private void pedirVoto(String txId, ParticipanteCoordenacao p) {
        String voto;
        String motivo;
        try {
            int[] vetorEnvio = estado.getRelogio().aoEnviar();
            registrar("2PC_PREPARAR_ENVIADO", vetorEnvio, Map.of("txId", txId, "para", p.getAgencia(),
                    "operacao", p.getOperacao().tipo()));

            Map<String, Object> corpo = new LinkedHashMap<>();
            corpo.put("txId", txId);
            corpo.put("operacao", p.getOperacao());
            corpo.put("coordenador", agenciaConfig.getIdAgencia());
            corpo.put("vetorEnvio", vetorEnvio);

            RespostaVoto resposta = restClient.post()
                    .uri(urlDe(p.getAgencia()) + "/2pc/preparar")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(corpo)
                    .retrieve()
                    .body(RespostaVoto.class);
            if (resposta == null) {
                throw new IllegalStateException("Resposta vazia do participante.");
            }
            if (resposta.vetorEnvio() != null) {
                estado.getRelogio().aoReceber(resposta.vetorEnvio());
            }
            voto = resposta.voto();
            motivo = resposta.motivo();
        } catch (RuntimeException erro) {
            voto = "NAO";
            motivo = "Agência não respondeu a tempo.";
            registrar("2PC_VOTO_TIMEOUT", estado.getRelogio().eventoLocal(),
                    Map.of("txId", txId, "agencia", p.getAgencia()));
        }
        synchronized (estado) {
            p.setVoto(voto);
            p.setMotivo(motivo);
        }
    }

    private void entregarDecisao(Coordenacao coord, ParticipanteCoordenacao p) {
        if (p.isConfirmou()) {
            return;
        }
        try {
            int[] vetorEnvio = estado.getRelogio().aoEnviar();
            registrar("2PC_DECISAO_ENVIADA", vetorEnvio, Map.of("txId", coord.getTxId(), "para", p.getAgencia(),
                    "decisao", coord.getDecisao()));

            Map<String, Object> corpo = new LinkedHashMap<>();
            corpo.put("txId", coord.getTxId());
            corpo.put("decisao", coord.getDecisao());
            corpo.put("vetorEnvio", vetorEnvio);

            RespostaDecisao resposta = restClient.post()
                    .uri(urlDe(p.getAgencia()) + "/2pc/decidir")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(corpo)
                    .retrieve()
                    .body(RespostaDecisao.class);
            if (resposta != null && resposta.vetorEnvio() != null) {
                estado.getRelogio().aoReceber(resposta.vetorEnvio());
            }
            synchronized (estado) {
                p.setConfirmou(true);
            }
        } catch (RuntimeException erro) {
        }
    }

    private void concluirSeTudoConfirmado(Coordenacao coord) {
        boolean concluiu = false;
        synchronized (estado) {
            if ("DECIDIDA".equals(coord.getEstado())
                    && coord.getParticipantes().stream().allMatch(ParticipanteCoordenacao::isConfirmou)) {
                coord.setEstado("CONCLUIDA");
                estado.salvar();
                concluiu = true;
            }
        }
        if (concluiu) {
            registrar("2PC_CONCLUIDA", estado.getRelogio().eventoLocal(),
                    Map.of("txId", coord.getTxId(), "decisao", coord.getDecisao()));
        }
    }

    private Map<String, Object> resumo(Coordenacao coord) {
        Map<String, Object> resumo = new LinkedHashMap<>();
        resumo.put("txId", coord.getTxId());
        resumo.put("resultado", coord.getDecisao());
        resumo.put("motivos", coord.getParticipantes().stream()
                .filter(p -> !"SIM".equals(p.getVoto()))
                .map(ParticipanteCoordenacao::getMotivo)
                .toList());
        resumo.put("pendentesDeConfirmacao", coord.getParticipantes().stream()
                .filter(p -> !p.isConfirmou())
                .map(ParticipanteCoordenacao::getAgencia)
                .toList());
        return resumo;
    }

    private void emParalelo(List<ParticipanteCoordenacao> participantes, Consumer<ParticipanteCoordenacao> acao) {
        CompletableFuture.allOf(participantes.stream()
                        .map(p -> CompletableFuture.runAsync(() -> acao.accept(p), executor))
                        .toArray(CompletableFuture[]::new))
                .join();
    }

    private String urlDe(int idAgencia) {
        return agenciaConfig.buscarAgencia(idAgencia).getUrl();
    }

    private void registrar(String tipo, int[] vetor, Map<String, Object> detalhes) {
        try {
            estado.getRegistro().registrar(tipo, vetor, detalhes);
        } catch (IOException erro) {
            System.err.println("Falha ao registrar o evento " + tipo + ": " + erro.getMessage());
        }
    }
}
