(function () {
    "use strict";

    const layout = document.querySelector(".main-admin");
    const drawer = document.getElementById("adminSummaryDrawer");
    const toggle = document.getElementById("toggleAdminSummary");
    const closeButton = document.getElementById("closeAdminSummary");
    const backdrop = document.getElementById("closeAdminSummaryBackdrop");
    if (!layout || !drawer || !toggle || !closeButton || !backdrop) return;

    const mobileQuery = window.matchMedia("(max-width: 800px)");
    let isMobile = mobileQuery.matches;

    function setOpen(isOpen) {
        const drawerOpen = mobileQuery.matches && isOpen;
        layout.classList.toggle("admin-summary-open", drawerOpen);
        drawer.setAttribute("aria-hidden", String(mobileQuery.matches && !drawerOpen));
        drawer.inert = mobileQuery.matches && !drawerOpen;
        toggle.setAttribute("aria-expanded", String(drawerOpen));
        toggle.setAttribute(
            "aria-label",
            drawerOpen ? "Cerrar resumen y atención" : "Mostrar resumen y atención"
        );
    }

    toggle.addEventListener("click", () => {
        const shouldOpen = toggle.getAttribute("aria-expanded") !== "true";
        setOpen(shouldOpen);
        if (shouldOpen) closeButton.focus();
    });

    function closeAndRestoreFocus() {
        setOpen(false);
        toggle.focus();
    }

    closeButton.addEventListener("click", closeAndRestoreFocus);
    backdrop.addEventListener("click", closeAndRestoreFocus);
    document.addEventListener("keydown", (event) => {
        if (event.key === "Escape" && layout.classList.contains("admin-summary-open")) {
            closeAndRestoreFocus();
        }
    });

    window.addEventListener("resize", () => {
        if (mobileQuery.matches !== isMobile) {
            isMobile = mobileQuery.matches;
            setOpen(false);
        }
    });
    setOpen(false);
})();
