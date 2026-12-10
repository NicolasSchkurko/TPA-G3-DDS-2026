package ar.edu.utn.frba.ddsi.front.clients;

import ar.edu.utn.frba.ddsi.logistica.grpc.v1.ActualizarEstadoEntregaRequest;
import ar.edu.utn.frba.ddsi.logistica.grpc.v1.LogisticaServiceGrpc;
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
public class LogisticaGrpcClient {
    private final ManagedChannel channel;
    private final LogisticaServiceGrpc.LogisticaServiceBlockingStub stub;

    public LogisticaGrpcClient(@Value("${servicio.logisticas.grpc.host:localhost}") String host,
                               @Value("${servicio.logisticas.grpc.port:9090}") int port,
                               @Value("${grpc.tls.ca-file}") String caFile,
                               @Value("${grpc.tls.client-cert-file}") String clientCertFile,
                               @Value("${grpc.tls.client-key-file}") String clientKeyFile,
                               @Value("${grpc.tls.enabled:true}") boolean tlsEnabled,
                               brave.Tracing tracing) throws IOException {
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
        this.stub = LogisticaServiceGrpc.newBlockingStub(channel);
    }

    public String actualizarEstadoEntrega(UUID idDonacion, String estado,
                                          String fotoUrl, String justificacion) {
        var request = ActualizarEstadoEntregaRequest.newBuilder()
                .setIdDonacion(idDonacion.toString())
                .setEstado(estado == null ? "" : estado)
                .setFotoUrl(fotoUrl == null ? "" : fotoUrl)
                .setJustificacion(justificacion == null ? "" : justificacion)
                .build();
        return stub.withDeadlineAfter(5, TimeUnit.SECONDS)
                .actualizarEstadoEntrega(request).getMensaje();
    }

    @PreDestroy
    public void cerrar() {
        channel.shutdown();
    }
}
