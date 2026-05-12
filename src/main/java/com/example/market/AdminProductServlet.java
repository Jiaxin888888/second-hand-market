package com.example.market;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@WebServlet("/api/admin/products/*")
public class AdminProductServlet extends HttpServlet {
    private final ProductStore store = ProductStore.getInstance();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        configureResponse(response);
        if (!requireAdmin(request, response)) {
            return;
        }
        List<Product> products = store.findForAdmin(request.getParameter("keyword"), defaultText(request.getParameter("status"), "ALL"));
        response.getWriter().write("{\"products\":" + productsToJson(products) + ",\"stats\":" + statsToJson(products) + "}");
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
        configureResponse(response);
        if (!requireAdmin(request, response)) {
            return;
        }
        Integer id = readPathId(request);
        String action = request.getParameter("action");
        int adminId = AdminSession.getAdminId(request);
        boolean changed;
        if (id == null) {
            sendError(response, HttpServletResponse.SC_BAD_REQUEST, "缺少商品编号");
            return;
        }
        if ("delete".equals(action)) {
            changed = store.softDelete(id, adminId, defaultText(request.getParameter("reason"), "管理员删除"));
        } else if ("restore".equals(action)) {
            changed = store.restore(id, adminId);
        } else if ("sold".equals(action)) {
            changed = store.markSold(id, adminId);
        } else {
            sendError(response, HttpServletResponse.SC_BAD_REQUEST, "未知操作");
            return;
        }
        if (changed) {
            response.getWriter().write("{\"success\":true}");
        } else {
            sendError(response, HttpServletResponse.SC_NOT_FOUND, "商品不存在或状态未变化");
        }
    }

    @Override
    protected void doOptions(HttpServletRequest request, HttpServletResponse response) {
        configureResponse(response);
        response.setStatus(HttpServletResponse.SC_NO_CONTENT);
    }

    private boolean requireAdmin(HttpServletRequest request, HttpServletResponse response) throws IOException {
        if (AdminSession.isAdmin(request)) {
            return true;
        }
        sendError(response, HttpServletResponse.SC_UNAUTHORIZED, "请先登录管理员账号");
        return false;
    }

    private String statsToJson(List<Product> products) {
        Map<String, Long> statuses = products.stream().collect(Collectors.groupingBy(
                Product::getStatus, LinkedHashMap::new, Collectors.counting()));
        String statusJson = statuses.entrySet().stream()
                .map(entry -> "{\"name\":\"" + escape(entry.getKey()) + "\",\"count\":" + entry.getValue() + "}")
                .collect(Collectors.joining(",", "[", "]"));
        return "{\"statuses\":" + statusJson + "}";
    }

    private String productsToJson(List<Product> products) {
        return products.stream().map(this::productToJson).collect(Collectors.joining(",", "[", "]"));
    }

    private String productToJson(Product product) {
        return "{"
                + "\"id\":" + product.getId()
                + ",\"title\":\"" + escape(product.getTitle()) + "\""
                + ",\"category\":\"" + escape(product.getCategory()) + "\""
                + ",\"price\":" + safePrice(product.getPrice())
                + ",\"conditionLevel\":\"" + escape(product.getConditionLevel()) + "\""
                + ",\"seller\":\"" + escape(product.getSeller()) + "\""
                + ",\"contact\":\"" + escape(product.getContact()) + "\""
                + ",\"location\":\"" + escape(product.getLocation()) + "\""
                + ",\"imageUrl\":\"" + escape(product.getImageUrl()) + "\""
                + ",\"description\":\"" + escape(product.getDescription()) + "\""
                + ",\"status\":\"" + escape(product.getStatus()) + "\""
                + ",\"deletedByName\":\"" + escape(product.getDeletedByName()) + "\""
                + ",\"deletedAt\":\"" + escape(product.getDeletedAtText()) + "\""
                + ",\"deleteReason\":\"" + escape(product.getDeleteReason()) + "\""
                + ",\"createdAt\":\"" + escape(product.getCreatedAtText()) + "\""
                + "}";
    }

    private String safePrice(BigDecimal price) {
        return price == null ? "0" : price.toPlainString();
    }

    private Integer readPathId(HttpServletRequest request) {
        String pathInfo = request.getPathInfo();
        if (pathInfo == null || "/".equals(pathInfo)) {
            return null;
        }
        try {
            return Integer.parseInt(pathInfo.replace("/", ""));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String defaultText(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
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
        if (value == null) {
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
