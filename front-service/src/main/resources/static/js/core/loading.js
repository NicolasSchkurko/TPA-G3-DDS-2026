/* =========================================================
   DDSI · Indicadores de carga y de problemas de conexión
   A) Barra arriba de la pantalla mientras se pide la página siguiente.
   B) El botón que se tocó pasa a "Guardando…" y no deja enviar dos veces.
   C) Acciones largas (data-loading-modal en el <form>): modal "Cargando".
   D) "Está tardando más de lo normal", banner de sin conexión.

   Todo aparece recién después de 300 ms para no parpadear cuando la página
   carga rápido. El texto del botón se puede fijar con data-loading-text (en el
   botón) o data-submit-lock (en el formulario).
   ========================================================= */
(function () {
    "use strict";

    const DEMORA_MS = 300;
    const LENTO_MS = 8000;

    let barra = null;
    let modal = null;
    let avisoLento = null;
    let bannerConexion = null;
    let temporizadorBarra = null;
    let temporizadorLento = null;
    let reintentar = null;
    const botonesOcupados = [];

    function crear(html, clase) {
        const nodo = document.createElement("div");
        nodo.className = clase;
        nodo.innerHTML = html;
        document.body.appendChild(nodo);
        return nodo;
    }

    /* ---------- A) Barra de progreso ---------- */

    function iniciarCarga(opciones) {
        opciones = opciones || {};
        if (temporizadorBarra) return;
        reintentar = opciones.reintentar || null;
        temporizadorBarra = window.setTimeout(function () {
            if (!barra) {
                barra = crear('<div class="dt-progress-fill"></div>', "dt-progress");
                barra.setAttribute("role", "progressbar");
                barra.setAttribute("aria-label", "Cargando");
            }
            barra.classList.remove("is-loading");
            void barra.offsetWidth; // reinicia la animación
            barra.classList.add("is-loading");
            if (opciones.modal) mostrarModal(opciones.modal, opciones.detalle);
        }, DEMORA_MS);
        temporizadorLento = window.setTimeout(mostrarAvisoLento, LENTO_MS);
    }

    function detenerCarga() {
        window.clearTimeout(temporizadorBarra);
        window.clearTimeout(temporizadorLento);
        temporizadorBarra = null;
        temporizadorLento = null;
        reintentar = null;
        if (barra) barra.classList.remove("is-loading");
        ocultarModal();
        ocultarAvisoLento();
    }

    /* ---------- C) Modal para acciones largas ---------- */

    function mostrarModal(titulo, detalle) {
        if (!modal) {
            modal = crear(
                '<div class="dt-loading-card" role="status" aria-live="polite">' +
                '<span class="dt-loading-spinner" aria-hidden="true"></span>' +
                '<p class="dt-loading-title"></p>' +
                '<p class="dt-loading-detail"></p>' +
                "</div>", "dt-loading-modal");
        }
        modal.querySelector(".dt-loading-title").textContent = titulo;
        modal.querySelector(".dt-loading-detail").textContent =
            detalle || "Esto puede tardar unos segundos. No cierres ni recargues esta página.";
        modal.classList.add("is-open");
        document.body.classList.add("dt-loading-open");
    }

    function ocultarModal() {
        if (!modal) return;
        modal.classList.remove("is-open");
        document.body.classList.remove("dt-loading-open");
    }

    /* ---------- D) Está tardando más de lo normal ---------- */

    function mostrarAvisoLento() {
        const texto = "Está tardando más de lo normal. Puede ser tu conexión o que un servicio esté lento.";
        // Con el modal abierto, el aviso va adentro del modal.
        if (modal && modal.classList.contains("is-open")) {
            modal.querySelector(".dt-loading-detail").textContent =
                texto + " Seguí esperando: si falla, te vamos a avisar.";
            return;
        }
        if (!avisoLento) {
            avisoLento = crear(
                '<div class="dt-slow-text"><strong>Está tardando más de lo normal</strong>' +
                "<span>Puede ser tu conexión o que un servicio esté lento.</span></div>" +
                '<div class="dt-slow-actions">' +
                '<button type="button" class="btn btn-secondary btn-sm" data-slow-wait>Seguir esperando</button>' +
                '<button type="button" class="btn btn-primary btn-sm" data-slow-retry>Reintentar</button>' +
                "</div>", "dt-slow");
            avisoLento.setAttribute("role", "status");
            avisoLento.addEventListener("click", function (event) {
                if (event.target.closest("[data-slow-wait]")) ocultarAvisoLento();
                if (event.target.closest("[data-slow-retry]") && reintentar) {
                    const destino = reintentar;
                    detenerCarga();
                    window.location.href = destino;
                }
            });
        }
        // Reintentar solo tiene sentido al abrir una página: un formulario no se reenvía solo.
        avisoLento.querySelector("[data-slow-retry]").hidden = !reintentar;
        avisoLento.classList.add("is-open");
    }

    function ocultarAvisoLento() {
        if (avisoLento) avisoLento.classList.remove("is-open");
    }

    /* ---------- D) Sin conexión ---------- */

    function mostrarSinConexion() {
        if (!bannerConexion) {
            bannerConexion = crear('<span class="dt-conn-icon" aria-hidden="true"></span><span class="dt-conn-text"></span>',
                "dt-conn");
            bannerConexion.setAttribute("role", "alert");
        }
        bannerConexion.classList.remove("is-back");
        bannerConexion.querySelector(".dt-conn-text").textContent =
            "Sin conexión a internet. Lo que hagas no se va a poder guardar hasta que vuelva la conexión.";
        bannerConexion.classList.add("is-open");
    }

    function avisarReconexion() {
        if (!bannerConexion || !bannerConexion.classList.contains("is-open")) return;
        bannerConexion.classList.add("is-back");
        bannerConexion.querySelector(".dt-conn-text").textContent = "Volviste a tener conexión.";
        window.setTimeout(function () {
            if (navigator.onLine) bannerConexion.classList.remove("is-open", "is-back");
        }, 3000);
    }

    function sinConexion() {
        if (navigator.onLine !== false) return false;
        mostrarSinConexion();
        bannerConexion.classList.remove("is-shake");
        void bannerConexion.offsetWidth;
        bannerConexion.classList.add("is-shake");
        return true;
    }

    window.addEventListener("offline", function () {
        detenerCarga();
        liberarBotones();
        mostrarSinConexion();
    });
    window.addEventListener("online", avisarReconexion);

    /* ---------- B) Botón ocupado ---------- */

    const VERBOS = [
        [/^guardar/i, "Guardando…"],
        [/^registrar/i, "Registrando…"],
        [/^actualizar/i, "Actualizando…"],
        [/^eliminar|^s[ií], eliminar|^dar de baja/i, "Eliminando…"],
        [/^confirmar/i, "Confirmando…"],
        [/^asignar/i, "Asignando…"],
        [/^planificar/i, "Planificando…"],
        [/^ejecutar/i, "Ejecutando…"],
        [/^importar|^subir/i, "Subiendo…"],
        [/^iniciar sesi[oó]n|^ingresar/i, "Ingresando…"],
        [/^crear/i, "Creando…"],
        [/^enviar|^reenviar/i, "Enviando…"],
        [/^filtrar/i, "Filtrando…"],
        [/^buscar/i, "Buscando…"],
        [/^cambiar/i, "Cambiando…"],
        [/^agregar/i, "Agregando…"],
        [/^vincular/i, "Vinculando…"],
        [/^marcar/i, "Marcando…"],
        [/^iniciar/i, "Iniciando…"],
        [/^finalizar/i, "Finalizando…"],
        [/^reingresar/i, "Reingresando…"],
        [/^entregar/i, "Entregando…"],
        [/^generar/i, "Generando…"]
    ];

    function textoDeCarga(boton, form) {
        if (boton.dataset.loadingText) return boton.dataset.loadingText;
        if (form && form.dataset.submitLock) return form.dataset.submitLock;
        const texto = (boton.textContent || boton.value || "").replace(/\s+/g, " ").trim();
        const verbo = VERBOS.find(function (par) { return par[0].test(texto); });
        return verbo ? verbo[1] : "Procesando…";
    }

    function ocuparBoton(boton, form) {
        if (!boton || boton.disabled || boton.dataset.loading === "off") return;
        const texto = textoDeCarga(boton, form);
        // Un tick después: el formulario ya armó los datos a enviar con el botón incluido.
        window.setTimeout(function () {
            if (boton.disabled || boton.classList.contains("is-loading")) return;
            const ancho = boton.getBoundingClientRect().width;
            boton.dataset.loadingOriginal = boton.tagName === "INPUT" ? boton.value : boton.innerHTML;
            if (ancho) boton.style.minWidth = Math.ceil(ancho) + "px";
            // Sin "disabled": Bootstrap le cambia el color al botón deshabilitado. Se bloquea con
            // aria-disabled + pointer-events y el segundo envío lo frena el formulario.
            boton.setAttribute("aria-disabled", "true");
            boton.classList.add("is-loading");
            boton.setAttribute("aria-busy", "true");
            if (boton.tagName === "INPUT") {
                boton.value = texto;
            } else {
                boton.innerHTML = '<span class="dt-btn-spinner" aria-hidden="true"></span>';
                boton.appendChild(document.createTextNode(texto));
            }
            botonesOcupados.push(boton);
        }, 0);
    }

    function liberarBotones() {
        document.querySelectorAll("form[data-enviando]").forEach(function (form) { delete form.dataset.enviando; });
        botonesOcupados.splice(0).forEach(function (boton) {
            if (boton.dataset.loadingOriginal !== undefined) {
                if (boton.tagName === "INPUT") boton.value = boton.dataset.loadingOriginal;
                else boton.innerHTML = boton.dataset.loadingOriginal;
                delete boton.dataset.loadingOriginal;
            }
            boton.removeAttribute("aria-disabled");
            boton.removeAttribute("aria-busy");
            boton.classList.remove("is-loading");
            boton.style.minWidth = "";
        });
    }

    /* ---------- Cuándo se dispara ---------- */

    function destinoDe(link) {
        if (!link || !link.href || link.hasAttribute("download")) return null;
        const destino = link.getAttribute("target");
        if (destino && destino !== "_self") return null;
        let url;
        try {
            url = new URL(link.href, window.location.href);
        } catch (error) {
            return null;
        }
        if (url.protocol !== "http:" && url.protocol !== "https:") return null;
        // Solo cambia el #ancla de la misma página: no hay carga.
        if (url.origin === window.location.origin && url.pathname === window.location.pathname
                && url.search === window.location.search && url.hash) return null;
        return url.href;
    }

    // En fase de burbuja y mirando defaultPrevented: así respetamos a la validación de
    // formularios, a las confirmaciones y a los scripts que manejan el clic por su cuenta.
    document.addEventListener("click", function (event) {
        if (event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
        const link = event.target.closest("a");
        const destino = destinoDe(link);
        if (!destino) return;
        // "Volver" usa el historial del navegador (prevenido), pero igual cambia de página.
        if (event.defaultPrevented && !link.hasAttribute("data-back")) return;
        if (sinConexion()) {
            event.preventDefault();
            return;
        }
        iniciarCarga({ reintentar: destino });
    });

    document.addEventListener("submit", function (event) {
        if (event.defaultPrevented) return;
        const form = event.target;
        if (!(form instanceof HTMLFormElement)) return;
        const destino = form.getAttribute("target");
        if (destino && destino !== "_self") return;
        // Doble clic o Enter repetido mientras se envía: el segundo envío no sale.
        if (form.dataset.enviando === "1") {
            event.preventDefault();
            return;
        }
        if (sinConexion()) {
            event.preventDefault();
            return;
        }
        form.dataset.enviando = "1";
        iniciarCarga({
            modal: form.dataset.loadingModal,
            detalle: form.dataset.loadingDetail
        });
        ocuparBoton(event.submitter || form.querySelector("button[type=submit], input[type=submit], button:not([type])"), form);
    });

    // Al volver con "Atrás", el navegador puede mostrar la página guardada tal como quedó.
    window.addEventListener("pageshow", function () {
        detenerCarga();
        liberarBotones();
        if (navigator.onLine === false) mostrarSinConexion();
    });

    window.DDCarga = { iniciar: iniciarCarga, detener: detenerCarga, mostrarModal: mostrarModal, ocultarModal: ocultarModal };
})();
