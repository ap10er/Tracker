package com.ap10er.tracker.service;

import com.microsoft.playwright.Page;

/** Проверка состояния авторизации Wildberries через localStorage. */
public final class WildberriesSessionSupport {

    public static final String AUTH_STORAGE_KEY = "_sys_auth";

    private WildberriesSessionSupport() {
    }

    public static String authState(Page page) {
        try {
            Object value = page.evaluate(
                    "() => { try { return window.localStorage.getItem('_sys_auth'); } catch (e) { return null; } }"
            );
            return value == null ? null : value.toString();
        } catch (Exception e) {
            return null;
        }
    }

    /** Сессия считается неавторизованной, если состояние не определено или равно "unauth". */
    public static boolean isUnauthorized(Page page) {
        String state = authState(page);
        return state == null || "unauth".equalsIgnoreCase(state);
    }
}
