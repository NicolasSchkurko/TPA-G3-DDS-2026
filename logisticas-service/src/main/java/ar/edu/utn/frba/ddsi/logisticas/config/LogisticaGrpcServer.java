package ar.edu.utn.frba.ddsi.logisticas.config;

import ar.edu.utn.frba.ddsi.logistica.grpc.v1.ActualizarEstadoEntregaRequest;
import ar.edu.utn.frba.ddsi.logistica.grpc.v1.ActualizarEstadoEntregaResponse;
import ar.edu.utn.frba.ddsi.logistica.grpc.v1.LogisticaServiceGrpc;
import ar.edu.utn.frba.ddsi.logisticas.dto.entrega.ActualizacionEntregaDTO;
import ar.edu.utn.frba.ddsi.logisticas.exceptions.RecursoNoEncontradoException;
import ar.edu.utn.frba.ddsi.logisticas.services.EntregaService;
import io.grpc.Grpc;
import io.grpc.InsecureServerCredentials;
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
public class LogisticaGrpcServer {
    private static final Logger log = LoggerFactory.getLogger(LogisticaGrpcServer.class);
    private final Server server;

    public LogisticaGrpcServer(EntregaService entregaService,
                               brave.Tracing tracing,
                               @Value("${grpc.server.port:9090}") int port,
                               @Value("${grpc.security:mtls}") String seguridad,
                               @Value("${grpc.tls.ca-file}") String caFile,
                               @Value("${grpc.tls.server-cert-file}") String serverCertFile,
                               @Value("${grpc.tls.server-key-file}") String serverKeyFile) throws IOException {
        boolean plaintext = "plain".equalsIgnoreCase(seguridad == null ? "" : seguridad.trim());
        ServerCredentials credentials = plaintext
                ? InsecureServerCredentials.create()
                : TlsServerCredentials.newBuilder()
                        .keyManager(new File(serverCertFile), new File(serverKeyFile))
                        .trustManager(new File(caFile))
                        .clientAuth(TlsServerCredentials.ClientAuth.REQUIRE)
                        .build();
        var builder = Grpc.newServerBuilderForPort(port, credentials)
                .intercept(brave.grpc.GrpcTracing.create(tracing).newServerInterceptor())
                .addService(new LogisticaServiceGrpc.LogisticaServiceImplBase() {
                    @Override
                    public void actualizarEstadoEntrega(ActualizarEstadoEntregaRequest request,
                            StreamObserver<ActualizarEstadoEntregaResponse> observer) {
                        try {
                            UUID id = UUID.fromString(request.getIdDonacion());
                            ActualizacionEntregaDTO actualizacion = new ActualizacionEntregaDTO();
                            actualizacion.setEstado(request.getEstado());
                            actualizacion.setFotoUrl(request.getFotoUrl().isBlank() ? null : request.getFotoUrl());
                            actualizacion.setJustificacion(request.getJustificacion().isBlank()
                                    ? null : request.getJustificacion());
                            entregaService.actualizarEstado(id, actualizacion);
                            observer.onNext(ActualizarEstadoEntregaResponse.newBuilder()
                                    .setMensaje("Estado de la entrega actualizado correctamente a: " + request.getEstado())
                                    .build());
                            observer.onCompleted();
                        } catch (IllegalArgumentException e) {
                            observer.onError(Status.INVALID_ARGUMENT.withDescription(e.getMessage())
                                    .withCause(e).asRuntimeException());
                        } catch (RecursoNoEncontradoException e) {
                            observer.onError(Status.NOT_FOUND.withDescription(e.getMessage())
                                    .withCause(e).asRuntimeException());
                        } catch (IllegalStateException e) {
                            observer.onError(Status.FAILED_PRECONDITION.withDescription(e.getMessage())
                                    .withCause(e).asRuntimeException());
                        } catch (Exception e) {
                            log.error("Error gRPC actualizando entrega {}", request.getIdDonacion(), e);
                            observer.onError(Status.INTERNAL.withDescription("No se pudo actualizar la entrega")
                                    .withCause(e).asRuntimeException());
                        }
                    }
                });
        if (!plaintext) {
            // La identidad por certificado de Front solo tiene sentido con mTLS;
            // en modo plain la autorización queda a cargo de la red privada (ACL).
            builder = builder.intercept(new FrontServiceIdentityInterceptor());
        }
        this.server = builder.build();
        this.server.start();
        log.info("Servidor gRPC de logística escuchando en el puerto {} (seguridad={})", port,
                plaintext ? "plain" : "mtls");
    }

    @PreDestroy
    public void detener() {
        if (server != null) {
            server.shutdown();
        }
    }
}
