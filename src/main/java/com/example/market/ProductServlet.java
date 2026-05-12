package com.example.market;

import javax.servlet.ServletException;
import javax.servlet.annotation.MultipartConfig;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.Part;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URLDecoder;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@WebServlet("/api/products/*")
@MultipartConfig(
        fileSizeThreshold = 1024 * 1024,
        maxFileSize = 5 * 1024 * 1024,
        maxRequestSize = 8 * 1024 * 1024
)
public class ProductServlet extends HttpServlet {
    private final ProductStore store = ProductStore.getInstance();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        configureResponse(response);
        Integer id = readPathId(request);
        if (id != null) {
            Optional<Product> product = store.findById(id);
            if (product.isPresent()) {
                response.getWriter().write(productToJson(product.get()));
            } else {
                sendError(response, HttpServletResponse.SC_NOT_FOUND, "商品不存在");
            }
            return;
        }

        List<Product> products = store.find(
                request.getParameter("keyword"),
                request.getParameter("category"),
                parseDecimal(request.getParameter("minPrice")),
                parseDecimal(request.getParameter("maxPrice"))
        );

        response.getWriter().write("{\"products\":" + productsToJson(products) + ",\"stats\":" + statsToJson(products) + "}");
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException, ServletException {
        configureResponse(response);
        Integer userId = UserSession.getUserId(request);
        if (userId == null) {
            sendError(response, HttpServletResponse.SC_UNAUTHORIZED, "请先登录后再发布商品");
            return;
        }
        try {
            Product product = store.create(productFromRequest(request), userId);
            response.setStatus(HttpServletResponse.SC_CREATED);
            response.getWriter().write(productToJson(product));
        } catch (IllegalArgumentException ex) {
            sendError(response, HttpServletResponse.SC_BAD_REQUEST, ex.getMessage());
        }
    }

    @Override
    protected void doPut(HttpServletRequest request, HttpServletResponse response) throws IOException, ServletException {
        configureResponse(response);
        Integer id = readPathId(request);
        if (id == null) {
            sendError(response, HttpServletResponse.SC_BAD_REQUEST, "缺少商品编号");
            return;
        }
        try {
            Optional<Product> updated = store.update(id, productFromRequest(request));
            if (updated.isPresent()) {
                response.getWriter().write(productToJson(updated.get()));
            } else {
                sendError(response, HttpServletResponse.SC_NOT_FOUND, "商品不存在");
            }
        } catch (IllegalArgumentException ex) {
            sendError(response, HttpServletResponse.SC_BAD_REQUEST, ex.getMessage());
        }
    }

    @Override
    protected void doDelete(HttpServletRequest request, HttpServletResponse response) throws IOException {
        configureResponse(response);
        Integer id = readPathId(request);
        if (id == null) {
            sendError(response, HttpServletResponse.SC_BAD_REQUEST, "缺少商品编号");
            return;
        }
        if (store.delete(id)) {
            response.getWriter().write("{\"success\":true}");
        } else {
            sendError(response, HttpServletResponse.SC_NOT_FOUND, "商品不存在");
        }
    }

    @Override
    protected void doOptions(HttpServletRequest request, HttpServletResponse response) {
        configureResponse(response);
        response.setStatus(HttpServletResponse.SC_NO_CONTENT);
    }

    private Product productFromRequest(HttpServletRequest request) throws IOException, ServletException {
        Map<String, String> params = readFormParams(request);
        String title = require(params, "title", "请输入商品名称");
        String category = require(params, "category", "请选择商品分类");
        BigDecimal price = parseDecimal(require(params, "price", "请输入价格"));
        if (price == null || price.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("价格必须是大于等于 0 的数字");
        }

        Product product = new Product();
        product.setTitle(title);
        product.setCategory(category);
        product.setPrice(price);
        product.setConditionLevel(defaultText(params.get("conditionLevel"), "八成新"));
        product.setContact(require(params, "contact", "请输入联系方式"));
        product.setLocation(defaultText(params.get("location"), "同城交易"));
        product.setImageUrl(defaultText(params.get("imageUrl"),
                "https://images.unsplash.com/photo-1607082348824-0a96f2a4b9da?auto=format&fit=crop&w=900&q=80"));
        product.setDescription(defaultText(params.get("description"), "卖家暂未填写详细说明。"));
        return product;
    }

    private Map<String, String> readFormParams(HttpServletRequest request) throws IOException, ServletException {
        request.setCharacterEncoding("UTF-8");
        Map<String, String> params = new LinkedHashMap<>();
        String contentType = request.getContentType();
        if (contentType != null && contentType.toLowerCase().startsWith("multipart/form-data")) {
            for (Part part : request.getParts()) {
                if (part.getName() == null) {
                    continue;
                }
                if ("imageFile".equals(part.getName()) && part.getSize() > 0) {
                    params.put("imageUrl", saveUploadedImage(request, part));
                } else if (part.getSubmittedFileName() == null) {
                    params.put(part.getName(), readPartText(part));
                }
            }
            return params;
        }
        if (contentType != null && contentType.contains("application/x-www-form-urlencoded")) {
            request.getParameterMap().forEach((key, values) -> {
                if (values.length > 0) {
                    params.put(key, values[0]);
                }
            });
            if (!params.isEmpty()) {
                return params;
            }
        }

        String body;
        try (BufferedReader reader = request.getReader()) {
            body = reader.lines().collect(Collectors.joining("&"));
        }
        if (body == null || body.trim().isEmpty()) {
            return params;
        }
        for (String pair : body.split("&")) {
            String[] parts = pair.split("=", 2);
            String key = decode(parts[0]);
            String value = parts.length > 1 ? decode(parts[1]) : "";
            params.put(key, value);
        }
        return params;
    }

