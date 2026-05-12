package com.example.market;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@WebServlet("/api/messages/*")
public class MessageServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        configureResponse(response);
        Integer userId = requireUser(request, response);
        if (userId == null) {
            return;
        }
        try (Connection conn = Database.getConnection(); PreparedStatement stmt = conn.prepareStatement(
                "SELECT m.*, "
                        + "su.nickname AS sender_name, ru.nickname AS receiver_name, "
                        + "p.title AS product_title, p.image_url AS product_image "
                        + "FROM messages m "
                        + "JOIN users su ON m.sender_id = su.id "
                        + "JOIN users ru ON m.receiver_id = ru.id "
                        + "LEFT JOIN products p ON m.product_id = p.id "
                        + "WHERE m.sender_id = ? OR m.receiver_id = ? "
                        + "ORDER BY m.created_at DESC")) {
            stmt.setInt(1, userId);
            stmt.setInt(2, userId);
            try (ResultSet rs = stmt.executeQuery()) {
                List<String> items = new ArrayList<>();
                while (rs.next()) {
                    items.add(messageToJson(rs, userId));
                }
                response.getWriter().write("{\"messages\":" + items.stream().collect(Collectors.joining(",", "[", "]")) + "}");
            }
        } catch (Exception ex) {
            sendError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "加载消息失败：" + ex.getMessage());
        }
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
        configureResponse(response);
        request.setCharacterEncoding("UTF-8");
        Integer userId = requireUser(request, response);
        if (userId == null) {
            return;
        }
        String action = trim(request.getParameter("action"));
        if ("read".equals(action)) {
            markRead(request, response, userId);
            return;
        }
        sendMessage(request, response, userId);
    }

    @Override
    protected void doOptions(HttpServletRequest request, HttpServletResponse response) {
        configureResponse(response);
        response.setStatus(HttpServletResponse.SC_NO_CONTENT);
    }

    private void sendMessage(HttpServletRequest request, HttpServletResponse response, int senderId) throws IOException {
        int receiverId = parseInt(request.getParameter("receiverId"), 0);
        int productId = parseInt(request.getParameter("productId"), 0);
        String content = trim(request.getParameter("content"));
        if (receiverId <= 0) {
            sendError(response, HttpServletResponse.SC_BAD_REQUEST, "缺少接收人");
            return;
        }
        if (receiverId == senderId) {
            sendError(response, HttpServletResponse.SC_BAD_REQUEST, "不能给自己发送消息");
            return;
        }
        if (content.isEmpty()) {
            sendError(response, HttpServletResponse.SC_BAD_REQUEST, "请输入消息内容");
            return;
        }
        try (Connection conn = Database.getConnection(); PreparedStatement stmt = conn.prepareStatement(
                "INSERT INTO messages (sender_id, receiver_id, product_id, content) VALUES (?, ?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            stmt.setInt(1, senderId);
            stmt.setInt(2, receiverId);
            if (productId > 0) {
                stmt.setInt(3, productId);
            } else {
                stmt.setNull(3, java.sql.Types.INTEGER);
            }
            stmt.setString(4, content);
            stmt.executeUpdate();
            response.setStatus(HttpServletResponse.SC_CREATED);
            response.getWriter().write("{\"success\":true,\"message\":\"消息已发送\"}");
        } catch (Exception ex) {
            sendError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "发送消息失败：" + ex.getMessage());
        }
    }

    private void markRead(HttpServletRequest request, HttpServletResponse response, int userId) throws IOException {
        int messageId = parseInt(request.getParameter("messageId"), 0);
        if (messageId <= 0) {
            sendError(response, HttpServletResponse.SC_BAD_REQUEST, "缺少消息编号");
            return;
        }
        try (Connection conn = Database.getConnection(); PreparedStatement stmt = conn.prepareStatement(
                "UPDATE messages SET is_read = 1 WHERE id = ? AND receiver_id = ?")) {
            stmt.setInt(1, messageId);
            stmt.setInt(2, userId);
            stmt.executeUpdate();
            response.getWriter().write("{\"success\":true}");
        } catch (Exception ex) {
            sendError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "标记已读失败：" + ex.getMessage());
        }
    }

    private String messageToJson(ResultSet rs, int currentUserId) throws Exception {
        int senderId = rs.getInt("sender_id");
        int receiverId = rs.getInt("receiver_id");
        boolean incoming = receiverId == currentUserId;
        return "{"
                + "\"id\":" + rs.getInt("id")
                + ",\"senderId\":" + senderId
                + ",\"receiverId\":" + receiverId
                + ",\"productId\":" + rs.getInt("product_id")
                + ",\"senderName\":\"" + escape(rs.getString("sender_name")) + "\""
                + ",\"receiverName\":\"" + escape(rs.getString("receiver_name")) + "\""
                + ",\"productTitle\":\"" + escape(rs.getString("product_title")) + "\""
                + ",\"productImage\":\"" + escape(rs.getString("product_image")) + "\""
                + ",\"content\":\"" + escape(rs.getString("content")) + "\""
                + ",\"incoming\":" + incoming
                + ",\"isRead\":" + rs.getBoolean("is_read")
                + ",\"createdAt\":\"" + escape(String.valueOf(rs.getTimestamp("created_at")).replace(".0", "")) + "\""
                + "}";
    }

    private Integer requireUser(HttpServletRequest request, HttpServletResponse response) throws IOException {
        Integer userId = UserSession.getUserId(request);
        if (userId == null) {
            sendError(response, HttpServletResponse.SC_UNAUTHORIZED, "请先登录");
        }
        return userId;
    }

    private int parseInt(String value, int fallback) {
        try {
            return Integer.parseInt(value);
        } catch (Exception ex) {
            return fallback;
        }
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private void configureResponse(HttpServletResponse response) {
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        response.setHeader("Access-Control-Allow-Origin", "*");
        response.setHeader("Access-Control-Allow-Methods", "GET,POST,OPTIONS");
        response.setHeader("Access-Control-Allow-Headers", "Content-Type");
    }

    private void sendError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.getWriter().write("{\"error\":\"" + escape(message) + "\"}");
    }

    private String escape(String value) {
        if (value == null || "null".equals(value)) {
            return "";
        }
        return value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\b", "\\b")
                .replace("\f", "\\f")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }
}
