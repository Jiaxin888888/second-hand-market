package com.example.market;

import javax.servlet.ServletContextEvent;
import javax.servlet.ServletContextListener;
import javax.servlet.annotation.WebListener;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

@WebListener
public class AppInitializer implements ServletContextListener {
    @Override
    public void contextInitialized(ServletContextEvent event) {
        Database.init(event.getServletContext());
        try {
            createTables();
            seedData();
        } catch (SQLException ex) {
            throw new IllegalStateException("Database initialization failed", ex);
        }
    }

    private void createTables() throws SQLException {
        try (Connection conn = Database.getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE TABLE IF NOT EXISTS users ("
                    + "id INT PRIMARY KEY AUTO_INCREMENT,"
                    + "username VARCHAR(50) NOT NULL UNIQUE,"
                    + "password_hash VARCHAR(255) NOT NULL,"
                    + "nickname VARCHAR(50),"
                    + "phone VARCHAR(30),"
                    + "email VARCHAR(100),"
                    + "avatar_url VARCHAR(255),"
                    + "bio VARCHAR(255),"
                    + "role VARCHAR(20) NOT NULL DEFAULT 'USER',"
                    + "status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',"
                    + "created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,"
                    + "updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
            addColumnIfMissing(conn, "users", "email", "ALTER TABLE users ADD COLUMN email VARCHAR(100)");
            addColumnIfMissing(conn, "users", "avatar_url", "ALTER TABLE users ADD COLUMN avatar_url VARCHAR(255)");
            addColumnIfMissing(conn, "users", "bio", "ALTER TABLE users ADD COLUMN bio VARCHAR(255)");
            addColumnIfMissing(conn, "users", "updated_at", "ALTER TABLE users ADD COLUMN updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP");

            stmt.execute("CREATE TABLE IF NOT EXISTS categories ("
                    + "id INT PRIMARY KEY AUTO_INCREMENT,"
                    + "name VARCHAR(50) NOT NULL UNIQUE,"
                    + "sort_order INT NOT NULL DEFAULT 0"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");

            stmt.execute("CREATE TABLE IF NOT EXISTS products ("
                    + "id INT PRIMARY KEY AUTO_INCREMENT,"
                    + "title VARCHAR(100) NOT NULL,"
                    + "category_id INT NOT NULL,"
                    + "price DECIMAL(10,2) NOT NULL,"
                    + "condition_level VARCHAR(30),"
                    + "seller_id INT NOT NULL,"
                    + "contact VARCHAR(50),"
                    + "location VARCHAR(100),"
                    + "image_url VARCHAR(255),"
                    + "description TEXT,"
                    + "status VARCHAR(20) NOT NULL DEFAULT 'ON_SALE',"
                    + "deleted_by INT NULL,"
                    + "deleted_at DATETIME NULL,"
                    + "delete_reason VARCHAR(255) NULL,"
                    + "created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,"
                    + "updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,"
                    + "FOREIGN KEY (category_id) REFERENCES categories(id),"
                    + "FOREIGN KEY (seller_id) REFERENCES users(id),"
                    + "FOREIGN KEY (deleted_by) REFERENCES users(id)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");

            stmt.execute("CREATE TABLE IF NOT EXISTS product_images ("
                    + "id INT PRIMARY KEY AUTO_INCREMENT,"
                    + "product_id INT NOT NULL,"
                    + "image_url VARCHAR(255) NOT NULL,"
                    + "sort_order INT NOT NULL DEFAULT 0,"
                    + "created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,"
                    + "FOREIGN KEY (product_id) REFERENCES products(id)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");

            stmt.execute("CREATE TABLE IF NOT EXISTS admin_logs ("
                    + "id INT PRIMARY KEY AUTO_INCREMENT,"
                    + "admin_id INT NOT NULL,"
                    + "action VARCHAR(50) NOT NULL,"
                    + "target_type VARCHAR(50) NOT NULL,"
                    + "target_id INT NOT NULL,"
                    + "detail VARCHAR(255),"
                    + "created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,"
                    + "FOREIGN KEY (admin_id) REFERENCES users(id)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");

            stmt.execute("CREATE TABLE IF NOT EXISTS messages ("
                    + "id INT PRIMARY KEY AUTO_INCREMENT,"
                    + "sender_id INT NOT NULL,"
                    + "receiver_id INT NOT NULL,"
                    + "product_id INT NULL,"
                    + "content TEXT NOT NULL,"
                    + "is_read TINYINT(1) NOT NULL DEFAULT 0,"
                    + "created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,"
                    + "FOREIGN KEY (sender_id) REFERENCES users(id),"
                    + "FOREIGN KEY (receiver_id) REFERENCES users(id),"
                    + "FOREIGN KEY (product_id) REFERENCES products(id)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
        }
    }

    private void addColumnIfMissing(Connection conn, String tableName, String columnName, String alterSql) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement(
                "SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ?")) {
            stmt.setString(1, tableName);
            stmt.setString(2, columnName);
            try (ResultSet rs = stmt.executeQuery()) {
                rs.next();
                if (rs.getInt(1) == 0) {
                    try (Statement alter = conn.createStatement()) {
                        alter.execute(alterSql);
                    }
                }
            }
        }
    }

    private void seedData() throws SQLException {
        try (Connection conn = Database.getConnection()) {
            seedCategories(conn);
            int adminId = ensureUser(conn, "admin", "admin123", "管理员", "", "ADMIN");
            int demoUserId = ensureUser(conn, "demo", "demo123", "演示卖家", "13800010000", "USER");
            if (countRows(conn, "products") == 0) {
                insertProduct(conn, "iPhone 13 128G 午夜色", "数码电子", new BigDecimal("2899"), "九成新", demoUserId,
                        "13800010001", "上海 杨浦",
                        "https://images.unsplash.com/photo-1591337676887-a217a6970a8a?auto=format&fit=crop&w=900&q=80",
                        "自用手机，电池健康 88%，无拆修，附赠透明壳和充电线。");
                insertProduct(conn, "人体工学椅 可调腰托", "家具家居", new BigDecimal("420"), "八成新", demoUserId,
                        "13800010002", "杭州 西湖",
                        "https://images.unsplash.com/photo-1580480055273-228ff5388ef8?auto=format&fit=crop&w=900&q=80",
                        "搬家出闲置，坐垫弹性很好，扶手和靠背可调节。");
                insertProduct(conn, "考研英语真题与词汇书套装", "图书教材", new BigDecimal("68"), "七成新", demoUserId,
                        "13800010004", "北京 海淀",
                        "https://images.unsplash.com/photo-1512820790803-83ca734da794?auto=format&fit=crop&w=900&q=80",
                        "有少量笔记，适合备考阶段刷题和背词。");
            }
            log(conn, adminId, "INIT", "SYSTEM", 0, "应用启动并确认基础数据");
        }
    }

    private void seedCategories(Connection conn) throws SQLException {
        String[] names = {"数码电子", "家具家居", "图书教材", "运动户外", "家用电器", "服饰鞋包", "游戏娱乐"};
        try (PreparedStatement stmt = conn.prepareStatement(
                "INSERT IGNORE INTO categories (name, sort_order) VALUES (?, ?)")) {
            for (int i = 0; i < names.length; i++) {
                stmt.setString(1, names[i]);
                stmt.setInt(2, i + 1);
                stmt.addBatch();
            }
            stmt.executeBatch();
        }
    }

    private int ensureUser(Connection conn, String username, String password, String nickname, String phone, String role) throws SQLException {
        try (PreparedStatement find = conn.prepareStatement("SELECT id FROM users WHERE username = ?")) {
            find.setString(1, username);
            try (ResultSet rs = find.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt("id");
                }
            }
        }
        try (PreparedStatement insert = conn.prepareStatement(
                "INSERT INTO users (username, password_hash, nickname, phone, role) VALUES (?, SHA2(?, 256), ?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            insert.setString(1, username);
            insert.setString(2, password);
            insert.setString(3, nickname);
            insert.setString(4, phone);
            insert.setString(5, role);
            insert.executeUpdate();
            try (ResultSet keys = insert.getGeneratedKeys()) {
                keys.next();
                return keys.getInt(1);
            }
        }
    }

    private int countRows(Connection conn, String table) throws SQLException {
        try (Statement stmt = conn.createStatement(); ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM " + table)) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private void insertProduct(Connection conn, String title, String category, BigDecimal price, String conditionLevel,
                               int sellerId, String contact, String location, String imageUrl, String description) throws SQLException {
        int categoryId = categoryId(conn, category);
        try (PreparedStatement stmt = conn.prepareStatement(
                "INSERT INTO products (title, category_id, price, condition_level, seller_id, contact, location, image_url, description) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            stmt.setString(1, title);
            stmt.setInt(2, categoryId);
            stmt.setBigDecimal(3, price);
            stmt.setString(4, conditionLevel);
            stmt.setInt(5, sellerId);
            stmt.setString(6, contact);
            stmt.setString(7, location);
            stmt.setString(8, imageUrl);
            stmt.setString(9, description);
            stmt.executeUpdate();
        }
    }

    private int categoryId(Connection conn, String category) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement("SELECT id FROM categories WHERE name = ?")) {
            stmt.setString(1, category);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt("id");
                }
            }
        }
        throw new SQLException("Category not found: " + category);
    }

    private void log(Connection conn, int adminId, String action, String targetType, int targetId, String detail) throws SQLException {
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
