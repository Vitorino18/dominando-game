package br.com.dominando.mapper;

import br.com.dominando.model.*;
import br.com.dominando.grpc.*;

public final class GrpcMapper {
    private GrpcMapper() {
    }

    // peças //
    public static PecaMensagem converterPeca(Peca peca) {
        return PecaMensagem.newBuilder().setLadoA(peca.getLadoA()).setLadoB(peca.getLadoB()).build();
    }

    // petiscos //
    public static TipoPetiscoMensagem converterPetisco(TipoPetiscos tipo) {
        if (tipo == null) {
            return TipoPetiscoMensagem.PETISCO_NAO_INFORMADO;
        }

        return switch (tipo) {
            case OVO_COLORIDO -> TipoPetiscoMensagem.OVO_COLORIDO;
            case COXINHA -> TipoPetiscoMensagem.COXINHA;
            case TORRESMO -> TipoPetiscoMensagem.TORRESMO;
        };
    }

    // petiscos //
    public static TipoPetiscos converterTipoPetisco(TipoPetiscoMensagem tipo) {
        return switch (tipo) {
            case OVO_COLORIDO -> TipoPetiscos.OVO_COLORIDO;
            case COXINHA -> TipoPetiscos.COXINHA;
            case TORRESMO -> TipoPetiscos.TORRESMO;
            default -> throw new IllegalArgumentException("Tipo de petisco inválido.");
        };
    }


    // fase //
    public static FasePartidaMensagem converterFase(FasePartida fase) {
        return FasePartidaMensagem.valueOf(fase.name());
    }



    // monitoramento de conexão //
    public static MotivoEncerramentoMensagem converterMotivoEncerramento(MotivoEncerramento motivo) {
        return switch (motivo) {
            case NAO_ENCERRADA -> MotivoEncerramentoMensagem.MOTIVO_NAO_INFORMADO;
            case VITORIA_NORMAL -> MotivoEncerramentoMensagem.VITORIA_NORMAL;
            case DESCONEXAO -> MotivoEncerramentoMensagem.DESCONEXAO;
        };
    }
}