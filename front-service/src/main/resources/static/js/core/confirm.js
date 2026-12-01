/* =========================================================
   DDSI · Confirmaciones en modal
   Reemplaza a window.confirm: cualquier <form data-confirm="...">
   abre el modal antes de enviarse. Opcionales:
   data-confirm-title, data-confirm-ok y data-confirm-tone="danger".
   ========================================================= */
(function () {
    "use strict";

    let dialog = null;
    let formularioPendiente = null;
    let botonPendiente = null;
    let confirmado = null;

    function crearDialog() {
        dialog = document.createElement("dialog");
        dialog.className = "confirm-dialog";
        dialog.setAttribute("aria-labelledby", "confirmDialogTitle");
        dialog.setAttribute("aria-describedby", "confirmDialogText");
        dialog.innerHTML =
            '<h2 id="confirmDialogTitle"></h2>' +
            '<p id="confirmDialogText"></p>' +
            '<div class="confirm-dialog-actions">' +
            '<button type="button" class="confirm-dialog-btn" data-confirm-cancel autofocus>Cancelar</button>' +
            '<button type="button" class="confirm-dialog-btn is-ok" data-confirm-accept></button>' +
            '</div>';
        document.body.appendChild(dialog);

        dialog.querySelector("[data-confirm-cancel]").addEventListener("click", function () {
            dialog.close();
        });
        dialog.querySelector("[data-confirm-accept]").addEventListener("click", function () {
            const formulario = formularioPendiente;
            const boton = botonPendiente;
            dialog.close();
            confirmado = formulario;
            formulario.requestSubmit(boton || undefined);
            confirmado = null;
        });
        // Click en el fondo: el target es el propio <dialog>, no su contenido.
        dialog.addEventListener("click", function (event) {
            if (event.target === dialog) dialog.close();
        });
    }

    function abrir(formulario, boton) {
        if (!dialog) crearDialog();
        formularioPendiente = formulario;
        botonPendiente = boton;
        dialog.querySelector("#confirmDialogTitle").textContent =
            formulario.dataset.confirmTitle || "Confirmar acción";
        dialog.querySelector("#confirmDialogText").textContent = formulario.dataset.confirm;
        const aceptar = dialog.querySelector("[data-confirm-accept]");
        aceptar.textContent = formulario.dataset.confirmOk || "Confirmar";
        aceptar.classList.toggle("is-danger", formulario.dataset.confirmTone === "danger");
        dialog.showModal();
    }

    // En captura, para frenar el envío antes que los demás listeners del formulario
    // (por ejemplo, los que deshabilitan el botón al enviar).
    document.addEventListener("submit", function (event) {
        const formulario = event.target;
        if (!formulario.matches("form[data-confirm]") || confirmado === formulario) return;
        event.preventDefault();
        event.stopImmediatePropagation();
        abrir(formulario, event.submitter);
    }, true);
})();
