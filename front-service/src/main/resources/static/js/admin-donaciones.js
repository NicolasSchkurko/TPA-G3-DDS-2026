/** Pantalla "Administrar donaciones" (/admin/donaciones), en sus dos vistas. Vista por defecto: todas las
 * donaciones. */
(function () {
    'use strict';

    const PANELES = '.panel-bienes, .panel-propuestas';
    const filas = Array.from(document.querySelectorAll('.fila-donacion'));

    // Flecha que despliega el panel de la fila

    /** Abre o cierra el panel de una fila y deja la flecha y el aria-expanded en sintonía. */
    function alternar(fila, abrir) {
        const boton = fila.querySelector('.btn-desplegar');
        const panel = fila.querySelector(PANELES);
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
            // Actualizar / Eliminar viven dentro de la fila: si el click salió de ahí el usuario
            // quiso navegar o borrar, no desplegar.
            if (evento.target.closest('.col-acciones')) {
                return;
            }
            alternar(fila);
        });
    });

    // En la vista de matchmaking la gracia es ver las propuestas, así que si hay una sola donación
    // pendiente se abre sola y el admin no tiene que buscar la flecha.
    if (filas.length === 1 && filas[0].classList.contains('fila-pendiente')) {
        alternar(filas[0], true);
    }

    // Confirmaciones (el modal lo abre core/confirm.js)
    document.querySelectorAll('.form-eliminar').forEach(function (formulario) {
        formulario.dataset.confirm = '¿Seguro que querés eliminar esta donación? No se puede deshacer.';
        formulario.dataset.confirmTitle = 'Eliminar donación';
        formulario.dataset.confirmOk = 'Eliminar';
        formulario.dataset.confirmTone = 'danger';
    });

    // Asignar dispara la entrega a logística y descuenta la necesidad de la entidad: conviene
    // confirmar antes, porque desde el front no hay vuelta atrás.
    document.querySelectorAll('.form-asignar').forEach(function (formulario) {
        const boton = formulario.querySelector('.btn-asignar');
        const entidad = boton ? boton.getAttribute('data-entidad') : 'esta entidad';
        formulario.dataset.confirm = '¿Asignar la donación a ' + entidad + '? Queda lista para entregar y '
            + 'se le avisa a la entidad.';
        formulario.dataset.confirmTitle = 'Asignar donación';
        formulario.dataset.confirmOk = 'Asignar';
    });
})();
