/* =========================================================
   DDSI · Compresión de imágenes antes de subirlas
   Evita mandar fotos gigantes (y el 502 del proxy): si la imagen
   es grande o supera las dimensiones máximas, se re-encodea a JPEG
   en el navegador. Si es chica, se devuelve tal cual.
   ========================================================= */
(function () {
    "use strict";

    const MAX_DIM = 1600;
    const UMBRAL_BYTES = 1.5 * 1024 * 1024; // 1,5 MB
    const CALIDAD = 0.82;

    function cargarImagen(archivo) {
        return new Promise(function (resolve, reject) {
            const img = new Image();
            const url = URL.createObjectURL(archivo);
            img.onload = function () { resolve({ img: img, url: url }); };
            img.onerror = function () {
                URL.revokeObjectURL(url);
                reject(new Error("No se pudo leer la imagen"));
            };
            img.src = url;
        });
    }

    function aBlob(canvas, calidad) {
        return new Promise(function (resolve) {
            canvas.toBlob(function (blob) { resolve(blob); }, "image/jpeg", calidad);
        });
    }

    /**
     * Devuelve una versión comprimida de la imagen cuando hace falta.
     * Si no es una imagen, es chica y no excede el tamaño máximo, devuelve el mismo archivo.
     */
    async function comprimir(archivo, opciones) {
        if (!archivo || !archivo.type || !archivo.type.startsWith("image/")) {
            return archivo;
        }
        const opts = Object.assign({
            maxDim: MAX_DIM,
            umbralBytes: UMBRAL_BYTES,
            calidad: CALIDAD
        }, opciones || {});

        let cargada;
        try {
            cargada = await cargarImagen(archivo);
        } catch (e) {
            return archivo;
        }

        const img = cargada.img;
        const ancho = img.naturalWidth || img.width;
        const alto = img.naturalHeight || img.height;
        const excedeDimensiones = Math.max(ancho, alto) > opts.maxDim;

        if (!excedeDimensiones && archivo.size <= opts.umbralBytes) {
            URL.revokeObjectURL(cargada.url);
            return archivo;
        }

        const escala = Math.min(1, opts.maxDim / Math.max(ancho, alto));
        const destinoAncho = Math.max(1, Math.round(ancho * escala));
        const destinoAlto = Math.max(1, Math.round(alto * escala));

        const canvas = document.createElement("canvas");
        canvas.width = destinoAncho;
        canvas.height = destinoAlto;
        const ctx = canvas.getContext("2d");
        // Fondo blanco: los PNG con transparencia quedarían negros al pasar a JPEG.
        ctx.fillStyle = "#ffffff";
        ctx.fillRect(0, 0, destinoAncho, destinoAlto);
        ctx.drawImage(img, 0, 0, destinoAncho, destinoAlto);
        URL.revokeObjectURL(cargada.url);

        const blob = await aBlob(canvas, opts.calidad);
        // Si comprimir no mejora el peso, se manda el original.
        if (!blob || blob.size >= archivo.size) {
            return archivo;
        }

        const nombreBase = (archivo.name || "imagen").replace(/\.[^.]+$/, "");
        return new File([blob], nombreBase + ".jpg", {
            type: "image/jpeg",
            lastModified: Date.now()
        });
    }

    window.DDImagenes = { comprimir: comprimir };
})();
