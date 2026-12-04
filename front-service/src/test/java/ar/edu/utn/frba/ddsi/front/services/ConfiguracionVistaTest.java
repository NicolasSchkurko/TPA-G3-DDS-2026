package ar.edu.utn.frba.ddsi.front.services;

import static org.assertj.core.api.Assertions.assertThat;

import ar.edu.utn.frba.ddsi.front.clients.ConfiguracionApiClient;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("ConfiguracionVista: cron y ms en formato humano")
class ConfiguracionVistaTest {

    private static ConfiguracionApiClient.ItemConfig item(String clave, String valor, String tipo) {
        return new ConfiguracionApiClient.ItemConfig(clave, valor, valor, "desc", tipo, null, true);
    }

    @Test
    @DisplayName("Un cron diario se muestra como hora y se recompone igual")
    void cronDiario() {
        ConfiguracionVista.Item vista = ConfiguracionVista.desde(item("x.cron", "0 30 3 * * ?", "cron"));

        assertThat(vista.cronModo()).isEqualTo("diario");
        assertThat(vista.cronHora()).isEqualTo("03:30");

        Map<String, String> valores = ConfiguracionVista.aplicar(Map.of(
                "x.cron", "0 30 3 * * ?",
                "cfg-modo-x.cron", "diario",
                "cfg-hora-x.cron", "03:30"));
        assertThat(valores.get("x.cron")).isEqualTo("0 30 3 * * ?");
        assertThat(valores).doesNotContainKeys("cfg-modo-x.cron", "cfg-hora-x.cron");
    }

    @Test
    @DisplayName("Un cron mensual conserva el dia del mes")
    void cronMensual() {
        ConfiguracionVista.Item vista = ConfiguracionVista.desde(item("y.cron", "0 5 0 1 * ?", "cron"));

        assertThat(vista.cronModo()).isEqualTo("mensual");
        assertThat(vista.cronHora()).isEqualTo("00:05");
        assertThat(vista.cronDia()).isEqualTo("1");

        Map<String, String> valores = ConfiguracionVista.aplicar(Map.of(
                "y.cron", "0 5 0 1 * ?",
                "cfg-modo-y.cron", "mensual",
                "cfg-hora-y.cron", "00:05",
                "cfg-dia-y.cron", "1"));
        assertThat(valores.get("y.cron")).isEqualTo("0 5 0 1 * ?");
    }

    @Test
    @DisplayName("Un cron no soportado por el editor simple cae en avanzado y se respeta")
    void cronAvanzado() {
        String raro = "0 0 18,0,2,4,6,8 * * *";
        ConfiguracionVista.Item vista = ConfiguracionVista.desde(item("z.cron", raro, "cron"));

        assertThat(vista.cronModo()).isEqualTo("avanzado");

        Map<String, String> valores = ConfiguracionVista.aplicar(Map.of(
                "z.cron", raro,
                "cfg-modo-z.cron", "avanzado"));
        assertThat(valores.get("z.cron")).isEqualTo(raro);
    }

    @Test
    @DisplayName("Un cron de cada N horas se muestra y recompone en ese modo")
    void cronCadaHoras() {
        ConfiguracionVista.Item vista =
                ConfiguracionVista.desde(item("w.cron", "0 0 */2 * * ?", "cron"));

        assertThat(vista.cronModo()).isEqualTo("cada-n-horas");
        assertThat(vista.cronCadaHoras()).isEqualTo("2");

        Map<String, String> valores = ConfiguracionVista.aplicar(Map.of(
                "w.cron", "0 0 */2 * * ?",
                "cfg-modo-w.cron", "cada-n-horas",
                "cfg-horas-w.cron", "3"));
        assertThat(valores.get("w.cron")).isEqualTo("0 0 */3 * * ?");
    }

    @Test
    @DisplayName("Un intervalo en ms se muestra en minutos cuando es multiplo")
    void intervaloEnMinutos() {
        ConfiguracionVista.Item vista =
                ConfiguracionVista.desde(item("a.intervalo-ms", "300000", "entero"));

        assertThat(vista.msValor()).isEqualTo("5");
        assertThat(vista.msUnidad()).isEqualTo("minutos");

        Map<String, String> valores = ConfiguracionVista.aplicar(Map.of(
                "cfg-base-a.intervalo-ms", "5",
                "cfg-unidad-a.intervalo-ms", "minutos"));
        assertThat(valores.get("a.intervalo-ms")).isEqualTo("300000");
    }

    @Test
    @DisplayName("Un intervalo chico se muestra en segundos")
    void intervaloEnSegundos() {
        ConfiguracionVista.Item vista =
                ConfiguracionVista.desde(item("b.intervalo-ms", "2000", "entero"));

        assertThat(vista.msValor()).isEqualTo("2");
        assertThat(vista.msUnidad()).isEqualTo("segundos");

        Map<String, String> valores = ConfiguracionVista.aplicar(Map.of(
                "cfg-base-b.intervalo-ms", "2",
                "cfg-unidad-b.intervalo-ms", "segundos"));
        assertThat(valores.get("b.intervalo-ms")).isEqualTo("2000");
    }

    @Test
    @DisplayName("El CSRF y los campos auxiliares no viajan al backend")
    void filtraCamposAuxiliares() {
        Map<String, String> valores = ConfiguracionVista.aplicar(Map.of(
                "clave", "valor",
                "_csrf", "token"));

        assertThat(valores).containsExactly(Map.entry("clave", "valor"));
        assertThat(valores.keySet()).noneMatch(k -> k.startsWith("_"));
    }
}
