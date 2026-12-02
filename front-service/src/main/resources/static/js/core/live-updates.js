/* SSE para invalidaciones del portal; polling queda como respaldo si se corta el stream. */
(function () {
    "use strict";

    function watch(refresh, fallbackMs) {
        let stopFallback = null;
        const startFallback = function () {
            if (!stopFallback && window.DDPolling) {
                stopFallback = window.DDPolling.watch(refresh, fallbackMs || 30000);
            }
        };
        const stopPolling = function () {
            if (stopFallback) stopFallback();
            stopFallback = null;
        };

        startFallback();
        const stream = new EventSource("/api/entidad/seguimiento/eventos");
        stream.onopen = stopPolling;
        stream.addEventListener("actualizacion", function () {
            if (!document.hidden) refresh();
        });
        stream.onerror = startFallback;

        const onVisibility = function () {
            if (!document.hidden) refresh();
        };
        document.addEventListener("visibilitychange", onVisibility);

        return function close() {
            stream.close();
            stopPolling();
            document.removeEventListener("visibilitychange", onVisibility);
        };
    }

    window.DDLiveUpdates = { watch: watch };
})();
