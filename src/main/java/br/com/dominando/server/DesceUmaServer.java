package br.com.dominando.server;
import br.com.dominando.service.SalaService;
import io.grpc.Server;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import java.io.IOException;
import java.net.InetSocketAddress;

// servidor rodando com apenas o mesmo wifi //
public class DesceUmaServer {
    private static final int PORTA = 50051;

    public static void main(String[] args) throws IOException, InterruptedException {
        SalaService salaService = new SalaService();

        Server servidor = NettyServerBuilder.forAddress(new InetSocketAddress("127.0.0.1", PORTA)).addService(new DesceUmaGrpcService(salaService)).build().start();

        System.out.println("=================================");
        System.out.println("    SERVIDOR DESCE UMA ONLINE    ");
        System.out.println("=================================");
        System.out.println("Endereco: 127.0.0.1:" + PORTA);
        System.out.println("Aguardando jogadores...");

        // Registra uma ação de encerramento quando a JVM for finalizado normalmente //
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("Encerrando servidor...");
            servidor.shutdown();
            salaService.encerrar();
            servidor.shutdownNow();
        }));

        // evita encerrar o servidor antes de executar o encerramento do servidor //
        servidor.awaitTermination();
    }
}


