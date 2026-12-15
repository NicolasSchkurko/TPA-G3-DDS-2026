(function () {
    "use strict";

    let map = null;
    const markersByEntityId = new Map();
    const markersByEntityName = new Map();
    const entityAreas = new Map();
    const truckMarkers = new Map();
    const truckLines = new Map();
    let depotMarker = null;

    const TRUCK_SVG = '<svg viewBox="0 0 16 16" fill="currentColor" aria-hidden="true"><path d="M0 3.5A1.5 1.5 0 0 1 1.5 2h9A1.5 1.5 0 0 1 12 3.5V5h1.02a1.5 1.5 0 0 1 1.17.56l1.48 1.85a1.5 1.5 0 0 1 .33.94v3.15a1.5 1.5 0 0 1-1.5 1.5H14a2 2 0 1 1-4 0H6a2 2 0 1 1-4 0H1.5A1.5 1.5 0 0 1 0 10.5z"/></svg>';

    /** Imagen real de una donación; vacío si no tiene ninguna (sin placeholder). */
    function imagenDeDonacion(donacion) {
        if (!donacion) return "";
        const src = donacion.imagen || "";
        if (!src) return "";
        const respaldo = donacion.imagenRespaldo || "";
        const fallback = respaldo && respaldo !== src
            ? ' data-fallback="' + escapeHtml(respaldo) + '"'
            : "";
        const onerror = fallback
            ? " onerror=\"if(this.dataset.fallback){this.src=this.dataset.fallback;this.removeAttribute('data-fallback')}else{this.removeAttribute('src')}\""
            : "";
        return '<img class="popup-image" src="' + escapeHtml(src) + '"' + fallback + onerror
            + ' alt="Imagen de la donación">';
    }
    const ENTITY_SVG = '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M12 21s-7.5-4.7-9.5-9.2C1.2 8.6 3.4 5 7 5c2.2 0 3.8 1.2 5 3 1.2-1.8 2.8-3 5-3 3.6 0 5.8 3.6 4.5 6.8C19.5 16.3 12 21 12 21z"/></svg>';

    function initMap() {
        if (!window.DDSIMap || !window.DDSIMap.isAvailable()) return;

        map = window.DDSIMap.create({
            container: "beneficiaryMap",
            center: [-34.6200, -58.4300],
            zoom: 13,
            minZoom: 5,
            maxZoom: 18,
            scrollWheelZoom: true,
            zoomControlPosition: "bottomleft"
        });

        if (map) {
            const cards = document.querySelectorAll(".entity-card-select");
            cards.forEach((card) => {
                if (card.dataset.lat && card.dataset.lon) {
                    addEntityMarker(card, Number(card.dataset.lat), Number(card.dataset.lon));
                }
            });
            addSeguimiento(window.DONANTE_SEGUIMIENTO || {});
            window.requestAnimationFrame(() => {
                map.invalidateSize();
                const markers = Array.from(markersByEntityId.values())
                    .concat(Array.from(truckMarkers.values()));
                if (depotMarker) markers.push(depotMarker);
                if (markers.length > 0) {
                    const isMobile = window.matchMedia("(max-width: 860px)").matches;
                    window.DDSIMap.fit(map, window.L.featureGroup(markers), null, {
                        paddingTopLeft: isMobile ? [32, 150] : [64, 96],
                        paddingBottomRight: isMobile ? [32, 40] : [64, 64]
                    });
                }
            });
        }
    }

    function addEntityMarker(card, latitud, longitud) {
        if (!map || !Number.isFinite(latitud) || !Number.isFinite(longitud)
                || Math.abs(latitud) > 90 || Math.abs(longitud) > 180) return null;

        const id = card.dataset.id;
        const name = card.dataset.name || "Entidad beneficiaria";
        const rubro = card.dataset.rubro;
        const address = card.querySelector(".entity-address")?.textContent.trim();
        const details = [
            `<strong>${escapeHtml(name)}</strong>`,
            rubro ? `<div>${escapeHtml(rubro)}</div>` : "",
            address ? `<div>${escapeHtml(address)}</div>` : ""
        ].join("");
        const content = id
            ? `<a class="popup-card-link" href="/perfil/entidad/${encodeURIComponent(id)}"
                 aria-label="Ver perfil público de ${escapeHtml(name)}">${details}</a>`
            : details;

        let marker = markersByEntityId.get(id);
        if (marker) {
            marker.setLatLng([latitud, longitud]);
            marker.setPopupContent(content);
        } else {
            const icon = window.L.divIcon({
                className: "entity-marker",
                html: `<span class="entity-marker-dot">${ENTITY_SVG}</span>`,
                iconSize: [34, 34],
                iconAnchor: [17, 17],
                popupAnchor: [0, -18]
            });
            marker = window.L.marker([latitud, longitud], {
                icon: icon,
                riseOnHover: true
            }).addTo(map);
            marker.bindPopup(content);
            // Sin tooltip: el cartelito al pasar el mouse/tocar el corazón tapaba el mapa.
            markersByEntityId.set(id, marker);
        }
        markersByEntityName.set(normalize(name), marker);
        entityAreas.set(normalize(name), card.dataset.city || "");
        return marker;
    }

    function addSeguimiento(data) {
        const depositoLat = data.depositoLat != null ? Number(data.depositoLat) : NaN;
        const depositoLng = data.depositoLng != null ? Number(data.depositoLng) : NaN;
        if (Number.isFinite(depositoLat) && Number.isFinite(depositoLng) && !depotMarker) {
            depotMarker = window.L.circleMarker([depositoLat, depositoLng], {
                radius: 12,
                color: "#0f1210",
                weight: 3,
                fillColor: "#1b7838",
                fillOpacity: 1
            }).addTo(map).bindPopup("<strong>" + escapeHtml(data.depositoEtiqueta || "Depósito") + "</strong><br>Punto de partida de las rutas");
            depotMarker.bindTooltip(data.depositoEtiqueta || "Depósito", { direction: "top", offset: [0, -10] });
        }

        const camiones = Array.isArray(data.camiones) ? data.camiones : [];
        camiones.forEach(function (camion) {
            const lat = camion.lat != null ? Number(camion.lat) : NaN;
            const lng = camion.lng != null ? Number(camion.lng) : NaN;
            if (!camion.patente || !Number.isFinite(lat) || !Number.isFinite(lng)) return;

            const detalle = Array.isArray(camion.detalleDonaciones) ? camion.detalleDonaciones : [];
            const conImagen = detalle.find(function (d) { return d && d.imagen; }) || detalle[0];
            const popupParts = [
                imagenDeDonacion(conImagen),
                "<strong>Camión " + escapeHtml(camion.patente) + "</strong>",
                "En camino a: " + escapeHtml(camion.destino || "próxima parada"),
                (camion.donaciones ? camion.donaciones.length + " donación(es)" : "")
            ];
            if (camion.ultimaActualizacion) {
                popupParts.push("Última actualización: " + escapeHtml(camion.ultimaActualizacion));
            }
            if (camion.tokenSeguimiento) {
                popupParts.push('<a href="/seguimiento/' + encodeURIComponent(camion.tokenSeguimiento) + '">Ver mapa completo</a>');
            }
            const popup = popupParts.filter(Boolean).join("<br>");

            if (truckMarkers.has(camion.patente)) {
                truckMarkers.get(camion.patente).setLatLng([lat, lng]).setPopupContent(popup);
            } else {
                const icon = window.L.divIcon({
                    className: "",
                    html: '<div class="donante-truck">' + TRUCK_SVG + "</div>",
                    iconSize: [32, 32],
                    iconAnchor: [16, 16],
                    popupAnchor: [0, -18]
                });
                const marker = window.L.marker([lat, lng], { icon: icon, title: "Camión " + camion.patente })
                    .addTo(map)
                    .bindPopup(popup);
                truckMarkers.set(camion.patente, marker);
            }

            const trazado = Array.isArray(camion.trazado) ? camion.trazado : [];
            if (trazado.length >= 2) {
                const puntos = trazado.map(p => [p[1], p[0]]);
                if (truckLines.has(camion.patente)) {
                    truckLines.get(camion.patente).setLatLngs(puntos);
                } else {
                    truckLines.set(camion.patente, window.L.polyline(puntos, {
                        color: "#1b7838",
                        weight: 3,
                        opacity: 0.55,
                        dashArray: "6 6"
                    }).addTo(map));
                }
            }
        });
    }

    function normalize(value) {
        return String(value || "").trim().toLocaleLowerCase();
    }

    function escapeHtml(value) {
        return String(value)
            .replace(/&/g, "&amp;")
            .replace(/</g, "&lt;")
            .replace(/>/g, "&gt;")
            .replace(/"/g, "&quot;")
            .replace(/'/g, "&#39;");
    }

    const DONATION_STATUS_COLORS = {
        PENDIENTE_INGRESO: "#1971c2",
        ENTREGADO: "#1b7838",
        EN_TRASLADO: "#6b7280",
        ASIGNADO: "#b45309",
        LISTA_PARA_ENTREGAR: "#b45309",
        PENDIENTE_ASIGNACION: "#b45309",
        ENTREGA_FALLIDA: "#b42318",
        VENCIDO: "#b42318"
    };

    function colorEstado(status) {
        return DONATION_STATUS_COLORS[String(status || "").toUpperCase()] || "#5b635c";
    }

    function popupDonacion(card) {
        const title = card.querySelector(".history-card-title")?.textContent.trim()
            || card.dataset.name || "Donación";
        const status = card.querySelector(".history-card-status")?.textContent.trim()
            || card.dataset.status || "Sin estado";
        const entity = card.dataset.entity || "Destino pendiente";
        const area = entityAreas.get(normalize(entity)) || "";
        const href = card.dataset.id
            ? `/donaciones/${encodeURIComponent(card.dataset.id)}`
            : "/donaciones";
        const imagenReal = card.dataset.image || "";
        const imagenRespaldo = card.dataset.imageFallback || "";
        // Sin foto real no se descarga ningún placeholder: el popup va sin imagen.
        const fallbackAttr = imagenReal && imagenRespaldo
            ? ` data-fallback="${escapeHtml(imagenRespaldo)}"`
            : "";
        const onerror = fallbackAttr
            ? ` onerror="if(this.dataset.fallback){this.src=this.dataset.fallback;this.removeAttribute('data-fallback')}else{this.removeAttribute('src')}"`
            : ` onerror="this.removeAttribute('src')"`;
        const imagenHtml = imagenReal
            ? `<img class="popup-image" src="${escapeHtml(imagenReal)}"${fallbackAttr}${onerror}
                     alt="Imagen de la donación">`
            : "";
        return `<a class="popup-card-link" href="${href}" aria-label="Ver detalle de la donación ${escapeHtml(title)}">`
            + imagenHtml
            + `<span class="popup-main-row"><span class="popup-title">${escapeHtml(title)}</span>`
            + `<span class="popup-eyebrow" style="color:${colorEstado(card.dataset.status)}">`
            + `${escapeHtml(status)}</span></span>`
            + `<span class="popup-meta">${escapeHtml(entity)}`
            + (area ? ` · ${escapeHtml(area)}` : "") + `</span></a>`;
    }

    function initEntityDialog() {
        const modal = document.getElementById("entitiesDialog");
        const trigger = document.getElementById("openEntities");
        const input = document.getElementById("entitiesFilter");
        const noMatch = document.getElementById("entitiesNoMatch");
        const message = document.getElementById("entitySelectionMessage");
        const countEl = document.getElementById("entitiesCount");
        const rubroSelect = document.getElementById("entitiesRubro");
        const citySelect = document.getElementById("entitiesCity");
        const needSelect = document.getElementById("entitiesNeed");
        if (!modal || !trigger || !input) return;

        let lastFocusedElement = null;
        const cards = Array.from(modal.querySelectorAll(".entity-card-select"));

        function populateSelect(select, values) {
            if (!select) return;
            const first = select.options[0];
            select.innerHTML = "";
            if (first) select.appendChild(first);
            Array.from(values).sort((a, b) => a.localeCompare(b, "es", { sensitivity: "base" }))
                .forEach((value) => {
                    const option = document.createElement("option");
                    option.value = value;
                    option.textContent = value;
                    select.appendChild(option);
                });
        }

        const rubros = new Set();
        const cities = new Set();
        const needs = new Set();
        cards.forEach((card) => {
            if (card.dataset.rubro) rubros.add(card.dataset.rubro);
            if (card.dataset.city) cities.add(card.dataset.city);
            (card.dataset.needs || "").split(",").map((s) => s.trim()).filter(Boolean)
                .forEach((n) => needs.add(n));
        });
        populateSelect(rubroSelect, rubros);
        populateSelect(citySelect, cities);
        populateSelect(needSelect, needs);

        function filterEntities() {
            const query = input.value.trim().toLocaleLowerCase();
            const selectedRubro = rubroSelect ? rubroSelect.value : "";
            const selectedCity = citySelect ? citySelect.value : "";
            const selectedNeed = needSelect ? needSelect.value : "";
            let visible = 0;
            cards.forEach((card) => {
                const nameMatch = (card.dataset.name || "").toLocaleLowerCase().includes(query);
                const rubroMatch = !selectedRubro || card.dataset.rubro === selectedRubro;
                const cityMatch = !selectedCity || card.dataset.city === selectedCity;
                const needs = (card.dataset.needs || "").split(",").map((s) => s.trim());
                const needMatch = !selectedNeed || needs.includes(selectedNeed);
                card.hidden = !(nameMatch && rubroMatch && cityMatch && needMatch);
                if (!card.hidden) visible += 1;
            });
            if (noMatch) {
                noMatch.hidden = cards.length === 0 || visible > 0;
            }
            if (countEl) {
                countEl.textContent = cards.length === 0
                    ? ""
                    : (visible === cards.length
                        ? `${visible} entidad${visible === 1 ? "" : "es"} disponibles`
                        : `${visible} de ${cards.length} entidades`);
            }
        }

        function open() {
            lastFocusedElement = document.activeElement;
            if (message) message.textContent = "";
            // Cerrar el popup de la entidad seleccionada antes de abrir el diálogo:
            // si queda abierto se ve como un segundo diálogo semitransparente detrás.
            if (map) map.closePopup();
            modal.classList.add("is-open");
            modal.setAttribute("aria-hidden", "false");
            input.focus();
        }

        function close() {
            modal.classList.remove("is-open");
            modal.setAttribute("aria-hidden", "true");
            if (lastFocusedElement && typeof lastFocusedElement.focus === "function") {
                lastFocusedElement.focus();
            }
        }

        function selectEntity(card) {
            const name = card.dataset.name || "La entidad";
            if (!map) {
                if (message) message.textContent = "El mapa no está disponible en este momento.";
                return;
            }

            if (!card.dataset.lat || !card.dataset.lon) {
                if (message) message.textContent =
                    `${name} todavía no tiene coordenadas. El sistema las actualizará automáticamente cuando pueda geocodificar su dirección.`;
                return;
            }

            const latitud = Number(card.dataset.lat);
            const longitud = Number(card.dataset.lon);
            const marker = addEntityMarker(card, latitud, longitud);
            if (!marker) {
                if (message) message.textContent = `La ubicación de ${name} no es válida.`;
                return;
            }

            close();
            map.flyTo(marker.getLatLng(), Math.max(map.getZoom(), 15), { duration: 0.6 });
            // Sin popup automático: el cartel de la entidad tapaba el mapa al seleccionarla.
            // El detalle sigue disponible tocando el marcador o desde el listado.
        }

        trigger.addEventListener("click", open);
        modal.querySelectorAll("[data-close-entities]").forEach((button) => {
            button.addEventListener("click", close);
        });
        input.addEventListener("input", filterEntities);
        if (rubroSelect) rubroSelect.addEventListener("change", filterEntities);
        if (citySelect) citySelect.addEventListener("change", filterEntities);
        if (needSelect) needSelect.addEventListener("change", filterEntities);
        cards.forEach((card) => card.addEventListener("click", () => selectEntity(card)));
        document.addEventListener("keydown", (event) => {
            if (event.key === "Escape" && modal.classList.contains("is-open")) close();
        });

        filterEntities();
    }

    function initDonationHistory() {
        const layout = document.querySelector(".map-main");
        const sidebarToggle = document.getElementById("toggleDonorInfo");
        const donorPanel = document.getElementById("donorInfoPanel");
        const mapOptionsToggle = document.getElementById("toggleMapOptions");
        const list = document.getElementById("historyList");
        const search = document.getElementById("historySearch");
        const status = document.getElementById("historyStatus");
        const sort = document.getElementById("historySort");
        const category = document.getElementById("historyCategory");
        const subcategory = document.getElementById("historySubcategory");
        const inProgressToggle = document.getElementById("toggleInProgress");
        const notice = document.getElementById("historyFilterNotice");
        const mapNotice = document.getElementById("mapSelectionNotice");
        if (!layout || !sidebarToggle || !donorPanel || !list || !search || !status || !sort || !inProgressToggle) return;

        const cards = Array.from(list.querySelectorAll(".history-card"));
        const noResults = document.getElementById("historyNoResults");
        const activeStatuses = new Set(["ASIGNADO", "LISTA_PARA_ENTREGAR", "EN_TRASLADO"]);
        let showInProgress = false;

        function populateSelect(select, values) {
            if (!select) return;
            const first = select.options[0];
            select.innerHTML = "";
            if (first) select.appendChild(first);
            Array.from(values).sort((a, b) => a.localeCompare(b, "es", { sensitivity: "base" }))
                .forEach((value) => {
                    const option = document.createElement("option");
                    option.value = value;
                    option.textContent = value;
                    select.appendChild(option);
                });
        }

        const categories = new Set();
        const subcategories = new Set();
        cards.forEach((card) => {
            if (card.dataset.category) categories.add(card.dataset.category);
            if (card.dataset.subcategory) subcategories.add(card.dataset.subcategory);
        });
        populateSelect(category, categories);
        populateSelect(subcategory, subcategories);

        function focusDeliveries() {
            const markers = cards
                .filter((card) => activeStatuses.has(card.dataset.status))
                .map((card) => markersByEntityName.get(normalize(card.dataset.entity)))
                .filter(Boolean);
            const truckMarkersList = Array.from(truckMarkers.values());
            const uniqueMarkers = Array.from(new Set(markers.concat(truckMarkersList)));

            if (uniqueMarkers.length === 0) {
                if (mapNotice) {
                    mapNotice.textContent =
                        "No hay entregas en proceso con ubicaciones disponibles para mostrar.";
                }
                return;
            }

            if (mapNotice) {
                mapNotice.textContent = uniqueMarkers.length === 1
                    ? "Destino de una entrega en proceso."
                    : `Destinos de ${uniqueMarkers.length} entregas en proceso.`;
            }
            if (uniqueMarkers.length === 1) {
                const marker = uniqueMarkers[0];
                map.flyTo(marker.getLatLng(), Math.max(map.getZoom(), 14), { duration: 0.6 });
                window.setTimeout(() => marker.openPopup(), 650);
            } else {
                window.DDSIMap.fit(map, window.L.featureGroup(uniqueMarkers), [56, 56]);
            }
        }

        function updateHistory() {
            const query = normalize(search.value);
            const selectedStatus = status.value;
            const selectedCategory = category ? category.value : "";
            const selectedSubcategory = subcategory ? subcategory.value : "";

            cards.forEach((card) => {
                const searchableText = normalize([
                    card.dataset.name,
                    card.dataset.category,
                    card.dataset.subcategory,
                    card.dataset.entity
                ].join(" "));
                const matchesQuery = searchableText.includes(query);
                const matchesStatus = !selectedStatus || card.dataset.status === selectedStatus;
                const matchesCategory = !selectedCategory || card.dataset.category === selectedCategory;
                const matchesSubcategory = !selectedSubcategory || card.dataset.subcategory === selectedSubcategory;
                const matchesInProgress = !showInProgress || activeStatuses.has(card.dataset.status);
                card.hidden = !(matchesQuery && matchesStatus && matchesCategory && matchesSubcategory && matchesInProgress);
            });

            cards.sort((first, second) => {
                if (sort.value === "name") {
                    return first.dataset.name.localeCompare(second.dataset.name, "es", { sensitivity: "base" });
                }
                const dateOrder = (first.dataset.date || "").localeCompare(second.dataset.date || "");
                return sort.value === "oldest" ? dateOrder : -dateOrder;
            }).forEach((card) => list.appendChild(card));

            if (noResults) {
                noResults.hidden = cards.length === 0 || cards.some((card) => !card.hidden);
            }
            if (notice) {
                notice.textContent = showInProgress
                    ? "Mostrando donaciones asignadas, listas para entregar o en traslado."
                    : "";
            }
        }

        function setSidebarCollapsed(collapsed) {
            layout.classList.toggle("sidebar-collapsed", collapsed);
            sidebarToggle.setAttribute("aria-expanded", String(!collapsed));
            donorPanel.setAttribute("aria-hidden", String(collapsed));
            donorPanel.inert = collapsed;
            if (!collapsed && mapOptionsToggle
                    && window.matchMedia("(max-width: 860px)").matches
                    && mapOptionsToggle.getAttribute("aria-expanded") === "true") {
                mapOptionsToggle.click();
            }
            sidebarToggle.setAttribute("aria-label", collapsed
                ? "Mostrar donaciones"
                : "Ocultar donaciones");
            sidebarToggle.querySelector("i").className = collapsed
                ? "bi bi-chevron-right"
                : "bi bi-chevron-left";
            const label = sidebarToggle.querySelector(".map-corner-toggle-label");
            if (label) label.textContent = collapsed ? "Donaciones" : "Ocultar";
            // El panel es un overlay: el mapa nunca cambia de tamaño, no hace falta invalidateSize.
        }

        sidebarToggle.addEventListener("click", () => {
            setSidebarCollapsed(!layout.classList.contains("sidebar-collapsed"));
        });

        search.addEventListener("input", updateHistory);
        status.addEventListener("change", updateHistory);
        sort.addEventListener("change", updateHistory);
        if (category) category.addEventListener("change", updateHistory);
        if (subcategory) subcategory.addEventListener("change", updateHistory);
        inProgressToggle.addEventListener("click", () => {
            showInProgress = !showInProgress;
            inProgressToggle.setAttribute("aria-pressed", String(showInProgress));
            inProgressToggle.querySelector("span").textContent = showInProgress
                ? "Ver todo mi historial"
                : "Ver entregas en proceso";
            updateHistory();
            if (showInProgress && map) focusDeliveries();
            if (!showInProgress && mapNotice) mapNotice.textContent = "";
        });

        cards.forEach((card) => {
            card.addEventListener("click", () => {
                const entityName = normalize(card.dataset.entity);
                const marker = markersByEntityName.get(entityName);
                if (!mapNotice) return;
                if (!marker) {
                    mapNotice.textContent = `No hay ubicación disponible para ${card.dataset.entity || "este destino"}.`;
                    return;
                }
                mapNotice.textContent = `Destino: ${card.dataset.entity}.`;
                marker.setPopupContent(popupDonacion(card));
                const cerrarPanel = !layout.classList.contains("sidebar-collapsed")
                    && window.matchMedia("(max-width: 860px)").matches;
                if (cerrarPanel) {
                    setSidebarCollapsed(true);
                    window.setTimeout(() => {
                        map.flyTo(marker.getLatLng(), Math.max(map.getZoom(), 14), { duration: 0.6 });
                        window.setTimeout(() => marker.openPopup(), 650);
                    }, 230);
                } else {
                    map.flyTo(marker.getLatLng(), Math.max(map.getZoom(), 14), { duration: 0.6 });
                    window.setTimeout(() => marker.openPopup(), 650);
                }
            });
        });

        updateHistory();
    }

    function initMapDrawers() {
        const layout = document.querySelector(".map-main");
        const donorToggle = document.getElementById("toggleDonorInfo");
        const controls = [
            {
                button: document.getElementById("toggleMapOptions"),
                panel: document.getElementById("mapOptionsPanel")
            }
        ].filter((item) => item.button && item.panel);

        function close() {
            const item = controls[0];
            if (!item) return;
            item.button.setAttribute("aria-expanded", "false");
            item.panel.setAttribute("aria-hidden", "true");
            item.panel.classList.remove("is-open");
            item.button.closest(".beneficiary-map").classList.remove("options-open");
            item.button.querySelector("i").className = "bi bi-chevron-left";
            item.button.setAttribute("aria-label", "Abrir objetivos del mapa");
            const label = item.button.querySelector(".map-corner-toggle-label");
            if (label) label.textContent = "Objetivos";
        }

        controls.forEach((item) => {
            item.button.addEventListener("click", () => {
                const isOpen = item.button.getAttribute("aria-expanded") === "true";
                if (isOpen) {
                    close();
                } else {
                    if (layout && donorToggle
                            && window.matchMedia("(max-width: 860px)").matches
                            && donorToggle.getAttribute("aria-expanded") === "true") {
                        donorToggle.click();
                    }
                    item.button.setAttribute("aria-expanded", "true");
                    item.panel.setAttribute("aria-hidden", "false");
                    item.panel.classList.add("is-open");
                    item.button.closest(".beneficiary-map").classList.add("options-open");
                    item.button.querySelector("i").className = "bi bi-chevron-right";
                    item.button.setAttribute("aria-label", "Cerrar objetivos del mapa");
                    const label = item.button.querySelector(".map-corner-toggle-label");
                    if (label) label.textContent = "Cerrar";
                }
            });
        });

        document.addEventListener("keydown", (event) => {
            if (event.key === "Escape" && controls[0]
                    && controls[0].button.getAttribute("aria-expanded") === "true") {
                close();
            }
        });
    }

    function init() {
        initMap();
        initEntityDialog();
        initDonationHistory();
        initMapDrawers();
    }

    if (document.readyState === "loading") {
        document.addEventListener("DOMContentLoaded", init);
    } else {
        init();
    }
})();
