package com.example.market;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;

@WebServlet("/api/user/auth/*")
public class UserAuthServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        configureResponse(response);
        String action = action(request);
        if ("check".equals(action)) {
            checkUsername(request, response);
            return;
        }
        if (UserSession.isLoggedIn(request)) {
            response.getWriter().write("{\"loggedIn\":true,\"userId\":" + UserSession.getUserId(request)
                    + ",\"nickname\":\"" + escape(UserSession.getNickname(request)) + "\"}");
        } else {
            response.getWriter().write("{\"loggedIn\":false}");
        }
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
        configureResponse(response);
        request.setCharacterEncoding("UTF-8");
        String action = action(request);
        if ("register".equals(action)) {
            register(request, response);
        } else {
            login(request, response);
        }
    }

    @Override
    protected void doDelete(HttpServletRequest request, HttpServletResponse response) throws IOException {
        configureResponse(response);
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.removeAttribute("userId");
            session.removeAttribute("nickname");
        }
        response.getWriter().write("{\"success\":true}");
    }

    @Override
    protected void doOptions(HttpServletRequest request, HttpServletResponse response) {
        configureResponse(response);
        response.setStatus(HttpServletResponse.SC_NO_CONTENT);
    }

    private void checkUsername(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String username = trim(request.getParameter("username"));
        String validation = validateUsername(username);
        if (validation != null) {
            response.getWriter().write("{\"valid\":false,\"exists\":false,\"message\":\"" + escape(validation) + "\"}");
            return;
        }
        try (Connection conn = Database.getConnection(); PreparedStatement stmt = conn.prepareStatement(
                "SELECT id FROM users WHERE username = ?")) {
            stmt.setString(1, username);
            try (ResultSet rs = stmt.executeQuery()) {
                boolean exists = rs.next();
                String message = exists ? "用户名已存在" : "用户名可用";
                response.getWriter().write("{\"valid\":" + !exists + ",\"exists\":" + exists
                        + ",\"message\":\"" + escape(message) + "\"}");
            }
        } catch (Exception ex) {
            sendError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "检查用户名失败：" + ex.getMessage());
        }
    }

    private void register(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String username = trim(request.getParameter("username"));
        String password = trim(request.getParameter("password"));
        String nickname = trim(request.getParameter("nickname"));
        String phone = trim(request.getParameter("phone"));
        String validation = validateUsername(username);
        if (validation != null) {
            sendError(response, HttpServletResponse.SC_BAD_REQUEST, validation);
            return;
        }
        if (password.length() < 6) {
            sendError(response, HttpServletResponse.SC_BAD_REQUEST, "密码至少 6 位");
            return;
        }
        if (nickname.isEmpty()) {
            nickname = username;
        }

        try (Connection conn = Database.getConnection()) {
            if (usernameExists(conn, username)) {
                sendError(response, HttpServletResponse.SC_CONFLICT, "用户名已存在");
                return;
            }
            try (PreparedStatement stmt = conn.prepareStatement(
                    "INSERT INTO users (username, password_hash, nickname, phone, role, status) "
                            + "VALUES (?, SHA2(?, 256), ?, ?, 'USER', 'ACTIVE')",
                    Statement.RETURN_GENERATED_KEYS)) {
                stmt.setString(1, username);
                stmt.setString(2, password);
                stmt.setString(3, nickname);
                stmt.setString(4, phone);
                stmt.executeUpdate();
                try (ResultSet keys = stmt.getGeneratedKeys()) {
                    keys.next();
                    signIn(request, keys.getInt(1), nickname);
                    response.setStatus(HttpServletResponse.SC_CREATED);
                    response.getWriter().write("{\"success\":true,\"nickname\":\"" + escape(nickname) + "\"}");
                }
            }
        } catch (Exception ex) {
            sendError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "注册失败：" + ex.getMessage());
        }
    }

    private void login(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String username = trim(request.getParameter("username"));
        String password = trim(request.getParameter("password"));
        if (username.isEmpty() || password.isEmpty()) {
            sendError(response, HttpServletResponse.SC_BAD_REQUEST, "请输入用户名和密码");
            return;
        }
        try (Connection conn = Database.getConnection(); PreparedStatement stmt = conn.prepareStatement(
                "SELECT id, nickname FROM users WHERE username = ? AND password_hash = SHA2(?, 256) "
                        + "AND role = 'USER' AND status = 'ACTIVE'")) {
            stmt.setString(1, username);
            stmt.setString(2, password);
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) {
                    sendError(response, HttpServletResponse.SC_UNAUTHORIZED, "用户名或密码错误");
                    return;
                }
                signIn(request, rs.getInt("id"), rs.getString("nickname"));
                response.getWriter().write("{\"success\":true,\"nickname\":\"" + escape(rs.getString("nickname")) + "\"}");
            }
        } catch (Exception ex) {
            sendError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "登录失败：" + ex.getMessage());
        }
    }

    private boolean usernameExists(Connection conn, String username) throws Exception {
        try (PreparedStatement stmt = conn.prepareStatement("SELECT id FROM users WHERE username = ?")) {
            stmt.setString(1, username);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next();
            }
        }
    }

    private void signIn(HttpServletRequest request, int userId, String nickname) {
        HttpSession session = request.getSession(true);
        session.setAttribute("userId", userId);
        session.setAttribute("nickname", nickname);
    }

    private String action(HttpServletRequest request) {
        String path = request.getPathInfo();
        if (path == null || "/".equals(path)) {
            return "";
        }
        return path.substring(1);
    }

    private String validateUsername(String username) {
        if (username.isEmpty()) {
            return "请输入用户名";
        }
        if (!username.matches("[A-Za-z0-9_]{3,20}")) {
            return "用户名需为 3-20 位字母、数字或下划线";
        }
        return null;
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private void configureResponse(HttpServletResponse response) {
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        response.setHeader("Access-Control-Allow-Origin", "*");
        response.setHeader("Access-Control-Allow-Methods", "GET,POST,DELETE,OPTIONS");
        response.setHeader("Access-Control-Allow-Headers", "Content-Type");
    }

    private void sendError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.getWriter().write("{\"error\":\"" + escape(message) + "\"}");
    }

    private String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r");
    }
}
