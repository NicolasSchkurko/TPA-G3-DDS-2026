package ar.edu.utn.frba.ddsi.donaciones.config;

import ar.edu.utn.frba.ddsi.donaciones.services.DonacionService;
import jakarta.persistence.EntityNotFoundException;
import ar.edu.utn.frba.ddsi.donaciones.grpc.v1.CambiarEstadoDonacionRequest;
import ar.edu.utn.frba.ddsi.donaciones.grpc.v1.CambiarEstadoDonacionResponse;
import ar.edu.utn.frba.ddsi.donaciones.grpc.v1.DonacionesServiceGrpc;
import io.grpc.Grpc;
import io.grpc.Server;
import io.grpc.ServerCredentials;
import io.grpc.Status;
import io.grpc.TlsServerCredentials;
import io.grpc.stub.StreamObserver;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.File;
import java.util.UUID;

@Component
public class DonacionesGrpcServer {
    private static final Logger log = LoggerFactory.getLogger(DonacionesGrpcServer.class);
    private final Server server;

    public DonacionesGrpcServer(DonacionService donacionService,
                                brave.Tracing tracing,
                                @Value("${grpc.server.port:9091}") int port,
                                @Value("${grpc.tls.ca-file}") String caFile,
                                @Value("${grpc.tls.server-cert-file}") String serverCertFile,
                                @Value("${grpc.tls.server-key-file}") String serverKeyFile) throws IOException {
        ServerCredentials credentials = TlsServerCredentials.newBuilder()
                .keyManager(new File(serverCertFile), new File(serverKeyFile))
                .trustManager(new File(caFile))
                .clientAuth(TlsServerCredentials.ClientAuth.REQUIRE)
                .build();
        this.server = Grpc.newServerBuilderForPort(port, credentials)
                .intercept(brave.grpc.GrpcTracing.create(tracing).newServerInterceptor())
                .addService(new DonacionesServiceGrpc.DonacionesServiceImplBase() {
                    @Override
                    public void cambiarEstadoDonacion(CambiarEstadoDonacionRequest request,
                            StreamObserver<CambiarEstadoDonacionResponse> observer) {
                        try {
                            UUID id = UUID.fromString(request.getIdDonacion());
                            var donacion = donacionService.cambiarEstado(id,
                                    request.getNuevoEstado(), blankToNull(request.getJustificacion()));
                            observer.onNext(CambiarEstadoDonacionResponse.newBuilder()
                                    .setMensaje("Estado de la donación actualizado correctamente.")
                                    .setEstado(donacion.getEstado())
                                    .build());
                            observer.onCompleted();
                        } catch (IllegalArgumentException e) {
                            observer.onError(Status.INVALID_ARGUMENT.withDescription(e.getMessage())
                                    .withCause(e).asRuntimeException());
                        } catch (EntityNotFoundException e) {
                            observer.onError(Status.NOT_FOUND.withDescription(e.getMessage())
                                    .withCause(e).asRuntimeException());
                        } catch (Exception e) {
                            log.error("Error gRPC actualizando donación {}", request.getIdDonacion(), e);
                            observer.onError(Status.INTERNAL.withDescription("No se pudo actualizar la donación")
                                    .withCause(e).asRuntimeException());
                        }
                    }
                })
                .intercept(new FrontServiceIdentityInterceptor())
                .build();
        this.server.start();
        log.info("Servidor gRPC de donaciones escuchando en el puerto {}", port);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    @PreDestroy
    public void detener() {
        if (server != null) {
            server.shutdown();
        }
    }
}
