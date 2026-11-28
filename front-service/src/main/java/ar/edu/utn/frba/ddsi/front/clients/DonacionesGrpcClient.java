package ar.edu.utn.frba.ddsi.front.clients;

import ar.edu.utn.frba.ddsi.donaciones.grpc.v1.CambiarEstadoDonacionRequest;
import ar.edu.utn.frba.ddsi.donaciones.grpc.v1.DonacionesServiceGrpc;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Component
public class DonacionesGrpcClient {
    private final ManagedChannel channel;
    private final DonacionesServiceGrpc.DonacionesServiceBlockingStub stub;

    public DonacionesGrpcClient(@Value("${servicio.donaciones.grpc.host:localhost}") String host,
                                @Value("${servicio.donaciones.grpc.port:9091}") int port) {
        this.channel = ManagedChannelBuilder.forAddress(host, port).usePlaintext().build();
        this.stub = DonacionesServiceGrpc.newBlockingStub(channel);
    }

    public void cambiarEstadoDonacion(UUID id, String estado, String justificacion) {
        var request = CambiarEstadoDonacionRequest.newBuilder()
                .setIdDonacion(id.toString())
                .setNuevoEstado(estado == null ? "" : estado)
                .setJustificacion(justificacion == null ? "" : justificacion)
                .build();
        stub.withDeadlineAfter(5, TimeUnit.SECONDS).cambiarEstadoDonacion(request);
    }

    @PreDestroy
    public void cerrar() {
        channel.shutdown();
    }
}
