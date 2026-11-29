package ar.edu.utn.frba.ddsi.logisticas.config;

import io.grpc.Attributes;
import io.grpc.Grpc;
import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.Status;

import java.security.cert.Certificate;
import java.security.cert.CertificateParsingException;
import java.security.cert.X509Certificate;
import java.util.Collection;
import java.util.List;
import javax.net.ssl.SSLPeerUnverifiedException;
import javax.net.ssl.SSLSession;

/** Permite los RPC internos solo al certificado de servicio emitido para Front. */
public class FrontServiceIdentityInterceptor implements ServerInterceptor {
    private static final String FRONT_IDENTITY = "spiffe://ddsi.local/front-service";

    @Override
    public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(
            ServerCall<ReqT, RespT> call,
            Metadata headers,
            ServerCallHandler<ReqT, RespT> next) {
        Attributes attributes = call.getAttributes();
        SSLSession session = attributes.get(Grpc.TRANSPORT_ATTR_SSL_SESSION);
        if (session == null) {
            call.close(Status.UNAUTHENTICATED.withDescription("Se requiere TLS mutuo"), new Metadata());
            return new ServerCall.Listener<>() { };
        }

        try {
            Certificate[] peerCertificates = session.getPeerCertificates();
            if (peerCertificates.length == 0 || !(peerCertificates[0] instanceof X509Certificate certificate)
                    || !hasFrontIdentity(certificate)) {
                call.close(Status.PERMISSION_DENIED.withDescription("Servicio cliente no autorizado"),
                        new Metadata());
                return new ServerCall.Listener<>() { };
            }
        } catch (SSLPeerUnverifiedException | CertificateParsingException e) {
            call.close(Status.UNAUTHENTICATED.withDescription("No se pudo validar la identidad del cliente"),
                    new Metadata());
            return new ServerCall.Listener<>() { };
        }
        return next.startCall(call, headers);
    }

    private static boolean hasFrontIdentity(X509Certificate certificate) throws CertificateParsingException {
        Collection<List<?>> names = certificate.getSubjectAlternativeNames();
        if (names == null) {
            return false;
        }
        return names.stream().anyMatch(name -> name.size() > 1
                && Integer.valueOf(6).equals(name.get(0))
                && FRONT_IDENTITY.equals(name.get(1)));
    }
}
