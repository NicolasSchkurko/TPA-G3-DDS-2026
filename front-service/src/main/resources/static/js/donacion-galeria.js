(function () {
    "use strict";

    const gallery = document.querySelector(".donation-gallery");
    const lightbox = document.getElementById("donationLightbox");
    if (!gallery || !lightbox) return;

    const dialog = lightbox.querySelector(".donation-lightbox-dialog");
    const image = lightbox.querySelector(".donation-lightbox-image");
    const counter = lightbox.querySelector(".donation-lightbox-counter");
    const previousButton = lightbox.querySelector(".donation-lightbox-prev");
    const nextButton = lightbox.querySelector(".donation-lightbox-next");
    const photos = Array.from(gallery.querySelectorAll("img"));
    let activeIndex = 0;
    let returnFocus = null;
    let previousBodyOverflow = "";
    let pointerStart = null;

    function showPhoto(index) {
        activeIndex = (index + photos.length) % photos.length;
        const photo = photos[activeIndex];
        image.dataset.fallbackApplied = "";
        image.src = photo.currentSrc || photo.src;
        image.alt = photo.alt || "Foto ampliada de la donación";
        counter.textContent = `${activeIndex + 1} / ${photos.length}`;
        const hasMultiple = photos.length > 1;
        previousButton.hidden = !hasMultiple;
        nextButton.hidden = !hasMultiple;
    }

    function openLightbox(index, trigger) {
        if (photos.length === 0) return;
        returnFocus = trigger;
        previousBodyOverflow = document.body.style.overflow;
        document.body.style.overflow = "hidden";
        lightbox.hidden = false;
        showPhoto(index);
        dialog.focus();
    }

    function closeLightbox() {
        if (lightbox.hidden) return;
        lightbox.hidden = true;
        document.body.style.overflow = previousBodyOverflow;
        if (returnFocus) returnFocus.focus();
    }

    image.addEventListener("error", () => {
        const fallback = photos[activeIndex].dataset.fallback;
        if (fallback && !image.dataset.fallbackApplied) {
            image.dataset.fallbackApplied = "true";
            image.src = fallback;
        } else {
            image.removeAttribute("src");
        }
    });

    gallery.addEventListener("click", (event) => {
        const trigger = event.target.closest("[data-gallery-index]");
        if (!trigger) return;
        event.preventDefault();
        openLightbox(Number(trigger.dataset.galleryIndex), trigger);
    });

    lightbox.addEventListener("click", (event) => {
        if (event.target.closest("[data-lightbox-close]")) {
            closeLightbox();
        } else if (event.target.closest(".donation-lightbox-prev")) {
            showPhoto(activeIndex - 1);
        } else if (event.target.closest(".donation-lightbox-next")) {
            showPhoto(activeIndex + 1);
        }
    });

    dialog.addEventListener("pointerdown", (event) => {
        if (event.target.closest("button")) return;
        pointerStart = { x: event.clientX, y: event.clientY };
    });

    dialog.addEventListener("pointerup", (event) => {
        if (!pointerStart) return;
        const deltaX = event.clientX - pointerStart.x;
        const deltaY = event.clientY - pointerStart.y;
        pointerStart = null;
        if (photos.length < 2 || Math.abs(deltaX) < 50 || Math.abs(deltaX) < Math.abs(deltaY)) return;
        showPhoto(activeIndex + (deltaX < 0 ? 1 : -1));
    });

    dialog.addEventListener("pointercancel", () => {
        pointerStart = null;
    });

    document.addEventListener("keydown", (event) => {
        if (lightbox.hidden) return;
        if (event.key === "Escape") {
            closeLightbox();
        } else if (event.key === "ArrowRight" && photos.length > 1) {
            showPhoto(activeIndex + 1);
        } else if (event.key === "ArrowLeft" && photos.length > 1) {
            showPhoto(activeIndex - 1);
        } else if (event.key === "Tab") {
            const focusable = Array.from(lightbox.querySelectorAll("button:not([hidden])"));
            const first = focusable[0];
            const last = focusable[focusable.length - 1];
            if (event.shiftKey
                && (document.activeElement === first || document.activeElement === dialog)) {
                event.preventDefault();
                last.focus();
            } else if (!event.shiftKey
                && (document.activeElement === last || document.activeElement === dialog)) {
                event.preventDefault();
                first.focus();
            }
        }
    });
})();
