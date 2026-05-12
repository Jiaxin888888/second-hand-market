package com.example.market;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

public class UserSession {
    private UserSession() {
    }

    public static boolean isLoggedIn(HttpServletRequest request) {
        return getUserId(request) != null;
    }

    public static Integer getUserId(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return null;
        }
        Object value = session.getAttribute("userId");
        return value instanceof Integer ? (Integer) value : null;
    }

    public static String getNickname(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return "";
        }
        Object value = session.getAttribute("nickname");
        return value == null ? "" : String.valueOf(value);
    }
}
