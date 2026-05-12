package com.example.market;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

public class AdminSession {
    private AdminSession() {
    }

    public static boolean isAdmin(HttpServletRequest request) {
        return getAdminId(request) != null;
    }

    public static Integer getAdminId(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return null;
        }
        Object value = session.getAttribute("adminId");
        return value instanceof Integer ? (Integer) value : null;
    }

    public static String getAdminName(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return "";
        }
        Object value = session.getAttribute("adminName");
        return value == null ? "" : String.valueOf(value);
    }
}
