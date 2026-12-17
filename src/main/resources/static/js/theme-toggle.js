(() => {
    const MODES = ["system", "light", "dark"];
    const ICONS = Object.freeze({
        system: "monitor",
        light: "sun",
        dark: "moon"
    });

    const resolveEffective = (mode) => {
        if (mode === "light" || mode === "dark") {
            return mode;
        }
        return window.matchMedia && window.matchMedia("(prefers-color-scheme: dark)").matches
            ? "dark"
            : "light";
    };

    const applyTheme = (mode) => {
        document.documentElement.dataset.themeMode = mode;
        document.documentElement.dataset.theme = resolveEffective(mode);
        if (window.appStorage) {
            window.appStorage.prefs.set("theme", mode);
        }
        syncToggleButtons(mode);
    };

    const syncToggleButtons = (mode) => {
        const buttons = document.querySelectorAll("[data-theme-toggle]");
        for (const button of buttons) {
            const iconEl = button.querySelector("[data-theme-icon]");
            const labelEl = button.querySelector("[data-theme-label]");
            if (iconEl) {
                iconEl.setAttribute("icon", ICONS[mode] || ICONS.system);
            }
            const labelText = button.dataset[`label${mode.charAt(0).toUpperCase()}${mode.slice(1)}`];
            if (labelEl && labelText) {
                labelEl.textContent = labelText;
            }
        }
    };

    const initThemeToggle = () => {
        const initialMode = (window.appStorage && window.appStorage.prefs.get("theme", "system")) || "system";
        applyTheme(MODES.includes(initialMode) ? initialMode : "system");

        const buttons = document.querySelectorAll("[data-theme-toggle]");
        for (const button of buttons) {
            button.addEventListener("click", () => {
                const current = document.documentElement.dataset.themeMode || "system";
                const nextIndex = (MODES.indexOf(current) + 1) % MODES.length;
                applyTheme(MODES[nextIndex]);
            });
        }

        if (window.matchMedia) {
            const mediaQuery = window.matchMedia("(prefers-color-scheme: dark)");
            mediaQuery.addEventListener("change", () => {
                if ((document.documentElement.dataset.themeMode || "system") === "system") {
                    applyTheme("system");
                }
            });
        }
    };

    document.addEventListener("DOMContentLoaded", initThemeToggle);
})();
