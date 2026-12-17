package br.com.dominando.modos.solo.controller;

import br.com.dominando.model.*;
import br.com.dominando.modos.solo.service.PartidaSoloService;
import br.com.dominando.modos.solo.dto.EstadoPartidaSolo;

public class PartidaSoloController {
    private final PartidaSoloService service;

    public PartidaSoloController(String nomeJogador) {
        this.service = new PartidaSoloService(nomeJogador);
    }

    public void iniciar() {
        service.iniciar();
    }

    public void atualizar() {
        service.atualizar();
    }

    public boolean isVezDoJogador() {
        return service.isVezDoJogador();
    }

    public ResultadoJogada jogarPeca(int indicePeca, LadoMesa lado) {
        return service.jogarPeca(indicePeca, lado);
    }

    public ResultadoJogada comprarPeca() {
        return service.comprarPeca();
    }

    public ResultadoJogada passarVez() {
        return service.passarVez();
    }

    public ResultadoPetiscosLoja comprarPetisco(TipoPetiscos tipo) {
        return service.comprarPetisco(tipo);
    }

    public UsoPetisco utilizarPetisco(TipoPetiscos tipo, Integer indicePeca) {
        return service.utilizarPetisco(tipo, indicePeca);
    }

    public void confirmarPreparacao() {
        service.confirmarPreparacao();
    }

    public EstadoPartidaSolo consultarEstado() {
        return service.consultarEstado();
    }
}
