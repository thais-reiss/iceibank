package com.iceibank.agencia_java.service;

import com.iceibank.agencia_java.config.AgenciaConfig;
import com.iceibank.agencia_java.config.AgenciaEstado;
import com.iceibank.agencia_java.model.ContaModel;
import com.iceibank.agencia_java.model.Operacao;
import com.iceibank.agencia_java.model.Participacao;
import com.iceibank.agencia_java.security.AutenticacaoInternaFilter;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class ParticipanteService {

    private static final int TIMEOUT_MS = 2000;

    private final AgenciaConfig agenciaConfig;
    private final AgenciaEstado estado;
    private final Falhas falhas;
    private final AlertaSaldoBaixo alertaSaldoBaixo;
    private final RestClient restClient;
    private final Set<String> avisouBloqueio = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean resolvendo = new AtomicBoolean(false);

    public ParticipanteService(AgenciaConfig agenciaConfig, AgenciaEstado estado, Falhas falhas,
                               AlertaSaldoBaixo alertaSaldoBaixo) {
        this.agenciaConfig = agenciaConfig;
        this.estado = estado;
        this.falhas = falhas;
        this.alertaSaldoBaixo = alertaSaldoBaixo;

        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(TIMEOUT_MS);
        fabrica.setReadTimeout(TIMEOUT_MS);
        this.restClient = RestClient.builder()
                .requestFactory(fabrica)
                .defaultHeader(AutenticacaoInternaFilter.CABECALHO, agenciaConfig.getTokenInterno())
                .build();
    }

    public Map<String, Object> preparar(String txId, Operacao operacao, int coordenador, int[] vetorEnvio) {
        synchronized (estado) {
            if (vetorEnvio != null) {
                estado.getRelogio().aoReceber(vetorEnvio);
            }

            String chave = txId + ":" + operacao.tipo();
            Participacao existente = estado.getParticipacoes().get(chave);
            if (existente != null) {
                return resposta("voto", "ABORTADO".equals(existente.getEstado()) ? "NAO" : "SIM");
            }

            ContaModel conta = estado.getContas().get(operacao.idConta());
            String motivo = null;
            if (!"DEBITO".equals(operacao.tipo()) && !"CREDITO".equals(operacao.tipo())) {
                motivo = "Operação inválida.";
            } else if (operacao.valor() <= 0) {
                motivo = "Valor inválido.";
            } else if (conta == null) {
                motivo = "Conta não encontrada nesta agência.";
            } else if ("DEBITO".equals(operacao.tipo()) && conta.getDisponivel() < operacao.valor()) {
                motivo = "Saldo insuficiente.";
            }

            if (motivo != null) {
                estado.getParticipacoes().put(chave, new Participacao(txId, coordenador, operacao, "ABORTADO", motivo));
                estado.salvar();
                registrar("2PC_VOTO_NAO", estado.getRelogio().eventoLocal(), Map.of("txId", txId, "motivo", motivo));
                Map<String, Object> resposta = resposta("voto", "NAO");
                resposta.put("motivo", motivo);
                return resposta;
            }

            if ("DEBITO".equals(operacao.tipo())) {
                conta.setReservado(conta.getReservado() + operacao.valor());
            }
            estado.getParticipacoes().put(chave, new Participacao(txId, coordenador, operacao, "PREPARADO", null));
            estado.salvar();
            registrar("2PC_VOTO_SIM", estado.getRelogio().eventoLocal(), Map.of("txId", txId, "operacao",
                    Map.of("tipo", operacao.tipo(), "idConta", operacao.idConta(), "valor", operacao.valor())));
            falhas.falhar("participante-apos-votar");
            return resposta("voto", "SIM");
        }
    }

    public Map<String, Object> decidir(String txId, String decisao, int[] vetorEnvio) {
        List<ContaModel> debitadas = new ArrayList<>();
        Map<String, Object> resultado = aplicarDecisao(txId, decisao, vetorEnvio, debitadas);
        for (ContaModel conta : debitadas) {
            alertaSaldoBaixo.verificar(conta);
        }
        return resultado;
    }

    private Map<String, Object> aplicarDecisao(String txId, String decisao, int[] vetorEnvio, List<ContaModel> debitadas) {
        synchronized (estado) {
            if (vetorEnvio != null) {
                estado.getRelogio().aoReceber(vetorEnvio);
            }

            if (!"COMMIT".equals(decisao) && !"ABORT".equals(decisao)) {
                return Map.of("erro", "Decisão inválida.");
            }

            List<Participacao> minhas = estado.getParticipacoes().values().stream()
                    .filter(p -> p.getTxId().equals(txId))
                    .toList();
            if (minhas.isEmpty()) {
                if ("ABORT".equals(decisao)) {
                    return resposta("ok", true);
                }
                return Map.of("erro", "Transação desconhecida por este participante.");
            }

            falhas.falhar("participante-antes-de-aplicar");
            for (Participacao p : minhas) {
                if (!"PREPARADO".equals(p.getEstado())) {
                    continue;
                }
                ContaModel conta = estado.getContas().get(p.getOperacao().idConta());
                String tipo = p.getOperacao().tipo();
                double valor = p.getOperacao().valor();
                if ("COMMIT".equals(decisao)) {
                    if ("DEBITO".equals(tipo)) {
                        conta.setSaldo(conta.getSaldo() - valor);
                        conta.setReservado(conta.getReservado() - valor);
                        debitadas.add(conta);
                    } else {
                        conta.setSaldo(conta.getSaldo() + valor);
                    }
                    p.setEstado("COMMITADO");
                } else {
                    if ("DEBITO".equals(tipo)) {
                        conta.setReservado(conta.getReservado() - valor);
                    }
                    p.setEstado("ABORTADO");
                }
                registrar("2PC_" + decisao + "_APLICADO", estado.getRelogio().eventoLocal(),
                        Map.of("txId", txId, "tipo", tipo, "valor", valor));
            }
            estado.salvar();
            return resposta("ok", true);
        }
    }

    @Scheduled(initialDelay = 0, fixedDelay = 3000)
    public void resolverEmDuvida() {
        if (!resolvendo.compareAndSet(false, true)) {
            return;
        }
        try {
            List<Participacao> emDuvida = estado.getParticipacoes().values().stream()
                    .filter(p -> "PREPARADO".equals(p.getEstado()))
                    .toList();
            for (Participacao p : emDuvida) {
                String url = agenciaConfig.buscarAgencia(p.getCoordenador()).getUrl() + "/2pc/status/" + p.getTxId();
                try {
                    Map<?, ?> corpo = restClient.get().uri(url).retrieve().body(Map.class);
                    Object decisao = corpo == null ? null : corpo.get("decisao");
                    if ("COMMIT".equals(decisao) || "ABORT".equals(decisao)) {
                        registrar("2PC_RESOLVIDA_POR_CONSULTA", estado.getRelogio().eventoLocal(),
                                Map.of("txId", p.getTxId(), "decisao", decisao));
                        decidir(p.getTxId(), (String) decisao, null);
                        avisouBloqueio.remove(p.getTxId());
                    }
                } catch (RestClientException erro) {
                    if (avisouBloqueio.add(p.getTxId())) {
                        registrar("2PC_BLOQUEADA_AGUARDANDO_COORDENADOR", estado.getRelogio().eventoLocal(),
                                Map.of("txId", p.getTxId(), "coordenador", p.getCoordenador()));
                    }
                }
            }
        } finally {
            resolvendo.set(false);
        }
    }

    private Map<String, Object> resposta(String campo, Object valor) {
        Map<String, Object> resposta = new LinkedHashMap<>();
        resposta.put(campo, valor);
        resposta.put("vetorEnvio", estado.getRelogio().aoEnviar());
        return resposta;
    }

    private void registrar(String tipo, int[] vetor, Map<String, Object> detalhes) {
        try {
            estado.getRegistro().registrar(tipo, vetor, detalhes);
        } catch (IOException erro) {
            System.err.println("Falha ao registrar o evento " + tipo + ": " + erro.getMessage());
        }
    }
}
