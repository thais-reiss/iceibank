package com.iceibank.agencia_java.controller;

import com.iceibank.agencia_java.config.AgenciaConfig;
import com.iceibank.agencia_java.config.AgenciaEstado;
import com.iceibank.agencia_java.model.Operacao;
import com.iceibank.agencia_java.model.ResultadoTransferencia;
import com.iceibank.agencia_java.service.BullyService;
import com.iceibank.agencia_java.service.CoordenadorService;
import com.iceibank.agencia_java.service.ParticipanteService;
import com.iceibank.agencia_java.service.TransferenciaService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/2pc")
public class ProtocoloController {

    private final AgenciaConfig agenciaConfig;
    private final AgenciaEstado estado;
    private final BullyService bully;
    private final ParticipanteService participante;
    private final CoordenadorService coordenador;

    public ProtocoloController(AgenciaConfig agenciaConfig, AgenciaEstado estado, BullyService bully,
                               ParticipanteService participante, CoordenadorService coordenador) {
        this.agenciaConfig = agenciaConfig;
        this.estado = estado;
        this.bully = bully;
        this.participante = participante;
        this.coordenador = coordenador;
    }

    public record PedidoPreparar(String txId, Operacao operacao, int coordenador, int[] vetorEnvio) {
    }

    public record PedidoDecidir(String txId, String decisao, int[] vetorEnvio) {
    }

    public record PedidoCoordenar(Integer idOrigem, Integer idDestino, Double valor) {
    }

    @PostMapping("/preparar")
    public ResponseEntity<?> preparar(@RequestBody PedidoPreparar pedido) {
        if (pedido.txId() == null || pedido.operacao() == null) {
            return ResponseEntity.badRequest().body(Map.of("erro", "Informe txId e operacao."));
        }
        return ResponseEntity.ok(participante.preparar(pedido.txId(), pedido.operacao(), pedido.coordenador(), pedido.vetorEnvio()));
    }

    @PostMapping("/decidir")
    public ResponseEntity<?> decidir(@RequestBody PedidoDecidir pedido) {
        if (pedido.txId() == null) {
            return ResponseEntity.badRequest().body(Map.of("erro", "Informe txId."));
        }
        Map<String, Object> resultado = participante.decidir(pedido.txId(), pedido.decisao(), pedido.vetorEnvio());
        return ResponseEntity.status(resultado.containsKey("erro") ? 409 : 200).body(resultado);
    }

    @PostMapping("/coordenar")
    public ResponseEntity<?> coordenar(@RequestBody PedidoCoordenar pedido) {
        Integer lider = bully.obterLiderAtual();
        if (lider == null || lider != agenciaConfig.getIdAgencia()) {
            return ResponseEntity.status(409).body(Map.of("erro", "Esta agência não é a líder."));
        }
        if (pedido.idOrigem() == null || pedido.idDestino() == null || pedido.valor() == null || pedido.valor() <= 0) {
            return ResponseEntity.badRequest().body(Map.of("erro", "Informe idOrigem, idDestino e valor (> 0)."));
        }
        ResultadoTransferencia resultado = TransferenciaService.comStatus(
                coordenador.coordenar(pedido.idOrigem(), pedido.idDestino(), pedido.valor()));
        return ResponseEntity.status(resultado.status()).body(resultado.corpo());
    }

    @GetMapping("/transacoes")
    public Map<String, Object> transacoes() {
        Map<String, Object> resposta = new LinkedHashMap<>();
        synchronized (estado) {
            resposta.put("coordenacoes", new ArrayList<>(estado.getCoordenacoes().values()));
            resposta.put("participacoes", new ArrayList<>(estado.getParticipacoes().values()));
        }
        resposta.put("vetor", estado.getRelogio().obterVetorAtual());
        return resposta;
    }

    @GetMapping("/status/{txId}")
    public Map<String, Object> status(@PathVariable String txId) {
        return coordenador.statusDe(txId);
    }
}
