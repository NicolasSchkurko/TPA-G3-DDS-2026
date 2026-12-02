/* =========================================================
   DDSI · Validación de formularios
   Reemplaza el globito del navegador por un aviso debajo de cada
   campo, con el nombre exacto del campo y qué hay que corregir.

   - Valida al enviar cualquier formulario (también los que tienen novalidate).
   - Los campos cuya etiqueta lleva el asterisco de obligatorio (.obligatorio / .req)
     se marcan como required, así la etiqueta y la validación no se contradicen.
   - Solo valida lo que se ve: un campo oculto o deshabilitado no bloquea el envío.
   - Si la página quiere su propia validación, data-validate="off" en el <form>.
   ========================================================= */
(function () {
    "use strict";

    const CAMPOS = "input, select, textarea";
    const MARCA_OBLIGATORIO = ".obligatorio, .req";
    let contador = 0;

    /* ---------- Utilidades ---------- */

    function visible(el) {
        return !!(el.offsetWidth || el.offsetHeight || el.getClientRects().length);
    }

    function validable(el) {
        return el.willValidate && !el.matches("[type=hidden], [type=submit], [type=button], [type=reset]");
    }

    function limpiarTexto(texto) {
        return (texto || "")
            .replace(/\*/g, "")
            .replace(/\(opcional\)/gi, "")
            .replace(/\s+/g, " ")
            .replace(/[:\s]+$/, "")
            .trim();
    }

    /** Etiqueta del campo: la usamos para nombrar exactamente qué campo está mal. */
    function etiquetaDe(el) {
        if (el.dataset.label) return el.dataset.label;
        let label = el.id ? document.querySelector('label[for="' + CSS.escape(el.id) + '"]') : null;
        if (!label && (el.type === "radio" || el.type === "checkbox")) {
            const grupo = el.closest("fieldset");
            const legend = grupo && grupo.querySelector("legend");
            if (legend) return limpiarTexto(legend.textContent);
        }
        if (!label) label = el.closest("label");
        if (!label) {
            // Etiqueta hermana dentro del mismo bloque del campo (.campo, .field, .mb-3...).
            let nodo = el.parentElement;
            for (let i = 0; nodo && i < 3 && !label; i++, nodo = nodo.parentElement) {
                if (nodo.querySelectorAll(CAMPOS).length === 1) label = nodo.querySelector("label, .form-label");
            }
        }
        if (label) {
            const copia = label.cloneNode(true);
            copia.querySelectorAll("input, select, textarea, small, .hint, .form-text").forEach(function (n) { n.remove(); });
            const texto = limpiarTexto(copia.textContent);
            if (texto) return texto;
        }
        const aria = el.getAttribute("aria-label") || el.getAttribute("placeholder") || el.name || "este campo";
        return limpiarTexto(aria);
    }

    function fecha(valor) {
        const partes = String(valor).split("-");
        if (partes.length === 3) return partes[2] + "/" + partes[1] + "/" + partes[0];
        if (partes.length === 2) return partes[1] + "/" + partes[0];
        return valor;
    }

    /** Mensaje en castellano, específico del campo y del problema. */
    function mensajeDe(el) {
        const v = el.validity;
        const campo = "«" + etiquetaDe(el) + "»";
        const tipo = el.type;
        const esFecha = tipo === "date" || tipo === "month" || tipo === "datetime-local";

        if (v.customError) return el.validationMessage;
        if (!v.valueMissing && errorDocumento(el)) return errorDocumento(el);
        if (cortoSinMarcar(el)) {
            return campo + " tiene que tener al menos " + el.minLength + " caracteres (ahora tiene "
                + el.value.length + ").";
        }
        if (v.valueMissing) {
            if (el.tagName === "SELECT" || tipo === "radio") return "Elegí una opción en " + campo + ".";
            if (tipo === "checkbox") return "Marcá " + campo + " para continuar.";
            if (tipo === "file") return "Adjuntá un archivo en " + campo + ".";
            return "Completá " + campo + ".";
        }
        if (v.badInput) {
            return esFecha ? "Ingresá una fecha válida en " + campo + "." : campo + " tiene que ser un número.";
        }
        if (v.typeMismatch) {
            if (tipo === "email") return campo + " tiene que ser un email válido, por ejemplo nombre@dominio.com.";
            if (tipo === "url") return campo + " tiene que ser un enlace válido, por ejemplo https://...";
            return "El formato de " + campo + " no es válido.";
        }
        if (v.rangeUnderflow) {
            return esFecha ? campo + " no puede ser anterior al " + fecha(el.min) + "."
                : campo + " tiene que ser como mínimo " + el.min + ".";
        }
        if (v.rangeOverflow) {
            return esFecha ? campo + " no puede ser posterior al " + fecha(el.max) + "."
                : campo + " tiene que ser como máximo " + el.max + ".";
        }
        if (v.stepMismatch) {
            const paso = Number(el.step || 1);
            return paso === 1 ? campo + " tiene que ser un número entero."
                : campo + " tiene que ir de a " + el.step + ".";
        }
        if (v.tooShort) {
            return campo + " tiene que tener al menos " + el.minLength + " caracteres (ahora tiene "
                + el.value.length + ").";
        }
        if (v.tooLong) return campo + " puede tener como máximo " + el.maxLength + " caracteres.";
        if (v.patternMismatch) return el.title ? campo + ": " + el.title : "El formato de " + campo + " no es válido.";
        return el.validationMessage || "Revisá " + campo + ".";
    }

    /** El navegador solo marca minlength si la persona tipeó; un valor autocompletado se le escapa. */
    function cortoSinMarcar(el) {
        return el.minLength > 0 && el.value.length > 0 && el.value.length < el.minLength
            && !el.validity.valueMissing;
    }

    function esValido(el) {
        return el.validity.valid && !cortoSinMarcar(el) && !errorDocumento(el);
    }

    /* ---------- DNI y CUIT ---------- */

    function soloDigitos(valor) {
        return String(valor || "").replace(/[\s.\-]/g, "");
    }

    /** Dígito verificador del CUIT/CUIL (módulo 11). */
    function cuitValido(digitos) {
        const pesos = [5, 4, 3, 2, 7, 6, 5, 4, 3, 2];
        const suma = pesos.reduce(function (acc, peso, i) { return acc + peso * Number(digitos[i]); }, 0);
        let verificador = 11 - (suma % 11);
        if (verificador === 11) verificador = 0;
        if (verificador === 10) return false;
        return verificador === Number(digitos[10]);
    }

    /** Qué documento es el campo: data-doc explícito o, si no, el nombre del campo. */
    function tipoDocumento(el) {
        if (el.dataset.doc) return el.dataset.doc;
        const nombre = (el.name || "").toLowerCase();
        if (nombre === "cuit" || nombre === "cuil") return "cuit";
        if (nombre === "numerodedocumento" || nombre === "repdocumento" || nombre === "dni") return "dni";
        return "";
    }

    /** Error de formato del DNI o del CUIT, o "" si está bien (o vacío: eso lo ve "obligatorio"). */
    function errorDocumento(el) {
        const tipo = tipoDocumento(el);
        if (!tipo || !el.value || !el.value.trim()) return "";
        const campo = "«" + etiquetaDe(el) + "»";
        const digitos = soloDigitos(el.value);
        if (tipo === "dni") {
            if (!/^\d{7,8}$/.test(digitos)) return campo + " tiene que tener 7 u 8 números, sin puntos ni espacios.";
            return "";
        }
        if (!/^\d{11}$/.test(digitos)) {
            return campo + " tiene que tener 11 números, por ejemplo 30-12345678-9.";
        }
        if (!cuitValido(digitos)) return campo + " no es válido: revisá los números, el último dígito no coincide.";
        return "";
    }

    /* ---------- Mostrar y sacar el aviso ---------- */

    /** Dónde va el aviso: debajo del campo, o del grupo cuando son radios o van con un botón. */
    function anclaDe(el) {
        if (el.type === "radio" || el.type === "checkbox") {
            const grupo = el.closest("fieldset, [role=radiogroup], .opciones-tipo, .lista-donantes, .mission-options, .form-check, .check-field");
            if (grupo) return grupo;
        }
        return el.closest(".input-group, .buscador") || el;
    }

    function elementosDelGrupo(el) {
        if (el.type !== "radio" || !el.name || !el.form) return [el];
        return Array.from(el.form.elements).filter(function (e) { return e.type === "radio" && e.name === el.name; });
    }

    function mostrar(el) {
        const mensaje = mensajeDe(el);
        let aviso = el._dtAviso;
        if (!aviso || !aviso.isConnected) {
            aviso = document.createElement("div");
            aviso.className = "dt-field-error";
            aviso.id = "dt-error-" + (++contador);
            aviso.setAttribute("aria-live", "polite");
            anclaDe(el).insertAdjacentElement("afterend", aviso);
        }
        aviso.innerHTML = '<svg viewBox="0 0 16 16" aria-hidden="true"><circle cx="8" cy="8" r="7" fill="currentColor"/>'
            + '<path d="M8 4.2v4.6" stroke="#fff" stroke-width="1.7" stroke-linecap="round"/>'
            + '<circle cx="8" cy="11.4" r="1" fill="#fff"/></svg>';
        aviso.appendChild(document.createTextNode(mensaje));
        elementosDelGrupo(el).forEach(function (e) {
            e._dtAviso = aviso;
            e.classList.add("dt-invalid");
            e.setAttribute("aria-invalid", "true");
            const descritos = (e.getAttribute("aria-describedby") || "").split(" ").filter(Boolean);
            if (descritos.indexOf(aviso.id) === -1) descritos.push(aviso.id);
            e.setAttribute("aria-describedby", descritos.join(" "));
        });
        const contenedor = anclaDe(el);
        if (contenedor !== el) contenedor.classList.add("dt-invalid-group");
    }

    function sacar(el) {
        const aviso = el._dtAviso;
        elementosDelGrupo(el).forEach(function (e) {
            e.classList.remove("dt-invalid");
            e.removeAttribute("aria-invalid");
            if (aviso) {
                const descritos = (e.getAttribute("aria-describedby") || "").split(" ")
                    .filter(function (id) { return id && id !== aviso.id; });
                if (descritos.length) e.setAttribute("aria-describedby", descritos.join(" "));
                else e.removeAttribute("aria-describedby");
            }
            e._dtAviso = null;
        });
        anclaDe(el).classList.remove("dt-invalid-group");
        if (aviso) aviso.remove();
    }

    /* ---------- Validación ---------- */

    function marcarObligatorios(raiz) {
        (raiz || document).querySelectorAll("label").forEach(function (label) {
            if (!label.querySelector(MARCA_OBLIGATORIO)) return;
            let campo = label.htmlFor ? document.getElementById(label.htmlFor) : label.querySelector(CAMPOS);
            if (!campo) {
                const bloque = label.parentElement;
                if (bloque && bloque.querySelectorAll(CAMPOS).length === 1) campo = bloque.querySelector(CAMPOS);
            }
            if (campo && campo.matches(CAMPOS) && !campo.matches("[type=hidden], [readonly]")) campo.required = true;
        });
    }

    /** Devuelve los campos con error (uno por grupo de radios), en el orden del formulario. */
    function validar(form) {
        marcarObligatorios(form);
        const vistos = new Set();
        const errores = [];
        Array.from(form.elements).forEach(function (el) {
            if (!validable(el)) return;
            if (el.type === "radio") {
                if (vistos.has(el.name)) return;
                vistos.add(el.name);
                const grupo = elementosDelGrupo(el);
                if (!grupo.some(visible)) return;
                const primero = grupo.find(visible);
                if (!esValido(primero)) errores.push(primero); else sacar(primero);
                return;
            }
            if (!visible(el)) return;
            if (!esValido(el)) errores.push(el); else if (el._dtAviso) sacar(el);
        });
        errores.forEach(mostrar);
        return errores;
    }

    function enfocar(el) {
        el.scrollIntoView({ behavior: "smooth", block: "center" });
        el.focus({ preventScroll: true });
    }

    // Formularios: la validación nativa se apaga y la hacemos nosotros, con el mismo criterio
    // para todos (incluidos los que ya tenían novalidate).
    function prepararFormularios() {
        document.querySelectorAll("form").forEach(function (form) { form.noValidate = true; });
        marcarObligatorios(document);
    }

    // En captura: corre antes que los demás manejadores de submit (confirmaciones,
    // bloqueo del botón, subidas), así un formulario incompleto no llega a ellos.
    document.addEventListener("submit", function (event) {
        const form = event.target;
        if (!(form instanceof HTMLFormElement) || form.dataset.validate === "off") return;
        const errores = validar(form);
        if (!errores.length) return;
        event.preventDefault();
        event.stopImmediatePropagation();
        enfocar(errores[0]);
    }, true);

    // Si algún script llama a reportValidity(), mostramos el aviso propio en vez del globito.
    document.addEventListener("invalid", function (event) {
        event.preventDefault();
        if (visible(event.target)) mostrar(event.target);
    }, true);

    // Mientras se corrige, el aviso se actualiza o desaparece.
    function revisar(event) {
        const el = event.target;
        if (!el._dtAviso || !el.matches || !el.matches(CAMPOS)) return;
        const objetivo = el.type === "radio" ? elementosDelGrupo(el).find(visible) || el : el;
        if (esValido(objetivo)) sacar(objetivo); else mostrar(objetivo);
    }
    document.addEventListener("input", revisar);
    document.addEventListener("change", revisar);

    if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", prepararFormularios);
    else prepararFormularios();

    window.DDValidacion = { validar: validar, mostrar: mostrar, sacar: sacar };
})();
