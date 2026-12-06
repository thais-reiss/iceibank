package com.iceibank.agencia_java.config;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.iceibank.agencia_java.model.ContaModel;
import com.iceibank.agencia_java.model.Coordenacao;
import com.iceibank.agencia_java.model.Participacao;
import com.iceibank.agencia_java.service.RegistroEventos;
import com.iceibank.agencia_java.service.RelogioVetorial;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class AgenciaEstado {

    private final AgenciaConfig agenciaConfig;
    private final RelogioVetorial relogio;
    private final Map<Integer, ContaModel> contas = new ConcurrentHashMap<>();
    private final Map<String, Participacao> participacoes = new ConcurrentHashMap<>();
    private final Map<String, Coordenacao> coordenacoes = new ConcurrentHashMap<>();
    private final ObjectMapper mapper = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
            .addMixIn(ContaModel.class, ContaPersistida.class);
    private RegistroEventos registro;
    private Path caminho;

    public AgenciaEstado(AgenciaConfig agenciaConfig) {
        this.agenciaConfig = agenciaConfig;
        this.relogio = new RelogioVetorial(agenciaConfig.getIdAgencia(), AgenciaConfig.NUMERO_AGENCIAS);
    }

    @PostConstruct
    public void inicializar() throws IOException {
        Path pasta = agenciaConfig.getDataDir();
        Files.createDirectories(pasta);
        this.caminho = pasta.resolve("estado-agencia-" + agenciaConfig.getIdAgencia() + ".json");
        this.registro = new RegistroEventos("agencia-" + agenciaConfig.getIdAgencia(), pasta);
        carregar();
    }

    private void carregar() throws IOException {
        if (!Files.exists(caminho)) {
            return;
        }
        Dados dados = mapper.readValue(caminho.toFile(), Dados.class);
        for (ContaModel conta : dados.contas()) {
            contas.put(conta.getId(), conta);
        }
        if (dados.participacoes() != null) {
            for (Participacao participacao : dados.participacoes()) {
                participacoes.put(participacao.chave(), participacao);
            }
        }
        if (dados.coordenacoes() != null) {
            for (Coordenacao coordenacao : dados.coordenacoes()) {
                coordenacoes.put(coordenacao.getTxId(), coordenacao);
            }
        }
    }

    public synchronized void salvar() {
        try {
            byte[] json = mapper.writeValueAsBytes(new Dados(
                    new ArrayList<>(contas.values()),
                    new ArrayList<>(participacoes.values()),
                    new ArrayList<>(coordenacoes.values())));
            Path temporario = caminho.resolveSibling(caminho.getFileName() + ".tmp");
            try (FileChannel canal = FileChannel.open(temporario,
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
                ByteBuffer buffer = ByteBuffer.wrap(json);
                while (buffer.hasRemaining()) {
                    canal.write(buffer);
                }
                canal.force(true);
            }
            Files.move(temporario, caminho, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException erro) {
            throw new UncheckedIOException("Falha ao salvar o estado da agência.", erro);
        }
    }

    public RelogioVetorial getRelogio() {
        return relogio;
    }

    public RegistroEventos getRegistro() {
        return registro;
    }

    public Map<Integer, ContaModel> getContas() {
        return contas;
    }

    public Map<String, Participacao> getParticipacoes() {
        return participacoes;
    }

    public Map<String, Coordenacao> getCoordenacoes() {
        return coordenacoes;
    }

    private record Dados(List<ContaModel> contas, List<Participacao> participacoes, List<Coordenacao> coordenacoes) {
    }

    private abstract static class ContaPersistida {
        @JsonProperty(access = JsonProperty.Access.READ_WRITE)
        abstract String getSenha();
    }
}
