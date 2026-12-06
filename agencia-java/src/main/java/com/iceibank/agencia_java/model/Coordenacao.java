package com.iceibank.agencia_java.model;

import java.util.ArrayList;
import java.util.List;

public class Coordenacao {
    private String txId;
    private String estado;
    private String decisao;
    private List<ParticipanteCoordenacao> participantes = new ArrayList<>();

    public Coordenacao() { }

    public Coordenacao(String txId, List<ParticipanteCoordenacao> participantes) {
        this.txId = txId;
        this.estado = "PREPARANDO";
        this.participantes = participantes;
    }

    public String getTxId() {
        return txId;
    }

    public void setTxId(String txId) {
        this.txId = txId;
    }

    public String getEstado() {
        return estado;
    }

    public void setEstado(String estado) {
        this.estado = estado;
    }

    public String getDecisao() {
        return decisao;
    }

    public void setDecisao(String decisao) {
        this.decisao = decisao;
    }

    public List<ParticipanteCoordenacao> getParticipantes() {
        return participantes;
    }

    public void setParticipantes(List<ParticipanteCoordenacao> participantes) {
        this.participantes = participantes;
    }
}
