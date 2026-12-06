package com.iceibank.agencia_java.controller;

import com.iceibank.agencia_java.model.Operacao;
import com.iceibank.agencia_java.service.ParticipanteService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/2pc")
public class ProtocoloController {

    private final ParticipanteService participante;

    public ProtocoloController(ParticipanteService participante) {
        this.participante = participante;
    }

    public record PedidoPreparar(String txId, Operacao operacao, int coordenador, int[] vetorEnvio) {
    }

    public record PedidoDecidir(String txId, String decisao, int[] vetorEnvio) {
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
}
