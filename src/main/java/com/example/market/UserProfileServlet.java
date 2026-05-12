package com.example.market;

import javax.servlet.ServletException;
import javax.servlet.annotation.MultipartConfig;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import javax.servlet.http.Part;
import java.io.File;
import java.io.IOException;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Map;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

@WebServlet("/api/user/profile")
@MultipartConfig(
        fileSizeThreshold = 1024 * 1024,
        maxFileSize = 5 * 1024 * 1024,
        maxRequestSize = 8 * 1024 * 1024
)
public class UserProfileServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        configureResponse(response);
        Integer userId = UserSession.getUserId(request);
        if (userId == null) {
            sendError(response, HttpServletResponse.SC_UNAUTHORIZED, "请先登录");
            return;
        }

        try (Connection conn = Database.getConnection(); PreparedStatement stmt = conn.prepareStatement(
                "SELECT id, username, nickname, phone, email, avatar_url, bio, created_at, updated_at "
                        + "FROM users WHERE id = ? AND role = 'USER'")) {
            stmt.setInt(1, userId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) {
                    sendError(response, HttpServletResponse.SC_NOT_FOUND, "用户不存在");
                    return;
                }
                response.getWriter().write("{\"user\":{"
                        + "\"id\":" + rs.getInt("id")
                        + ",\"username\":\"" + escape(rs.getString("username")) + "\""
                        + ",\"nickname\":\"" + escape(rs.getString("nickname")) + "\""
                        + ",\"phone\":\"" + escape(rs.getString("phone")) + "\""
                        + ",\"email\":\"" + escape(rs.getString("email")) + "\""
                        + ",\"avatarUrl\":\"" + escape(rs.getString("avatar_url")) + "\""
                        + ",\"bio\":\"" + escape(rs.getString("bio")) + "\""
                        + ",\"createdAt\":\"" + escape(String.valueOf(rs.getTimestamp("created_at"))) + "\""
                        + ",\"updatedAt\":\"" + escape(String.valueOf(rs.getTimestamp("updated_at"))) + "\""
                        + "}}");
            }
        } catch (Exception ex) {
            sendError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "加载资料失败：" + ex.getMessage());
        }
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException, ServletException {
        configureResponse(response);
        request.setCharacterEncoding("UTF-8");
        Integer userId = UserSession.getUserId(request);
        if (userId == null) {
            sendError(response, HttpServletResponse.SC_UNAUTHORIZED, "请先登录");
            return;
        }

        Map<String, String> params = readParams(request);
        String nickname = trim(params.get("nickname"));
        String phone = trim(params.get("phone"));
        String email = trim(params.get("email"));
        String avatarUrl = trim(params.get("avatarUrl"));
        String bio = trim(params.get("bio"));
        if (nickname.isEmpty()) {
            sendError(response, HttpServletResponse.SC_BAD_REQUEST, "昵称不能为空");
            return;
        }
        if (!email.isEmpty() && !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            sendError(response, HttpServletResponse.SC_BAD_REQUEST, "邮箱格式不正确");
            return;
        }
        if (bio.length() > 255) {
            sendError(response, HttpServletResponse.SC_BAD_REQUEST, "个人简介最多 255 字");
            return;
        }

        try (Connection conn = Database.getConnection(); PreparedStatement stmt = conn.prepareStatement(
                "UPDATE users SET nickname = ?, phone = ?, email = ?, avatar_url = ?, bio = ? WHERE id = ? AND role = 'USER'")) {
            stmt.setString(1, nickname);
            stmt.setString(2, phone);
            stmt.setString(3, email);
            stmt.setString(4, avatarUrl);
            stmt.setString(5, bio);
            stmt.setInt(6, userId);
            if (stmt.executeUpdate() == 0) {
                sendError(response, HttpServletResponse.SC_NOT_FOUND, "用户不存在");
                return;
            }
            HttpSession session = request.getSession(false);
            if (session != null) {
                session.setAttribute("nickname", nickname);
            }
            response.getWriter().write("{\"success\":true,\"message\":\"资料已保存\",\"nickname\":\"" + escape(nickname) + "\"}");
        } catch (Exception ex) {
            sendError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "保存资料失败：" + ex.getMessage());
        }
    }

    private Map<String, String> readParams(HttpServletRequest request) throws IOException, ServletException {
        Map<String, String> params = new LinkedHashMap<>();
        String contentType = request.getContentType();
        if (contentType != null && contentType.toLowerCase().startsWith("multipart/form-data")) {
            for (Part part : request.getParts()) {
                if ("avatarFile".equals(part.getName()) && part.getSize() > 0) {
                    params.put("avatarUrl", saveAvatar(request, part));
                } else if (part.getSubmittedFileName() == null) {
                    params.put(part.getName(), readPartText(part));
                }
            }
            return params;
        }
        request.getParameterMap().forEach((key, values) -> {
            if (values.length > 0) {
                params.put(key, values[0]);
            }
        });
        return params;
    }

    private String saveAvatar(HttpServletRequest request, Part part) throws IOException {
        String submittedName = Paths.get(part.getSubmittedFileName()).getFileName().toString();
        String lowerName = submittedName.toLowerCase();
        if (!(lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg")
                || lowerName.endsWith(".png") || lowerName.endsWith(".gif")
                || lowerName.endsWith(".webp"))) {
            throw new IllegalArgumentException("头像仅支持 jpg、png、gif、webp 格式");
        }

        String uploadPath = request.getServletContext().getRealPath("/uploads/avatars");
        if (uploadPath == null) {
            throw new IllegalArgumentException("当前服务器不支持保存头像");
        }
        File uploadDir = new File(uploadPath);
        if (!uploadDir.exists() && !uploadDir.mkdirs()) {
            throw new IllegalArgumentException("创建头像上传目录失败");
        }

        String extension = lowerName.substring(lowerName.lastIndexOf("."));
        String fileName = System.currentTimeMillis() + "-" + Math.abs(submittedName.hashCode()) + extension;
        part.write(new File(uploadDir, fileName).getAbsolutePath());
        return "uploads/avatars/" + fileName;
    }

    private String readPartText(Part part) throws IOException {
        try (java.io.BufferedReader reader = new java.io.BufferedReader(new java.io.InputStreamReader(part.getInputStream(), "UTF-8"))) {
            StringBuilder builder = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                if (builder.length() > 0) {
                    builder.append('\n');
                }
                builder.append(line);
            }
            return builder.toString();
        }
    }

    @Override
    protected void doOptions(HttpServletRequest request, HttpServletResponse response) {
        configureResponse(response);
        response.setStatus(HttpServletResponse.SC_NO_CONTENT);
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
                .replace("\n", "\\n")
                .replace("\r", "\\r");
    }
}
