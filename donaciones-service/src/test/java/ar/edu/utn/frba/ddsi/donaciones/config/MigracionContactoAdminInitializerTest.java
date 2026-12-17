package ar.edu.utn.frba.ddsi.donaciones.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("MigracionContactoAdminInitializer")
class MigracionContactoAdminInitializerTest {

    private static DataSource h2() {
        DriverManagerDataSource ds = new DriverManagerDataSource(
                "jdbc:h2:mem:migracion_admin;MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        ds.setDriverClassName("org.h2.Driver");
        return ds;
    }

    private static void ejecutar(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    @Test
    @DisplayName("Mueve el contacto viejo a la Humana, lo marca predeterminado y elimina la columna")
    void migraContactoYGeneraIdempotencia() throws SQLException {
        DataSource ds = h2();
        UUID adminId = UUID.randomUUID();
        UUID humanoId = UUID.randomUUID();
        UUID mediosId = UUID.randomUUID();
        UUID contactoViejoId = UUID.randomUUID();
        UUID mailCuentaId = UUID.randomUUID();

        try (Connection connection = ds.getConnection()) {
            ejecutar(connection, """
                CREATE TABLE medios_de_contacto (
                    id UUID PRIMARY KEY,
                    medio_predeterminado_id UUID
                )""");
            ejecutar(connection, """
                CREATE TABLE medio_de_contacto (
                    id UUID PRIMARY KEY,
                    medios_de_contacto_id UUID
                )""");
            ejecutar(connection, """
                CREATE TABLE persona (
                    id UUID PRIMARY KEY,
                    medios_de_contacto_id UUID
                )""");
            ejecutar(connection, """
                CREATE TABLE administrador (
                    id UUID PRIMARY KEY,
                    humano_id UUID,
                    medio_de_contacto_id UUID,
                    CONSTRAINT uk_admin_medio UNIQUE (medio_de_contacto_id),
                    CONSTRAINT fk_admin_medio FOREIGN KEY (medio_de_contacto_id)
                        REFERENCES medio_de_contacto (id)
                )""");

            try (PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO medios_de_contacto (id, medio_predeterminado_id) VALUES (?, ?)")) {
                ps.setObject(1, mediosId);
                ps.setObject(2, mailCuentaId);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO medio_de_contacto (id, medios_de_contacto_id) VALUES (?, ?)")) {
                ps.setObject(1, mailCuentaId);
                ps.setObject(2, mediosId);
                ps.executeUpdate();
                ps.setObject(1, contactoViejoId);
                ps.setObject(2, null);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO persona (id, medios_de_contacto_id) VALUES (?, ?)")) {
                ps.setObject(1, humanoId);
                ps.setObject(2, mediosId);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO administrador (id, humano_id, medio_de_contacto_id) VALUES (?, ?, ?)")) {
                ps.setObject(1, adminId);
                ps.setObject(2, humanoId);
                ps.setObject(3, contactoViejoId);
                ps.executeUpdate();
            }

            MigracionContactoAdminInitializer migracion = new MigracionContactoAdminInitializer(ds);
            migracion.migrar(connection);

            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT medios_de_contacto_id FROM medio_de_contacto WHERE id = ?")) {
                ps.setObject(1, contactoViejoId);
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    assertEquals(mediosId, rs.getObject(1));
                }
            }
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT medio_predeterminado_id FROM medios_de_contacto WHERE id = ?")) {
                ps.setObject(1, mediosId);
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    assertEquals(contactoViejoId, rs.getObject(1));
                }
            }
            assertFalse(tieneColumna(connection, "administrador", "medio_de_contacto_id"));

            // Segunda corrida: ya no hay columna vieja, no hace nada.
            migracion.migrar(connection);
        }
    }

    private static boolean tieneColumna(Connection connection, String tabla, String columna) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT * FROM " + tabla + " WHERE 1=0")) {
            ResultSetMetaData meta = rs.getMetaData();
            for (int i = 1; i <= meta.getColumnCount(); i++) {
                if (columna.equalsIgnoreCase(meta.getColumnName(i))) {
                    return true;
                }
            }
            return false;
        }
    }
}
