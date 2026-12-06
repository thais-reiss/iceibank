package com.iceibank.agencia_java.service;

import com.iceibank.agencia_java.config.AgenciaConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

@Component
public class Falhas {

    private final AgenciaConfig agenciaConfig;

    @Value("${FALHA_2PC:}")
    private String pontoAtivo;

    public Falhas(AgenciaConfig agenciaConfig) {
        this.agenciaConfig = agenciaConfig;
    }

    public void falhar(String ponto) {
        if (!ponto.equals(pontoAtivo)) {
            return;
        }
        int idAgencia = agenciaConfig.getIdAgencia();
        Path marcador = agenciaConfig.getDataDir().resolve("falha-" + idAgencia + "-" + ponto + ".consumida");
        if (Files.exists(marcador)) {
            return;
        }
        try {
            Files.writeString(marcador, Instant.now().toString());
        } catch (IOException erro) {
            System.err.println("Falha ao criar o marcador " + marcador + ": " + erro.getMessage());
        }
        System.err.println("[FALHA INJETADA] " + ponto + ": derrubando a agência " + idAgencia + " agora");
        System.err.flush();
        Runtime.getRuntime().halt(1);
    }
}
