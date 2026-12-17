(() => {
    const STORAGE_KEY = "sajagul.prefs.theme";
    const resolveEffectiveTheme = (mode) => {
        if (mode === "light" || mode === "dark") {
            return mode;
        }
        return window.matchMedia && window.matchMedia("(prefers-color-scheme: dark)").matches
            ? "dark"
            : "light";
    };

    let storedMode = "system";
    try {
        const raw = window.localStorage.getItem(STORAGE_KEY);
        if (raw === "light" || raw === "dark" || raw === "system") {
            storedMode = raw;
        }
    } catch (_err) {
        storedMode = "system";
    }

    document.documentElement.dataset.themeMode = storedMode;
    document.documentElement.dataset.theme = resolveEffectiveTheme(storedMode);
})();
