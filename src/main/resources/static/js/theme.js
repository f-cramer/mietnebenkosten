"use strict";

// Runs in the <head> before anything is drawn, so that the other color scheme does not flash up. The choice (light or
// dark, nothing for the one of the system) is only kept in this browser. root.css shows the icon for data-theme.
(() => {
    const KEY = "theme";
    const THEMES = ["system", "light", "dark"];
    const root = document.documentElement;
    const systemDark = window.matchMedia("(prefers-color-scheme: dark)");

    function readTheme() {
        try {
            const theme = localStorage.getItem(KEY);
            return theme === "light" || theme === "dark" ? theme : "system";
        } catch {
            return "system"; // storage is blocked
        }
    }

    function saveTheme(theme) {
        try {
            if (theme === "system") {
                localStorage.removeItem(KEY);
            } else {
                localStorage.setItem(KEY, theme);
            }
        } catch {
            // storage is blocked, the choice only applies to this page
        }
    }

    function applyTheme(theme) {
        root.dataset.theme = theme;
        root.dataset.bsTheme = theme === "system" ? (systemDark.matches ? "dark" : "light") : theme;
        const button = document.getElementById("theme-toggle");
        if (button) {
            const label = button.getAttribute(`data-label-${theme}`);
            button.title = label;
            button.setAttribute("aria-label", label);
        }
    }

    applyTheme(readTheme());
    systemDark.addEventListener("change", () => applyTheme(root.dataset.theme));
    // changed in another tab
    window.addEventListener("storage", () => applyTheme(readTheme()));
    // the browser may restore an older state of the page when going back
    window.addEventListener("pageshow", (event) => {
        if (event.persisted) {
            applyTheme(readTheme());
        }
    });

    document.addEventListener("DOMContentLoaded", () => {
        applyTheme(root.dataset.theme);
        document.getElementById("theme-toggle")?.addEventListener("click", () => {
            const next = THEMES[(THEMES.indexOf(root.dataset.theme) + 1) % THEMES.length];
            saveTheme(next);
            applyTheme(next);
        });
    });
})();
