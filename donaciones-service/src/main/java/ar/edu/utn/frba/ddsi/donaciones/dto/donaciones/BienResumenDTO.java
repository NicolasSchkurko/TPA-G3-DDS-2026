package ar.edu.utn.frba.ddsi.donaciones.dto.donaciones;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.bienes.Bien;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.bienes.BienConEstado;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.bienes.BienPerecedero;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.bienes.CategoriaBien;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.bienes.SubcategoriaBien;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.bienes.UnidadDeMedida;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
public class BienResumenDTO {
  private String descripcion;
  private String subcategoria;
  private String categoria;

  // El peso del Bien: sin validación entraba -50 y arrastraba los conteos y scores.
  @NotNull(message = "El bien requiere una cantidad")
  @Positive(message = "La cantidad del bien debe ser positiva")
  private Integer cantidad;

  private String unidadDeMedida;
  private String urlFoto;

  // Si falta, toDomain() devuelve null y el null llega a la segmentación.
  @NotBlank(message = "El bien requiere su tipo (CON_ESTADO o PERECEDERO)")
  private String tipoBien;

  private Boolean usado;
  private LocalDate fechaVencimiento;

  // Variante "liviana" que arma una SubcategoriaBien transitoria al vuelo.
  public Bien toDomain() {
    String nombreCat = (categoria != null && !categoria.trim().isEmpty()) ? categoria : "General";
    String nombreSub = (subcategoria != null && !subcategoria.trim().isEmpty()) ? subcategoria : "General";
    CategoriaBien cat = new CategoriaBien(nombreCat);
    SubcategoriaBien subcatTransitoria = new SubcategoriaBien(nombreSub, cat);
    return toDomain(subcatTransitoria);
  }

  // Recibe la SubcategoriaBien ya resuelta (buscar-o-crear vía RepositorioDeSubcategoriasDeBienes) en vez de
  // construir CategoriaBien/SubcategoriaBien "al vuelo": eso rompía merge() por no estar cascadeadas (son
  // catálogo compartido, igual que Necesidad.subcategoria).
  public Bien toDomain(SubcategoriaBien subcat) {
    UnidadDeMedida um = null;
    if (unidadDeMedida != null) {
      um = switch (unidadDeMedida.toUpperCase()) {
        case "UNIDADES", "UNIDAD", "U" -> UnidadDeMedida.UNIDADES;
        case "KILOGRAMOS", "KILOS", "KG" -> UnidadDeMedida.KILOGRAMOS;
        case "LITROS", "LT" -> UnidadDeMedida.LITROS;
        default -> null;
      };
    }

    if (tipoBien == null) {
      throw new IllegalArgumentException("El tipo de bien es obligatorio");
    }
    return switch (tipoBien.toUpperCase()) {
      case "CON_ESTADO", "CONESTADO" -> new BienConEstado(descripcion, subcat, urlFoto, cantidad != null ? cantidad : 0, um, usado != null ? usado : false);
      case "PERECEDERO" -> new BienPerecedero(descripcion, subcat, urlFoto, cantidad != null ? cantidad : 0, um, fechaVencimiento != null ? fechaVencimiento : LocalDate.now().plusMonths(1));
      default -> throw new IllegalArgumentException("Tipo de bien desconocido: " + tipoBien);
    };
  }

  public static BienResumenDTO from(Bien bien) {
    if (bien == null) {
        return null;
    }
    BienResumenDTO dto = new BienResumenDTO();
    dto.setDescripcion(bien.getDescripcion());
    if (bien.getSubcategoria() != null) {
      dto.setSubcategoria(bien.getSubcategoria().getNombre());
      if (bien.getSubcategoria().getCategoria() != null) {
          dto.setCategoria(bien.getSubcategoria().getCategoria().getNombre());
      }
    }
    dto.setCantidad(bien.getPeso());
    if (bien.getUnidadUtilizada() != null) {
        dto.setUnidadDeMedida(bien.getUnidadUtilizada().name());
    }

    if (bien instanceof BienConEstado bce) {
      dto.setTipoBien("CON_ESTADO");
      dto.setUrlFoto(bce.getUrlFoto());
      dto.setUsado(bce.isUsado());
    } else if (bien instanceof BienPerecedero bp) {
      dto.setTipoBien("PERECEDERO");
      dto.setUrlFoto(bp.getUrlFoto());
      dto.setFechaVencimiento(bp.getFechaVencimiento());
    }
    return dto;
  }
}
