package com.example.market;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@WebServlet("/api/user/products/*")
public class UserProductServlet extends HttpServlet {
    private final ProductStore store = ProductStore.getInstance();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        configureResponse(response);
        Integer userId = requireUser(request, response);
        if (userId == null) {
            return;
        }
        List<Product> products = store.findBySeller(userId);
        response.getWriter().write("{\"products\":" + productsToJson(products) + "}");
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException, ServletException {
        configureResponse(response);
        request.setCharacterEncoding("UTF-8");
        Integer userId = requireUser(request, response);
        if (userId == null) {
            return;
        }
        Integer id = readPathId(request);
        if (id == null) {
            sendError(response, HttpServletResponse.SC_BAD_REQUEST, "缺少商品编号");
            return;
        }
        String action = defaultText(request.getParameter("action"), "update");
        boolean changed;
        if ("delete".equals(action)) {
            changed = store.softDeleteByOwner(id, userId, defaultText(request.getParameter("reason"), "用户自行下架"));
            writeChange(response, changed);
        } else if ("restore".equals(action)) {
            changed = store.restoreByOwner(id, userId);
            writeChange(response, changed);
        } else if ("sold".equals(action)) {
            changed = store.markSoldByOwner(id, userId);
            writeChange(response, changed);
        } else if ("update".equals(action)) {
            try {
                Optional<Product> updated = store.updateByOwner(id, userId, productFromRequest(request));
                if (updated.isPresent()) {
                    response.getWriter().write(productToJson(updated.get()));
                } else {
                    sendError(response, HttpServletResponse.SC_NOT_FOUND, "商品不存在或无权操作");
                }
            } catch (IllegalArgumentException ex) {
                sendError(response, HttpServletResponse.SC_BAD_REQUEST, ex.getMessage());
            }
        } else {
            sendError(response, HttpServletResponse.SC_BAD_REQUEST, "未知操作");
        }
    }

    @Override
    protected void doOptions(HttpServletRequest request, HttpServletResponse response) {
        configureResponse(response);
        response.setStatus(HttpServletResponse.SC_NO_CONTENT);
    }

    private Product productFromRequest(HttpServletRequest request) {
        Product product = new Product();
        product.setTitle(require(request.getParameter("title"), "请输入商品名称"));
        product.setCategory(require(request.getParameter("category"), "请选择商品分类"));
        BigDecimal price = parseDecimal(require(request.getParameter("price"), "请输入价格"));
        if (price.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("价格必须大于等于 0");
        }
        product.setPrice(price);
        product.setConditionLevel(defaultText(request.getParameter("conditionLevel"), "八成新"));
        product.setContact(require(request.getParameter("contact"), "请输入联系方式"));
        product.setLocation(defaultText(request.getParameter("location"), "同城交易"));
        product.setImageUrl(defaultText(request.getParameter("imageUrl"), ""));
        product.setDescription(defaultText(request.getParameter("description"), "卖家暂未填写详细说明。"));
        return product;
    }

    private void writeChange(HttpServletResponse response, boolean changed) throws IOException {
        if (changed) {
            response.getWriter().write("{\"success\":true}");
        } else {
            sendError(response, HttpServletResponse.SC_NOT_FOUND, "商品不存在、无权操作或状态未变化");
        }
    }

    private Integer requireUser(HttpServletRequest request, HttpServletResponse response) throws IOException {
        Integer userId = UserSession.getUserId(request);
        if (userId == null) {
            sendError(response, HttpServletResponse.SC_UNAUTHORIZED, "请先登录");
        }
        return userId;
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

    private BigDecimal parseDecimal(String value) {
        try {
            return new BigDecimal(value.trim());
        } catch (Exception ex) {
            throw new IllegalArgumentException("价格格式不正确");
        }
    }

    private String require(String value, String message) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }

    private String defaultText(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }

    private String productsToJson(List<Product> products) {
        return products.stream().map(this::productToJson).collect(Collectors.joining(",", "[", "]"));
    }

    private String productToJson(Product product) {
        return "{"
                + "\"id\":" + product.getId()
                + ",\"title\":\"" + escape(product.getTitle()) + "\""
                + ",\"category\":\"" + escape(product.getCategory()) + "\""
                + ",\"price\":" + product.getPrice()
                + ",\"conditionLevel\":\"" + escape(product.getConditionLevel()) + "\""
                + ",\"contact\":\"" + escape(product.getContact()) + "\""
                + ",\"location\":\"" + escape(product.getLocation()) + "\""
                + ",\"imageUrl\":\"" + escape(product.getImageUrl()) + "\""
                + ",\"description\":\"" + escape(product.getDescription()) + "\""
                + ",\"status\":\"" + escape(product.getStatus()) + "\""
                + ",\"createdAt\":\"" + escape(product.getCreatedAtText()) + "\""
                + "}";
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