    private String saveUploadedImage(HttpServletRequest request, Part part) throws IOException {
        String submittedName = Paths.get(part.getSubmittedFileName()).getFileName().toString();
        String lowerName = submittedName.toLowerCase();
        if (!(lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg")
                || lowerName.endsWith(".png") || lowerName.endsWith(".gif")
                || lowerName.endsWith(".webp"))) {
            throw new IllegalArgumentException("图片仅支持 jpg、png、gif、webp 格式");
        }

        String uploadPath = request.getServletContext().getRealPath("/uploads");
        if (uploadPath == null) {
            throw new IllegalArgumentException("当前服务器不支持保存上传文件");
        }
        java.io.File uploadDir = new java.io.File(uploadPath);
        if (!uploadDir.exists() && !uploadDir.mkdirs()) {
            throw new IllegalArgumentException("创建图片上传目录失败");
        }

        String extension = lowerName.substring(lowerName.lastIndexOf("."));
        String fileName = System.currentTimeMillis() + "-" + Math.abs(submittedName.hashCode()) + extension;
        part.write(new java.io.File(uploadDir, fileName).getAbsolutePath());
        return "uploads/" + fileName;
    }

    private String readPartText(Part part) throws IOException {
        try (BufferedReader reader = new BufferedReader(new java.io.InputStreamReader(part.getInputStream(), "UTF-8"))) {
            return reader.lines().collect(Collectors.joining("\n"));
        }
    }

    private String statsToJson(List<Product> products) {
        Map<String, Long> categories = products.stream().collect(Collectors.groupingBy(
                Product::getCategory, LinkedHashMap::new, Collectors.counting()));
        int[] buckets = new int[6];
        for (Product product : products) {
            BigDecimal price = product.getPrice();
            if (price.compareTo(new BigDecimal("100")) < 0) {
                buckets[0]++;
            } else if (price.compareTo(new BigDecimal("500")) < 0) {
                buckets[1]++;
            } else if (price.compareTo(new BigDecimal("1000")) < 0) {
                buckets[2]++;
            } else if (price.compareTo(new BigDecimal("2000")) < 0) {
                buckets[3]++;
            } else if (price.compareTo(new BigDecimal("3000")) < 0) {
                buckets[4]++;
            } else {
                buckets[5]++;
            }
        }

        String categoryJson = categories.entrySet().stream()
                .map(entry -> "{\"name\":\"" + escape(entry.getKey()) + "\",\"count\":" + entry.getValue() + "}")
                .collect(Collectors.joining(",", "[", "]"));
        return "{\"categories\":" + categoryJson + ",\"priceBuckets\":["
                + "{\"label\":\"0-99\",\"count\":" + buckets[0] + "},"
                + "{\"label\":\"100-499\",\"count\":" + buckets[1] + "},"
                + "{\"label\":\"500-999\",\"count\":" + buckets[2] + "},"
                + "{\"label\":\"1000-1999\",\"count\":" + buckets[3] + "},"
                + "{\"label\":\"2000-2999\",\"count\":" + buckets[4] + "},"
                + "{\"label\":\"3000+\",\"count\":" + buckets[5] + "}]}";
    }

    private String productsToJson(List<Product> products) {
        return products.stream().map(this::productToJson).collect(Collectors.joining(",", "[", "]"));
    }

    private String productToJson(Product product) {
        return "{"
                + "\"id\":" + product.getId()
                + ",\"title\":\"" + escape(product.getTitle()) + "\""
                + ",\"category\":\"" + escape(product.getCategory()) + "\""
                + ",\"sellerId\":" + product.getSellerId()
                + ",\"price\":" + product.getPrice()
                + ",\"conditionLevel\":\"" + escape(product.getConditionLevel()) + "\""
                + ",\"seller\":\"" + escape(product.getSeller()) + "\""
                + ",\"contact\":\"" + escape(product.getContact()) + "\""
                + ",\"location\":\"" + escape(product.getLocation()) + "\""
                + ",\"imageUrl\":\"" + escape(product.getImageUrl()) + "\""
                + ",\"description\":\"" + escape(product.getDescription()) + "\""
                + ",\"status\":\"" + escape(product.getStatus()) + "\""
                + ",\"createdAt\":\"" + escape(product.getCreatedAtText()) + "\""
                + "}";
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
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        try {
            return new BigDecimal(value.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String require(Map<String, String> params, String key, String message) {
        String value = params.get(key);
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }

    private String defaultText(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }

    private String decode(String value) {
        try {
            return URLDecoder.decode(value, "UTF-8");
        } catch (IOException ex) {
            throw new IllegalArgumentException("参数解码失败", ex);
        }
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

    private void configureResponse(HttpServletResponse response) {
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        response.setHeader("Access-Control-Allow-Origin", "*");
        response.setHeader("Access-Control-Allow-Methods", "GET,POST,PUT,DELETE,OPTIONS");
        response.setHeader("Access-Control-Allow-Headers", "Content-Type");
    }

    private void sendError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.getWriter().write("{\"error\":\"" + escape(message) + "\"}");
    }
}
