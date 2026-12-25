(() => {
    const workspace = document.querySelector(".admin-workspace");
    const rail = document.getElementById("admin-navigation");
    const frame = document.getElementById("admin-frame");
    const toggle = document.querySelector("[data-admin-toggle]");
    const close = document.querySelector("[data-admin-close]");
    const scrim = document.querySelector("[data-admin-scrim]");
    const skip = document.querySelector(".admin-skip-link");
    const profile = document.querySelector("[data-admin-profile]");
    const viewport = window.matchMedia("(max-width: 860px)");
    const storageKey = "evently.admin.navigation.collapsed";
    let collapsed = false;
    let drawerOpen = false;

    try {
        collapsed = localStorage.getItem(storageKey) === "true";
    } catch {
        // The navigation remains usable when browser storage is disabled.
    }

    function renderNavigation() {
        const mobile = viewport.matches;
        const expanded = mobile ? drawerOpen : !collapsed;
        const label = mobile
            ? "Ouvrir la navigation"
            : expanded ? "Réduire la navigation" : "Développer la navigation";
        workspace.classList.toggle("admin-rail-collapsed", collapsed);
        workspace.classList.toggle("admin-rail-open", mobile && drawerOpen);
        rail.inert = mobile && !drawerOpen;
        frame.inert = mobile && drawerOpen;
        skip.inert = frame.inert;
        scrim.hidden = !frame.inert;
        close.hidden = !mobile;
        toggle.setAttribute("aria-expanded", String(expanded));
        toggle.setAttribute("aria-label", label);
        toggle.title = label;
    }

    function closeDrawer() {
        drawerOpen = false;
        renderNavigation();
        toggle.focus();
    }

    toggle.addEventListener("click", () => {
        if (viewport.matches) {
            drawerOpen = true;
            profile.open = false;
            renderNavigation();
            close.focus();
        } else {
            collapsed = !collapsed;
            try {
                localStorage.setItem(storageKey, String(collapsed));
            } catch {
                // The current page still reflects the new state.
            }
            renderNavigation();
        }
    });
    close.addEventListener("click", closeDrawer);
    scrim.addEventListener("click", closeDrawer);
    viewport.addEventListener("change", () => {
        const focusWasInRail = rail.contains(document.activeElement);
        drawerOpen = false;
        renderNavigation();
        if ((viewport.matches && focusWasInRail) || document.activeElement === close) toggle.focus();
    });

    document.addEventListener("keydown", (event) => {
        if (event.key !== "Escape" || event.defaultPrevented) return;
        if (drawerOpen) {
            closeDrawer();
        } else if (profile.open) {
            profile.open = false;
            profile.querySelector("summary").focus();
        }
    });
    document.addEventListener("click", (event) => {
        if (profile.open && !profile.contains(event.target)) profile.open = false;
    });
    document.addEventListener("submit", (event) => {
        const form = event.target;
        if (!event.defaultPrevented && form.method === "post") form.setAttribute("aria-busy", "true");
    });
    window.addEventListener("pageshow", () => {
        workspace.querySelectorAll('form[aria-busy="true"]').forEach(form => form.removeAttribute("aria-busy"));
    });

    workspace.classList.add("admin-enhanced");
    toggle.hidden = false;
    renderNavigation();
})();


(() => {
    const carousel = document.querySelector("[data-event-carousel]");
    const track = carousel?.querySelector(".admin-event-cards");
    if (!track) return;

    const controls = carousel.querySelector(".admin-carousel-controls");
    const previous = carousel.querySelector("[data-event-previous]");
    const next = carousel.querySelector("[data-event-next]");

    function updateControls() {
        const end = track.scrollWidth - track.clientWidth;
        controls.hidden = end <= 1;
        previous.disabled = track.scrollLeft <= 1;
        next.disabled = track.scrollLeft >= end - 1;
    }

    function move(direction) {
        const [first, second] = track.children;
        if (controls.hidden || !second) return;
        const step = second.offsetLeft - first.offsetLeft;
        const index = Math.round(track.scrollLeft / step);
        track.scrollTo({ left: (index + direction) * step, behavior: "instant" });
        updateControls();
    }

    previous.addEventListener("click", () => move(-1));
    next.addEventListener("click", () => move(1));
    track.addEventListener("scroll", updateControls, { passive: true });
    track.addEventListener("keydown", event => {
        if (event.target !== track || controls.hidden) return;
        if (event.key === "ArrowLeft" || event.key === "ArrowRight") {
            event.preventDefault();
            move(event.key === "ArrowLeft" ? -1 : 1);
        }
    });
    new ResizeObserver(updateControls).observe(track);
    updateControls();
})();
