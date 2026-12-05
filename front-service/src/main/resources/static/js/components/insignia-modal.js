/* =========================================================
   DDSI · Detalle de insignia
   Abre un modal con la foto, el nombre y la descripción de la
   insignia tocada. Se usa en mi perfil, el perfil público y la
   página del donante.
   ========================================================= */
(function () {
    "use strict";

    const triggers = Array.from(document.querySelectorAll("[data-insignia-nombre]"));
    if (triggers.length === 0) return;

    const dialog = document.createElement("dialog");
    dialog.className = "insignia-dialog";
    dialog.setAttribute("aria-labelledby", "insigniaDialogTitle");
    dialog.innerHTML =
        '<div class="insignia-dialog-card">' +
        '  <button type="button" class="insignia-dialog-close" aria-label="Cerrar">&times;</button>' +
        '  <div class="insignia-dialog-media">' +
        '    <img alt="" hidden>' +
        '    <i class="bi bi-award" aria-hidden="true" hidden></i>' +
        '  </div>' +
        '  <h2 id="insigniaDialogTitle">Insignia</h2>' +
        '  <p class="insignia-dialog-desc" hidden></p>' +
        '</div>';
    document.body.appendChild(dialog);

    const imagen = dialog.querySelector("img");
    const icono = dialog.querySelector("i");
    const titulo = dialog.querySelector("h2");
    const descripcion = dialog.querySelector(".insignia-dialog-desc");

    function abrir(trigger) {
        const nombre = trigger.getAttribute("data-insignia-nombre") || "Insignia";
        const detalle = trigger.getAttribute("data-insignia-descripcion") || "";
        const url = trigger.getAttribute("data-insignia-imagen") || "";

        titulo.textContent = nombre;
        descripcion.textContent = detalle;
        descripcion.hidden = detalle === "";

        if (url) {
            imagen.src = url;
            imagen.alt = nombre;
            imagen.hidden = false;
            icono.hidden = true;
        } else {
            imagen.removeAttribute("src");
            imagen.hidden = true;
            icono.hidden = false;
        }

        if (typeof dialog.showModal === "function") {
            dialog.showModal();
        } else {
            dialog.setAttribute("open", "");
        }
    }

    triggers.forEach(function (trigger) {
        trigger.addEventListener("click", function () {
            abrir(trigger);
        });
    });

    dialog.querySelector(".insignia-dialog-close").addEventListener("click", function () {
        dialog.close();
    });

    // Cerrar tocando el fondo (el clic cae sobre el propio <dialog>, no sobre la card).
    dialog.addEventListener("click", function (evento) {
        if (evento.target === dialog) {
            dialog.close();
        }
    });
})();
