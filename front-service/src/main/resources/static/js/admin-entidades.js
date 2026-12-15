/** Pantalla "Administrar entidades" (/admin/entidades). Buscador incremental: filtra las filas ya
 * renderizadas a medida que se escribe, sin recargar la página ni esperar un click. */
(function () {
    'use strict';

    const filas = Array.from(document.querySelectorAll('.fila-entidad'));

    // Flecha que despliega las necesidades

    /** Abre o cierra el panel de una fila y deja la flecha y el aria-expanded en sintonía. */
    function alternar(fila, abrir) {
        const boton = fila.querySelector('.btn-desplegar');
        const panel = fila.querySelector('.panel-necesidades');
        if (!boton || !panel) {
            return;
        }

        const expandido = abrir !== undefined ? abrir : panel.hidden;
        panel.hidden = !expandido;
        boton.setAttribute('aria-expanded', String(expandido));
        fila.classList.toggle('fila-desplegada', expandido);

        const icono = boton.querySelector('i');
        if (icono) {
            icono.classList.toggle('bi-chevron-right', !expandido);
            icono.classList.toggle('bi-chevron-down', expandido);
        }
    }

    filas.forEach(function (fila) {
        const principal = fila.querySelector('.fila-principal');
        if (!principal) {
            return;
        }

        principal.addEventListener('click', function (evento) {
            // Actualizar / Eliminar están dentro de la fila: si el click salió de ahí no se
            // despliega nada, porque el usuario quiso navegar o borrar.
            if (evento.target.closest('.col-acciones')) {
                return;
            }
            alternar(fila);
        });
    });

    // Confirmación de borrado (el modal lo abre core/confirm.js)
    document.querySelectorAll('.form-eliminar').forEach(function (formulario) {
        const fila = formulario.closest('.fila-entidad');
        const nombre = fila ? fila.getAttribute('data-nombre') : 'esta entidad';
        formulario.dataset.confirm = '¿Seguro que querés eliminar a ' + nombre + '? Esta acción da de baja a la entidad.';
        formulario.dataset.confirmTitle = 'Eliminar entidad';
        formulario.dataset.confirmOk = 'Eliminar';
        formulario.dataset.confirmTone = 'danger';
    });
})();
