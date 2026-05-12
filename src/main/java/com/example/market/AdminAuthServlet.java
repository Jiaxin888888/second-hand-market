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
// 处理管理员认证的 Servlet
@WebServlet("/api/admin/auth")
public class AdminAuthServlet extends HttpServlet {
    @Override// 获取管理员登录状态
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        configureResponse(response);// 统一配置响应（跨域、编码
         // 判断是否是已登录的管理员
        if (AdminSession.isAdmin(request)) {
            response.getWriter().write("{\"loggedIn\":true,\"adminName\":\"" + escape(AdminSession.getAdminName(request)) + "\"}");
        } else {
            // 未登录：返回未登录状态
            response.getWriter().write("{\"loggedIn\":false}");
        }
    }

    // 管理员登录：验证账号密码，创建会话
    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
        configureResponse(response);
        request.setCharacterEncoding("UTF-8");
        // 获取前端传入的账号、密码参数
        String username = request.getParameter("username");
        String password = request.getParameter("password");
        // 参数为空校验
        if (username == null || password == null) {
            sendError(response, HttpServletResponse.SC_BAD_REQUEST, "请输入账号和密码");
            return;
        }
        // 查询数据库验证管理员账号密码（使用 SHA-256 哈希）
        try (Connection conn = Database.getConnection(); PreparedStatement stmt = conn.prepareStatement(
                "SELECT id, nickname FROM users WHERE username = ? AND password_hash = SHA2(?, 256) AND role = 'ADMIN' AND status = 'ACTIVE'")) {
            stmt.setString(1, username.trim());
            stmt.setString(2, password);
            // 执行查询并处理结果
            try (ResultSet rs = stmt.executeQuery()) {
                // 没有查询到数据 = 账号/密码错误
                if (!rs.next()) {
                    sendError(response, HttpServletResponse.SC_UNAUTHORIZED, "管理员账号或密码错误");
                    return;
                }
                // 登录成功：创建 Session 会话，保存管理员信息
                HttpSession session = request.getSession(true);
                session.setAttribute("adminId", rs.getInt("id"));
                session.setAttribute("adminName", rs.getString("nickname"));
                // 返回登录成功信息
                response.getWriter().write("{\"success\":true,\"adminName\":\"" + escape(rs.getString("nickname")) + "\"}");
            }
        } catch (Exception ex) {
            // 处理数据库连接或查询异常
            sendError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "登录失败：" + ex.getMessage());
        }
    }

    // 管理员退出登录：销毁会话
    @Override
    protected void doDelete(HttpServletRequest request, HttpServletResponse response) throws IOException {
        configureResponse(response);
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        response.getWriter().write("{\"success\":true}");
    }

    @Override
    protected void doOptions(HttpServletRequest request, HttpServletResponse response) {
        configureResponse(response);
        response.setStatus(HttpServletResponse.SC_NO_CONTENT);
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
        return value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r");
    }
}
