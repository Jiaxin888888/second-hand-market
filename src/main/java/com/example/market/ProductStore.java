package com.example.market;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public class ProductStore {
    private static final ProductStore INSTANCE = new ProductStore();

    private ProductStore() {
    }

    public static ProductStore getInstance() {
        return INSTANCE;
    }

    public List<Product> find(String keyword, String category, BigDecimal minPrice, BigDecimal maxPrice) {
        return findInternal(keyword, category, minPrice, maxPrice, "ON_SALE");
    }

    public List<Product> findForAdmin(String keyword, String status) {
        return findInternal(keyword, null, null, null, status);
    }

    public List<Product> findBySeller(int sellerId) {
        String sql = baseSelect() + " WHERE p.seller_id = ? ORDER BY p.created_at DESC";
        try (Connection conn = Database.getConnection(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, sellerId);
            try (ResultSet rs = stmt.executeQuery()) {
                List<Product> products = new ArrayList<>();
                while (rs.next()) {
                    products.add(mapProduct(rs));
                }
                return products;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("查询我的商品失败", ex);
        }
    }

    public Optional<Product> findById(int id) {
        String sql = baseSelect() + " WHERE p.id = ?";
        try (Connection conn = Database.getConnection(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, id);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? Optional.of(mapProduct(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("查询商品失败", ex);
        }
    }

    public Product create(Product product) {
        return create(product, null);
    }

    public Product create(Product product, Integer sellerId) {
        try (Connection conn = Database.getConnection()) {
            int ownerId = sellerId == null ? ensureSeller(conn, product.getSeller(), product.getContact()) : sellerId;
            int categoryId = ensureCategory(conn, product.getCategory());
            try (PreparedStatement stmt = conn.prepareStatement(
                    "INSERT INTO products (title, category_id, price, condition_level, seller_id, contact, location, image_url, description, status) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'ON_SALE')",
                    Statement.RETURN_GENERATED_KEYS)) {
                stmt.setString(1, product.getTitle());
                stmt.setInt(2, categoryId);
                stmt.setBigDecimal(3, product.getPrice());
                stmt.setString(4, product.getConditionLevel());
                stmt.setInt(5, ownerId);
                stmt.setString(6, product.getContact());
                stmt.setString(7, product.getLocation());
                stmt.setString(8, product.getImageUrl());
                stmt.setString(9, product.getDescription());
                stmt.executeUpdate();
                try (ResultSet keys = stmt.getGeneratedKeys()) {
                    keys.next();
                    return findById(keys.getInt(1)).orElse(product);
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("发布商品失败", ex);
        }
    }

    public Optional<Product> update(int id, Product next) {
        return updateInternal(id, null, next);
    }

    public Optional<Product> updateByOwner(int id, int ownerId, Product next) {
        return updateInternal(id, ownerId, next);
    }

    private Optional<Product> updateInternal(int id, Integer ownerId, Product next) {
        try (Connection conn = Database.getConnection()) {
            int categoryId = ensureCategory(conn, next.getCategory());
            String sql = "UPDATE products SET title = ?, category_id = ?, price = ?, condition_level = ?, contact = ?, "
                    + "location = ?, image_url = COALESCE(NULLIF(?, ''), image_url), description = ? WHERE id = ?";
            if (ownerId != null) {
                sql += " AND seller_id = ?";
            }
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                stmt.setString(1, next.getTitle());
                stmt.setInt(2, categoryId);
                stmt.setBigDecimal(3, next.getPrice());
                stmt.setString(4, next.getConditionLevel());
                stmt.setString(5, next.getContact());
                stmt.setString(6, next.getLocation());
                stmt.setString(7, next.getImageUrl());
                stmt.setString(8, next.getDescription());
                stmt.setInt(9, id);
                if (ownerId != null) {
                    stmt.setInt(10, ownerId);
                }
                if (stmt.executeUpdate() == 0) {
                    return Optional.empty();
                }
                return findById(id);
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("更新商品失败", ex);
        }
    }

    public boolean delete(int id) {
        return softDelete(id, null, "用户下架");
    }

    public boolean softDeleteByOwner(int id, int ownerId, String reason) {
        try (Connection conn = Database.getConnection(); PreparedStatement stmt = conn.prepareStatement(
                "UPDATE products SET status = 'DELETED', deleted_by = NULL, deleted_at = NOW(), delete_reason = ? "
                        + "WHERE id = ? AND seller_id = ? AND status <> 'DELETED'")) {
            stmt.setString(1, reason);
            stmt.setInt(2, id);
            stmt.setInt(3, ownerId);
            return stmt.executeUpdate() > 0;
        } catch (SQLException ex) {
            throw new IllegalStateException("下架商品失败", ex);
        }
    }

    public boolean softDelete(int id, Integer adminId, String reason) {
        try (Connection conn = Database.getConnection(); PreparedStatement stmt = conn.prepareStatement(
                "UPDATE products SET status = 'DELETED', deleted_by = ?, deleted_at = NOW(), delete_reason = ? WHERE id = ? AND status <> 'DELETED'")) {
            if (adminId == null) {
                stmt.setNull(1, Types.INTEGER);
            } else {
                stmt.setInt(1, adminId);
            }
            stmt.setString(2, reason);
            stmt.setInt(3, id);
            boolean changed = stmt.executeUpdate() > 0;
            if (changed && adminId != null) {
                logAdmin(conn, adminId, "DELETE_PRODUCT", "PRODUCT", id, reason);
            }
            return changed;
        } catch (SQLException ex) {
            throw new IllegalStateException("删除商品失败", ex);
        }
    }

    public boolean restore(int id, int adminId) {
        try (Connection conn = Database.getConnection(); PreparedStatement stmt = conn.prepareStatement(
                "UPDATE products SET status = 'ON_SALE', deleted_by = NULL, deleted_at = NULL, delete_reason = NULL WHERE id = ?")) {
            stmt.setInt(1, id);
            boolean changed = stmt.executeUpdate() > 0;
            if (changed) {
                logAdmin(conn, adminId, "RESTORE_PRODUCT", "PRODUCT", id, "恢复商品");
            }
            return changed;
        } catch (SQLException ex) {
            throw new IllegalStateException("恢复商品失败", ex);
        }
    }

    public boolean restoreByOwner(int id, int ownerId) {
        try (Connection conn = Database.getConnection(); PreparedStatement stmt = conn.prepareStatement(
                "UPDATE products SET status = 'ON_SALE', deleted_by = NULL, deleted_at = NULL, delete_reason = NULL "
                        + "WHERE id = ? AND seller_id = ?")) {
            stmt.setInt(1, id);
            stmt.setInt(2, ownerId);
            return stmt.executeUpdate() > 0;
        } catch (SQLException ex) {
            throw new IllegalStateException("恢复商品失败", ex);
        }
    }

    public boolean markSold(int id, int adminId) {
        try (Connection conn = Database.getConnection(); PreparedStatement stmt = conn.prepareStatement(
                "UPDATE products SET status = 'SOLD' WHERE id = ?")) {
            stmt.setInt(1, id);
            boolean changed = stmt.executeUpdate() > 0;
            if (changed) {
                logAdmin(conn, adminId, "MARK_SOLD", "PRODUCT", id, "标记已售");
            }
            return changed;
        } catch (SQLException ex) {
            throw new IllegalStateException("标记已售失败", ex);
        }
    }

    public boolean markSoldByOwner(int id, int ownerId) {
        try (Connection conn = Database.getConnection(); PreparedStatement stmt = conn.prepareStatement(
                "UPDATE products SET status = 'SOLD' WHERE id = ? AND seller_id = ?")) {
            stmt.setInt(1, id);
            stmt.setInt(2, ownerId);
            return stmt.executeUpdate() > 0;
        } catch (SQLException ex) {
            throw new IllegalStateException("标记已售失败", ex);
        }
    }

    private List<Product> findInternal(String keyword, String category, BigDecimal minPrice, BigDecimal maxPrice, String status) {
        StringBuilder sql = new StringBuilder(baseSelect()).append(" WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
        if (status != null && !"ALL".equals(status)) {
            sql.append(" AND p.status = ?");
            params.add(status);
        }
        if (keyword != null && !keyword.trim().isEmpty()) {
            sql.append(" AND (LOWER(p.title) LIKE ? OR LOWER(p.description) LIKE ? OR LOWER(u.nickname) LIKE ?)");
            String value = "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
            params.add(value);
            params.add(value);
            params.add(value);
        }
        if (category != null && !category.trim().isEmpty() && !"全部".equals(category)) {
            sql.append(" AND c.name = ?");
            params.add(category.trim());
        }
        if (minPrice != null) {
            sql.append(" AND p.price >= ?");
            params.add(minPrice);
        }
        if (maxPrice != null) {
            sql.append(" AND p.price <= ?");
            params.add(maxPrice);
        }
        sql.append(" ORDER BY p.created_at DESC");

        try (Connection conn = Database.getConnection(); PreparedStatement stmt = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                stmt.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = stmt.executeQuery()) {
                List<Product> products = new ArrayList<>();
                while (rs.next()) {
                    products.add(mapProduct(rs));
                }
                return products;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("查询商品失败", ex);
        }
    }

    private String baseSelect() {
        return "SELECT p.*, c.name AS category_name, u.nickname AS seller_name, du.nickname AS deleted_by_name "
                + "FROM products p "
                + "JOIN categories c ON p.category_id = c.id "
                + "JOIN users u ON p.seller_id = u.id "
                + "LEFT JOIN users du ON p.deleted_by = du.id";
    }

    private Product mapProduct(ResultSet rs) throws SQLException {
        Product product = new Product();
        product.setId(rs.getInt("id"));
        product.setTitle(rs.getString("title"));
        product.setCategoryId(rs.getInt("category_id"));
        product.setCategory(rs.getString("category_name"));
        product.setPrice(rs.getBigDecimal("price"));
        product.setConditionLevel(rs.getString("condition_level"));
        product.setSellerId(rs.getInt("seller_id"));
        product.setSeller(rs.getString("seller_name"));
        product.setContact(rs.getString("contact"));
        product.setLocation(rs.getString("location"));
        product.setImageUrl(rs.getString("image_url"));
        product.setDescription(rs.getString("description"));
        product.setStatus(rs.getString("status"));
        int deletedBy = rs.getInt("deleted_by");
        product.setDeletedBy(rs.wasNull() ? null : deletedBy);
        product.setDeletedByName(rs.getString("deleted_by_name"));
        product.setDeleteReason(rs.getString("delete_reason"));
        product.setCreatedAt(toLocalDateTime(rs.getTimestamp("created_at")));
        product.setDeletedAt(toLocalDateTime(rs.getTimestamp("deleted_at")));
        return product;
    }

    private LocalDateTime toLocalDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }

    private int ensureSeller(Connection conn, String seller, String contact) throws SQLException {
        String username = "seller_" + Math.abs((seller + contact).hashCode());
        try (PreparedStatement find = conn.prepareStatement("SELECT id FROM users WHERE username = ?")) {
            find.setString(1, username);
            try (ResultSet rs = find.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt("id");
                }
            }
        }
        try (PreparedStatement insert = conn.prepareStatement(
                "INSERT INTO users (username, password_hash, nickname, phone, role) VALUES (?, SHA2('', 256), ?, ?, 'USER')",
                Statement.RETURN_GENERATED_KEYS)) {
            insert.setString(1, username);
            insert.setString(2, seller);
            insert.setString(3, contact);
            insert.executeUpdate();
            try (ResultSet keys = insert.getGeneratedKeys()) {
                keys.next();
                return keys.getInt(1);
            }
        }
    }

    private int ensureCategory(Connection conn, String category) throws SQLException {
        try (PreparedStatement find = conn.prepareStatement("SELECT id FROM categories WHERE name = ?")) {
            find.setString(1, category);
            try (ResultSet rs = find.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt("id");
                }
            }
        }
        try (PreparedStatement insert = conn.prepareStatement(
                "INSERT INTO categories (name, sort_order) VALUES (?, 99)", Statement.RETURN_GENERATED_KEYS)) {
            insert.setString(1, category);
            insert.executeUpdate();
            try (ResultSet keys = insert.getGeneratedKeys()) {
                keys.next();
                return keys.getInt(1);
            }
        }
    }

    private void logAdmin(Connection conn, int adminId, String action, String targetType, int targetId, String detail) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement(
                "INSERT INTO admin_logs (admin_id, action, target_type, target_id, detail) VALUES (?, ?, ?, ?, ?)")) {
            stmt.setInt(1, adminId);
            stmt.setString(2, action);
            stmt.setString(3, targetType);
            stmt.setInt(4, targetId);
            stmt.setString(5, detail);
            stmt.executeUpdate();
        }
    }
}
