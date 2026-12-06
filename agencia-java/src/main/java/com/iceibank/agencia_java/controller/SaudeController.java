package com.iceibank.agencia_java.controller;

import com.iceibank.agencia_java.config.AgenciaConfig;
import com.iceibank.agencia_java.config.AgenciaEstado;
import com.iceibank.agencia_java.service.BullyService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
public class SaudeController {

    private final AgenciaConfig agenciaConfig;
    private final AgenciaEstado estado;
    private final BullyService bullyService;

    public SaudeController(AgenciaConfig agenciaConfig, AgenciaEstado estado, BullyService bullyService) {
        this.agenciaConfig = agenciaConfig;
        this.estado = estado;
        this.bullyService = bullyService;
    }

    @GetMapping("/saude")
    public Map<String, Object> saude() {
        Map<String, Object> resposta = new LinkedHashMap<>();
        resposta.put("status", "ok");
        resposta.put("idAgencia", agenciaConfig.getIdAgencia());
        resposta.put("lider", bullyService.obterLiderAtual());
        resposta.put("contas", estado.getContas().size());
        return resposta;
    }
}
