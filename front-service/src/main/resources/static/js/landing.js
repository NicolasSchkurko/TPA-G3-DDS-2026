/* =========================================================
   DDSI · Landing
   Mapa de donaciones destacadas con Leaflet + datos reales del backend.
   Si Leaflet no carga, se dibuja un mapa estático de respaldo.
   ========================================================= */
(function () {
    "use strict";

    const MAP_CENTER = [-34.6200, -58.4300]; // Centro geográfico de la red en CABA

    const STATUS = {
        delivered: { label: "Entregada", color: "#1b7838" },
        transit: { label: "En camino", color: "#6b7280" },
        pending: { label: "Pendiente", color: "#b45309" },
        depot: { label: "En depósito", color: "#0f1210" }
    };

    const DEPOT = {
        id: "deposito",
        title: "Depósito",
        org: "Punto de partida de las rutas",
        area: "Depósito",
        coords: [-34.5986317, -58.4226973]
    };
    const ENTITY_SVG = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M12 21s-7.5-4.7-9.5-9.2C1.2 8.6 3.4 5 7 5c2.2 0 3.8 1.2 5 3 1.2-1.8 2.8-3 5-3 3.6 0 5.8 3.6 4.5 6.8C19.5 16.3 12 21 12 21z"/></svg>';

    /* ----------------------------- Estado ----------------------------- */
    let map = null;
    let markersById = new Map();
    let activeId = null;

    /* ----------------------------- Utilidades ----------------------------- */
    function mapOnlyAndFeaturedDonations() {
        return Array.from(document.querySelectorAll(".map-donation-data")).flatMap((card) => {
            if (!card.dataset.latitude || !card.dataset.longitude) {
                return [];
            }

            const lat = Number(card.dataset.latitude);
            const lng = Number(card.dataset.longitude);
            if (!Number.isFinite(lat) || lat < -90 || lat > 90
                || !Number.isFinite(lng) || lng < -180 || lng > 180) {
                return [];
            }

            return [{
                id: card.dataset.id,
                title: card.dataset.title
                    || card.querySelector(".card-title")?.textContent.trim() || "Donación",
                org: card.dataset.organization
                    || card.querySelector(".card-meta > span")?.textContent.trim() || "Entidad beneficiaria",
                area: card.dataset.area || "",
                status: card.dataset.estado || "delivered",
                estadoEtiqueta: card.dataset.estadoLabel || null,
                image: card.dataset.image || null,
                imageFallback: card.dataset.imageFallback || null,
                icon: "gift",
                coords: [lat, lng],
                url: card.getAttribute("href") || card.dataset.url || null
            }];
        });
    }

    function mapDonations() {
        return mapOnlyAndFeaturedDonations();
    }

    function mapEntities() {
        return Array.from(document.querySelectorAll(".map-entity-data")).flatMap((element) => {
            if (!element.dataset.latitude || !element.dataset.longitude) return [];
            const lat = Number(element.dataset.latitude);
            const lng = Number(element.dataset.longitude);
            if (!Number.isFinite(lat) || Math.abs(lat) > 90
                    || !Number.isFinite(lng) || Math.abs(lng) > 180) return [];
            return [{
                id: element.dataset.id,
                name: element.dataset.name || "Entidad beneficiaria",
                address: [element.dataset.address, element.dataset.city].filter(Boolean).join(" · "),
                coords: [lat, lng]
            }];
        });
    }

    function publicDonationsOnly() {
        return document.querySelector('[data-public-donations-only="true"]') !== null;
    }

    const byId = (id) => mapDonations().find((d) => d.id === id);

    function statusColor(status) {
        return (STATUS[status] || STATUS.delivered).color;
    }

    function statusLabel(status) {
        return (STATUS[status] || STATUS.delivered).label;
    }

    function sameLocation(first, second) {
        return Boolean(first && second
            && first.coords[0] === second.coords[0]
            && first.coords[1] === second.coords[1]);
    }

    function setLocationMarkersActive(donation, isActive) {
        markersById.forEach((marker, markerId) => {
            const markerDonation = byId(markerId);
            const element = markerElement(marker);
            if (element && sameLocation(donation, markerDonation)) {
                element.classList.toggle("is-active", isActive);
            }
        });
    }

    function escapeHtml(value) {
        return String(value)
            .replace(/&/g, "&amp;")
            .replace(/</g, "&lt;")
            .replace(/>/g, "&gt;")
            .replace(/"/g, "&quot;")
            .replace(/'/g, "&#39;");
    }

    // Reutiliza los <symbol> del sprite SVG del template.
    function iconSvg(name) {
        return `<svg class="icon" aria-hidden="true"><use href="#i-${name}"></use></svg>`;
    }

    function prefersReducedMotion() {
        return window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    }

    // Un marker de Leaflet expone getElement(); el fallback guarda el nodo en .element.
    function markerElement(marker) {
        if (!marker) return null;
        return typeof marker.getElement === "function" ? marker.getElement() : marker.element || null;
    }

    /* ----------------------------- Lista lateral ----------------------------- */
    function renderList() {
        const list = document.getElementById("donationList");
        if (!list) return;

        const count = document.getElementById("panelCount");
        if (count) {
            count.textContent = String(list.querySelectorAll(".donation-card").length);
        }
    }

    function initDonationDrawer() {
        const layout = document.querySelector(".landing-shell");
        const sidebar = document.getElementById("donationPanel");
        const toggle = document.getElementById("toggleFeaturedDonations");
        const closeButton = document.getElementById("closeFeaturedDonations");
        const backdrop = document.getElementById("closeFeaturedDonationsBackdrop");
        if (!layout || !sidebar || !toggle || !closeButton || !backdrop) return;

        const mobileQuery = window.matchMedia("(max-width: 860px)");
        let isMobile = mobileQuery.matches;

        toggle.addEventListener("click", () => {
            const shouldOpen = toggle.getAttribute("aria-expanded") !== "true";
            setDonationDrawerOpen(shouldOpen);
            if (shouldOpen) closeButton.focus();
        });

        function closeAndRestoreFocus() {
            setDonationDrawerOpen(false);
            toggle.focus();
        }

        closeButton.addEventListener("click", closeAndRestoreFocus);
        backdrop.addEventListener("click", closeAndRestoreFocus);
        document.addEventListener("keydown", (event) => {
            if (event.key === "Escape" && layout.classList.contains("sidebar-open")) {
                closeAndRestoreFocus();
            }
        });

        window.addEventListener("resize", () => {
            if (mobileQuery.matches !== isMobile) {
                isMobile = mobileQuery.matches;
                setDonationDrawerOpen(false);
            }
        });

        setDonationDrawerOpen(false);
    }

    function setActive(id) {
        activeId = id;
        const activeDonation = byId(id);

        document.querySelectorAll(".donation-card").forEach((card) => {
            card.classList.toggle("is-active", card.dataset.id === id);
        });

        markersById.forEach((marker, markerId) => {
            const el = markerElement(marker);
            const donation = byId(markerId);
            if (el) el.classList.toggle("is-active", sameLocation(activeDonation, donation));
        });
    }

    function bindCardMarkerInteractions() {
        document.querySelectorAll(".donation-card").forEach((card) => {
            const id = card.dataset.id;
            const donation = byId(id);
            if (!donation) return;

            card.addEventListener("mouseenter", () => setLocationMarkersActive(donation, true));
            card.addEventListener("mouseleave", () => {
                const activeDonation = byId(activeId);
                if (!sameLocation(donation, activeDonation)) {
                    setLocationMarkersActive(donation, false);
                }
            });

            card.addEventListener("click", (event) => {
                if (!map || !markersById.has(id)) return;
                event.preventDefault();
                setDonationDrawerOpen(false);
                if (window.matchMedia("(max-width: 860px)").matches) {
                    document.getElementById("toggleFeaturedDonations").focus();
                }
                focusDonation(id);
            });
        });
    }

    function setDonationDrawerOpen(isOpen) {
        const layout = document.querySelector(".landing-shell");
        const sidebar = document.getElementById("donationPanel");
        const toggle = document.getElementById("toggleFeaturedDonations");
        if (!layout || !sidebar || !toggle) return;

        const isMobile = window.matchMedia("(max-width: 860px)").matches;
        const drawerOpen = isMobile && isOpen;
        layout.classList.toggle("sidebar-open", drawerOpen);
        sidebar.setAttribute("aria-hidden", String(isMobile && !drawerOpen));
        sidebar.inert = isMobile && !drawerOpen;
        toggle.setAttribute("aria-expanded", String(drawerOpen));
        toggle.setAttribute(
            "aria-label",
            drawerOpen ? "Cerrar donaciones destacadas" : "Mostrar donaciones destacadas"
        );
    }

    function focusDonation(id) {
        const donation = byId(id);
        if (!donation) return;

        setActive(id);

        if (!map) {
            const el = markerElement(markersById.get(id));
            if (el) el.classList.add("is-active");
            return;
        }

        const zoom = Math.max(map.getZoom(), 14);

        map.flyTo(donation.coords, zoom, { duration: prefersReducedMotion() ? 0 : 0.7 });

        const marker = markersById.get(id);
        if (marker) {
            window.setTimeout(() => marker.openPopup(), prefersReducedMotion() ? 0 : 600);
        }
    }

    /* ----------------------------- Mapa con Leaflet ----------------------------- */
    function initMap() {
        map = window.DDSIMap.create({
            container: "map",
            center: MAP_CENTER,
            zoom: 13,
            minZoom: 11,
            maxZoom: 18,
            scrollWheelZoom: true,
            zoomControl: true,
            zoomControlPosition: "bottomright"
        });

        if (!map) {
            initFallbackMap();
            return;
        }

        if (!publicDonationsOnly()) {
            // Depósito fijo: punto de partida de todas las rutas.
            const depotIcon = L.divIcon({
                className: "depot-marker",
                html: '<span class="depot-dot" aria-hidden="true"></span>',
                iconSize: [22, 22],
                iconAnchor: [11, 11],
                popupAnchor: [0, -12]
            });
            L.marker(DEPOT.coords, { icon: depotIcon, title: DEPOT.title })
                .addTo(map)
                .bindPopup("<strong>" + escapeHtml(DEPOT.title) + "</strong><br>" + escapeHtml(DEPOT.org));
        }

        // Entidades beneficiarias: corazones verdes para usuarios autenticados.
        mapEntities().forEach((entity) => {
            const icon = L.divIcon({
                className: "landing-entity-marker",
                html: `<span class="landing-entity-dot">${ENTITY_SVG}</span>`,
                iconSize: [38, 38],
                iconAnchor: [19, 19],
                popupAnchor: [0, -18]
            });
            const marker = L.marker(entity.coords, {
                icon,
                riseOnHover: true,
                title: entity.name
            }).addTo(map);
            const profileUrl = entity.id
                ? "/perfil/entidad/" + encodeURIComponent(entity.id)
                : null;
            const popup = `<strong>${escapeHtml(entity.name)}</strong>`
                + (entity.address ? `<br>${escapeHtml(entity.address)}` : "");
            marker.bindPopup(profileUrl
                ? `<a class="popup-card-link" href="${profileUrl}">${popup}</a>`
                : popup);
        });

        // Marcadores de donaciones.
        mapDonations().forEach((donation) => {
            const icon = L.divIcon({
                className: `donation-marker status-${donation.status}`,
                html: `
                    <span class="marker-wrap" style="--marker-color:${statusColor(donation.status)}">
                        <span class="marker-dot">${iconSvg(donation.icon)}</span>
                    </span>
                `,
                iconSize: [40, 40],
                iconAnchor: [20, 20],
                popupAnchor: [0, -18]
            });

            const marker = L.marker(donation.coords, {
                icon,
                riseOnHover: true,
                title: donation.title
            }).addTo(map);

            marker.bindPopup(popupHtml(donation), {
                closeButton: false,
                offset: [0, -4],
                minWidth: 210
            });

            marker.on("click", () => setActive(donation.id));
            marker.on("mouseover", () => {
                const card = document.querySelector(`.donation-card[data-id="${donation.id}"]`);
                if (card) card.classList.add("is-active");
            });
            marker.on("mouseout", () => {
                if (activeId === donation.id) return;
                const card = document.querySelector(`.donation-card[data-id="${donation.id}"]`);
                if (card) card.classList.remove("is-active");
            });

            markersById.set(donation.id, marker);
        });
        bindCardMarkerInteractions();

        // Encuadre inicial. El ResizeObserver espera a que el contenedor tenga
        // tamaño real y también reencuadra al cambiar el tamaño de la ventana.
        window.requestAnimationFrame(() => {
            map.invalidateSize();
            fitMap();
        });
        window.addEventListener("load", fitMap);
        window.setTimeout(fitMap, 400);

        if (typeof ResizeObserver !== "undefined") {
            const mapElement = document.getElementById("map");
            const observer = new ResizeObserver(() => {
                map.invalidateSize();
                fitMap();
            });
            observer.observe(mapElement);
        }
    }

    // Encuadra los puntos en el espacio que deja libre el panel.
    function fitMap() {
        if (!map) return;

        // Si el contenedor todavía no tiene tamaño, esperamos al próximo frame.
        const size = map.getSize();
        if (!size.x || !size.y) {
            window.requestAnimationFrame(fitMap);
            return;
        }

        const isMobile = window.matchMedia("(max-width: 860px)").matches;
        const locations = mapDonations().map((d) => d.coords)
            .concat(mapEntities().map((entity) => entity.coords));
        if (!publicDonationsOnly()) locations.push(DEPOT.coords);
        if (!locations.length) locations.push(MAP_CENTER);
        const bounds = L.latLngBounds(locations);
        const padding = isMobile ? 48 : 72;

        map.fitBounds(bounds, {
            padding: [padding, padding],
            animate: false
        });
    }

    function popupHtml(donation) {
        // Solo foto real: si la donación no tiene imagen, el popup no carga placeholder.
        const image = donation.image || "";
        const fallbackAttr = image && donation.imageFallback
            ? ` data-fallback="${escapeHtml(donation.imageFallback)}"
                     onerror="if(!this.dataset.fallbackApplied){this.dataset.fallbackApplied='true';this.src=this.dataset.fallback}else{this.remove()}"`
            : ` onerror="this.remove()"`;
        return `
            <a class="popup-card-link" href="${escapeHtml(donation.url || "/donaciones")}"
               aria-label="Ver detalle de la donación ${escapeHtml(donation.title)}">
                ${image ? `<img class="popup-image" src="${escapeHtml(image)}"${fallbackAttr}
                     alt="Imagen de la donación">` : ""}
                <span class="popup-main-row">
                    <span class="popup-title">${escapeHtml(donation.title)}</span>
                    <span class="popup-eyebrow" style="color:${statusColor(donation.status)}">
                        <i class="legend-dot ${donation.status}" aria-hidden="true"></i>
                        ${escapeHtml(donation.estadoEtiqueta || statusLabel(donation.status))}
                    </span>
                </span>
                <span class="popup-meta">${escapeHtml(donation.org)} · ${escapeHtml(donation.area)}</span>
            </a>
        `;
    }

    /* ----------------------------- Fallback sin Leaflet ----------------------------- */
    function initFallbackMap() {
        const container = document.getElementById("map");
        if (!container) return;

        container.classList.add("map-fallback");

        const svgNs = "http://www.w3.org/2000/svg";
        const svg = document.createElementNS(svgNs, "svg");
        svg.setAttribute("class", "fallback-streets");
        svg.setAttribute("viewBox", "0 0 1200 800");
        svg.setAttribute("preserveAspectRatio", "xMidYMid slice");

        let paths = "";
        for (let i = 0; i < 15; i += 1) {
            const y = 30 + i * 56;
            const bend = (i % 2 === 0 ? 1 : -1) * (40 + ((i * 13) % 60));
            const avenue = i % 4 === 0 ? ' class="avenue"' : "";
            paths += `<path d="M-60 ${y} C 260 ${y + bend}, 620 ${y - bend}, 1260 ${y}"${avenue}></path>`;
        }
        for (let i = 0; i < 16; i += 1) {
            const x = 30 + i * 80;
            const bend = (i % 2 === 0 ? -1 : 1) * (30 + ((i * 17) % 50));
            const avenue = i % 5 === 0 ? ' class="avenue"' : "";
            paths += `<path d="M${x} -60 C ${x + bend} 240, ${x - bend} 560, ${x} 860"${avenue}></path>`;
        }
        svg.innerHTML = paths;
        container.appendChild(svg);

        // Donaciones ubicadas de forma proporcional al área metropolitana.
        const donations = mapDonations();
        const entities = mapEntities();
        const locations = donations.map((donation) => donation.coords)
            .concat(entities.map((entity) => entity.coords));
        if (!publicDonationsOnly()) locations.push(DEPOT.coords);
        if (!locations.length) locations.push(MAP_CENTER);
        const lats = locations.map((coords) => coords[0]);
        const lngs = locations.map((coords) => coords[1]);
        const minLat = Math.min(...lats) - 0.015;
        const maxLat = Math.max(...lats) + 0.015;
        const minLng = Math.min(...lngs) - 0.015;
        const maxLng = Math.max(...lngs) + 0.015;

        function position(coords) {
            const left = 10 + ((coords[1] - minLng) / (maxLng - minLng)) * 80;
            const top = 12 + ((maxLat - coords[0]) / (maxLat - minLat)) * 76;
            return { left, top };
        }

        donations.forEach((donation) => {
            const pos = position(donation.coords);
            const button = document.createElement("button");
            button.type = "button";
            button.className = "fallback-marker";
            button.style.left = `${pos.left}%`;
            button.style.top = `${pos.top}%`;
            button.title = `${donation.title} · ${donation.org}`;
            button.innerHTML = `
                <span class="marker-wrap" style="--marker-color:${statusColor(donation.status)}">
                    <span class="marker-dot">${iconSvg(donation.icon)}</span>
                </span>
            `;
            button.addEventListener("click", () => {
                setActive(donation.id);
                button.classList.add("is-active");
            });
            container.appendChild(button);

            markersById.set(donation.id, { element: button, openPopup: () => {} });
        });

        entities.forEach((entity) => {
            const pos = position(entity.coords);
            const button = document.createElement("button");
            button.type = "button";
            button.className = "fallback-marker fallback-entity-marker";
            button.style.left = `${pos.left}%`;
            button.style.top = `${pos.top}%`;
            button.title = `${entity.name}${entity.address ? " · " + entity.address : ""}`;
            button.setAttribute("aria-label", button.title);
            button.innerHTML = `<span class="landing-entity-dot">${ENTITY_SVG}</span>`;
            container.appendChild(button);
        });

        // En el fallback no hay zoom: al tocar una tarjeta solo se resalta el punto.
        bindCardMarkerInteractions();
    }

    /* ----------------------------- Arranque ----------------------------- */
    function init() {
        renderList();
        initDonationDrawer();

        if (window.DDSIMap && window.DDSIMap.isAvailable()) {
            initMap();
        } else {
            initFallbackMap();
        }
    }

    if (document.readyState === "loading") {
        document.addEventListener("DOMContentLoaded", init);
    } else {
        init();
    }
})();
