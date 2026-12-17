package ar.edu.utn.frba.ddsi.donaciones.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Migración única del esquema anterior: el contacto del Administrador vivía en la columna
 * {@code administrador.medio_de_contacto_id}. Ahora los contactos viven únicamente en la
 * {@code Humana} del administrador ({@code persona.medios_de_contacto_id}), como cualquier
 * {@code Persona}. Copia el contacto existente a esa colección (como predeterminado), limpia la
 * columna vieja y la elimina.
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE - 1)
public class MigracionContactoAdminInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(MigracionContactoAdminInitializer.class);
    private static final String COLUMNA_VIEJA = "medio_de_contacto_id";

    private final DataSource dataSource;

    public MigracionContactoAdminInitializer(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void run(ApplicationArguments args) {
        try (Connection connection = dataSource.getConnection()) {
            migrar(connection);
        } catch (SQLException e) {
            // No bloqueamos el arranque: si falla, la columna vieja queda intacta para reintentar.
            log.error("No se pudo migrar el contacto de administradores a su Humana: {}", e.getMessage());
        }
    }

    void migrar(Connection connection) throws SQLException {
        if (!tieneColumnaVieja(connection)) {
            return;
        }

        List<Object[]> pendientes = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT id, humano_id, " + COLUMNA_VIEJA + " FROM administrador WHERE " + COLUMNA_VIEJA + " IS NOT NULL");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Object id = rs.getObject("id");
                Object humanoId = rs.getObject("humano_id");
                Object contactoId = rs.getObject(COLUMNA_VIEJA);
                if (id != null && humanoId != null && contactoId != null) {
                    pendientes.add(new Object[]{id, humanoId, contactoId});
                }
            }
        }

        boolean todoOk = true;
        for (Object[] fila : pendientes) {
            try {
                migrarFila(connection, fila[0], fila[1], fila[2]);
            } catch (SQLException e) {
                todoOk = false;
                log.warn("No se pudo migrar el contacto del administrador {}: {}", fila[0], e.getMessage());
            }
        }

        if (todoOk) {
            eliminarColumnaVieja(connection);
        } else {
            log.warn("La migración de contactos de administradores quedó incompleta; se conserva la columna {}",
                    COLUMNA_VIEJA);
        }
    }

    private void migrarFila(Connection connection, Object adminId, Object humanoId, Object contactoId)
            throws SQLException {
        Object mediosId = leerMediosDeHumana(connection, humanoId);
        if (mediosId == null) {
            throw new SQLException("La Humana " + humanoId + " no tiene MediosDeContacto");
        }

        try (PreparedStatement ps = connection.prepareStatement(
                "UPDATE medio_de_contacto SET medios_de_contacto_id = ? WHERE id = ?")) {
            ps.setObject(1, mediosId);
            ps.setObject(2, contactoId);
            if (ps.executeUpdate() == 0) {
                throw new SQLException("No existe el medio de contacto " + contactoId);
            }
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "UPDATE medios_de_contacto SET medio_predeterminado_id = ? WHERE id = ?")) {
            ps.setObject(1, contactoId);
            ps.setObject(2, mediosId);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = connection.prepareStatement(
                "UPDATE administrador SET " + COLUMNA_VIEJA + " = NULL WHERE id = ?")) {
            ps.setObject(1, adminId);
            ps.executeUpdate();
        }
        log.info("Contacto del administrador {} migrado a su Humana", adminId);
    }

    private Object leerMediosDeHumana(Connection connection, Object humanoId) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT medios_de_contacto_id FROM persona WHERE id = ?")) {
            ps.setObject(1, humanoId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getObject(1) : null;
            }
        }
    }

    private boolean tieneColumnaVieja(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT * FROM administrador WHERE 1=0")) {
            ResultSetMetaData meta = rs.getMetaData();
            for (int i = 1; i <= meta.getColumnCount(); i++) {
                if (COLUMNA_VIEJA.equalsIgnoreCase(meta.getColumnName(i))) {
                    return true;
                }
            }
            return false;
        }
    }

    private void eliminarColumnaVieja(Connection connection) throws SQLException {
        String tabla = nombreTablaAdministrador(connection);
        for (String fk : foreignKeysDeColumna(connection, tabla)) {
            try {
                ejecutar(connection, "ALTER TABLE " + tabla + " DROP FOREIGN KEY " + fk);
            } catch (SQLException mysqlStyleError) {
                try {
                    ejecutar(connection, "ALTER TABLE " + tabla + " DROP CONSTRAINT " + fk);
                } catch (SQLException e) {
                    log.warn("No se pudo eliminar la FK {} de {}.{}: {}", fk, tabla, COLUMNA_VIEJA, e.getMessage());
                    return;
                }
            }
        }
        try {
            ejecutar(connection, "ALTER TABLE " + tabla + " DROP COLUMN " + COLUMNA_VIEJA);
            log.info("Columna {}.{} eliminada", tabla, COLUMNA_VIEJA);
        } catch (SQLException e) {
            log.warn("No se pudo eliminar la columna {}.{}: {}", tabla, COLUMNA_VIEJA, e.getMessage());
        }
    }

    private void ejecutar(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private String nombreTablaAdministrador(Connection connection) throws SQLException {
        DatabaseMetaData meta = connection.getMetaData();
        try (ResultSet rs = meta.getTables(connection.getCatalog(), connection.getSchema(), "%",
                new String[]{"TABLE"})) {
            while (rs.next()) {
                String tableName = rs.getString("TABLE_NAME");
                if ("administrador".equalsIgnoreCase(tableName)) {
                    return tableName;
                }
            }
        }
        return "administrador";
    }

    private List<String> foreignKeysDeColumna(Connection connection, String tabla) throws SQLException {
        List<String> fks = new ArrayList<>();
        DatabaseMetaData meta = connection.getMetaData();
        try (ResultSet rs = meta.getImportedKeys(connection.getCatalog(), connection.getSchema(), tabla)) {
            while (rs.next()) {
                if (COLUMNA_VIEJA.equalsIgnoreCase(rs.getString("FKCOLUMN_NAME"))) {
                    String fkName = rs.getString("FK_NAME");
                    if (fkName != null && !fks.contains(fkName)) {
                        fks.add(fkName);
                    }
                }
            }
        }
        return fks;
    }
}
