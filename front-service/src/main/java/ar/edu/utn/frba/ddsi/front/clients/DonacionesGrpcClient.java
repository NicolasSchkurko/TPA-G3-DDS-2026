package ar.edu.utn.frba.ddsi.front.clients;

import ar.edu.utn.frba.ddsi.donaciones.grpc.v1.CambiarEstadoDonacionRequest;
import ar.edu.utn.frba.ddsi.donaciones.grpc.v1.DonacionesServiceGrpc;
import ar.edu.utn.frba.ddsi.front.services.FrontLiveUpdates;
import io.grpc.Grpc;
import io.grpc.InsecureChannelCredentials;
import io.grpc.ManagedChannel;
import io.grpc.TlsChannelCredentials;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Component
public class DonacionesGrpcClient {
    private final ManagedChannel channel;
    private final DonacionesServiceGrpc.DonacionesServiceBlockingStub stub;
    private final FrontLiveUpdates liveUpdates;

    public DonacionesGrpcClient(@Value("${servicio.donaciones.grpc.host:localhost}") String host,
                                @Value("${servicio.donaciones.grpc.port:9091}") int port,
                                @Value("${grpc.tls.ca-file}") String caFile,
                                @Value("${grpc.tls.client-cert-file}") String clientCertFile,
                                @Value("${grpc.tls.client-key-file}") String clientKeyFile,
                                @Value("${grpc.tls.enabled:true}") boolean tlsEnabled,
                                brave.Tracing tracing,
                                FrontLiveUpdates liveUpdates) throws IOException {
        // En tests/entornos sin certs se usa un canal plano; produccion mantiene mTLS.
        var credentials = tlsEnabled
                ? TlsChannelCredentials.newBuilder()
                        .trustManager(new File(caFile))
                        .keyManager(new File(clientCertFile), new File(clientKeyFile))
                        .build()
                : InsecureChannelCredentials.create();
        this.channel = Grpc.newChannelBuilderForAddress(host, port, credentials)
                .intercept(brave.grpc.GrpcTracing.create(tracing).newClientInterceptor())
                .build();
        this.stub = DonacionesServiceGrpc.newBlockingStub(channel);
        this.liveUpdates = liveUpdates;
    }

    public void cambiarEstadoDonacion(UUID id, String estado, String justificacion) {
        var request = CambiarEstadoDonacionRequest.newBuilder()
                .setIdDonacion(id.toString())
                .setNuevoEstado(estado == null ? "" : estado)
                .setJustificacion(justificacion == null ? "" : justificacion)
                .build();
        stub.withDeadlineAfter(5, TimeUnit.SECONDS).cambiarEstadoDonacion(request);
        liveUpdates.publish("donacion");
    }

    @PreDestroy
    public void cerrar() {
        channel.shutdown();
    }
}
