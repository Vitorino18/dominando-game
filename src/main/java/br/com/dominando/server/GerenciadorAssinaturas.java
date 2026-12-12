package br.com.dominando.server;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

public class GerenciadorAssinaturas {
    private final List<AssinaturaJogo> assinaturas = new CopyOnWriteArrayList<>();


    public void adicionar(AssinaturaJogo assinatura) {assinaturas.add(assinatura);
    }

    public boolean remover(AssinaturaJogo assinatura) {
        return assinaturas.remove(assinatura);
    }

    public long quantidadeStreamsAtivos(String token) {
        return assinaturas.stream().filter(AssinaturaJogo::isAtiva).filter(assinatura -> Objects.equals(assinatura.getToken(), token)).count();
    }

    public int quantidadeAssinaturasAtivas() {
        return (int) assinaturas.stream().filter(AssinaturaJogo::isAtiva).count();
    }

    public int quantidadeAssinaturas() {
        return assinaturas.size();
    }

    public List<AssinaturaJogo> listarAssinaturas() {
        return List.copyOf(assinaturas);
    }

    public List<AssinaturaJogo> removerExpiradas(Predicate<String> heartbeatExpirado) {
        List<AssinaturaJogo> expiradas = new ArrayList<>();

        for (AssinaturaJogo assinatura : assinaturas) {
            if (heartbeatExpirado.test(assinatura.getToken())) {
                expiradas.add(assinatura);
            }
        }

        assinaturas.removeAll(expiradas);
        return expiradas;
    }

    public List<AssinaturaJogo> removerTodas() {
        List<AssinaturaJogo> removidas = new ArrayList<>(assinaturas);

        assinaturas.clear();
        return removidas;
    }
}
