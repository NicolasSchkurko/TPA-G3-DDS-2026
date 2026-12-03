/* Filtro incremental para las listas simples del admin.
   Soporta varios buscadores por página: cada uno filtra las filas de su
   [data-admin-search-scope] (o de toda la página si no hay scope). */
(function () {
    "use strict";

    const DIACRITICOS = new RegExp("[\\u0300-\\u036f]", "g");

    function normalizar(value) {
        return String(value || "")
            .toLowerCase()
            .normalize("NFD")
            .replace(DIACRITICOS, "");
    }

    function initBuscador(input) {
        const scope = input.closest("[data-admin-search-scope]") || document;
        const rows = Array.from(scope.querySelectorAll("[data-admin-row]"));
        const noResults = scope.querySelector("[data-admin-no-results]");
        const clear = scope.querySelector("[data-admin-search-clear]");

        function aplicarFiltro() {
            const consulta = normalizar(input.value.trim());
            let visibles = 0;

            rows.forEach(function (row) {
                const coincide = !consulta || normalizar(row.dataset.search || "").includes(consulta);
                row.hidden = !coincide;
                if (coincide) visibles += 1;
            });

            if (clear) clear.hidden = consulta.length === 0;
            if (noResults) noResults.hidden = consulta.length === 0 || visibles > 0 || rows.length === 0;
        }

        input.addEventListener("input", aplicarFiltro);
        if (clear) {
            clear.addEventListener("click", function () {
                input.value = "";
                input.focus();
                aplicarFiltro();
            });
        }
        aplicarFiltro();
    }

    document.querySelectorAll("[data-admin-search]").forEach(initBuscador);
})();
