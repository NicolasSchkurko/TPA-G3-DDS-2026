/* Botón "Volver".
   - data-back="true": va siempre a su href. Solo usa el historial cuando la página
     anterior ES ese destino, para conservar filtros y scroll. Así, después de guardar
     un formulario no se vuelve a caer en el formulario.
   - data-back="history": destinos genéricos ("Volver"), vuelve a la página anterior
     del sitio y usa el href solo como alternativa. */
(function () {
    var SIN_RETORNO = ["/login", "/register"];

    function paginaAnterior() {
        if (!document.referrer || window.history.length <= 1) return null;
        try {
            var url = new URL(document.referrer);
            return url.origin === window.location.origin ? url : null;
        } catch (error) {
            return null;
        }
    }

    document.addEventListener("click", function (event) {
        var link = event.target.closest("[data-back]");
        if (!link || event.defaultPrevented || event.button !== 0) return;
        if (event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;

        var anterior = paginaAnterior();
        if (!anterior || anterior.pathname === window.location.pathname) return;

        var usarHistorial = link.dataset.back === "history"
            ? SIN_RETORNO.indexOf(anterior.pathname) === -1
            : anterior.pathname === link.pathname;
        if (!usarHistorial) return;

        event.preventDefault();
        window.history.back();
    });
})();
