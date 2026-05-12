package com.example.market;

import javax.servlet.ServletContext;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class Database {
    private static String url;
    private static String user;
    private static String password;

    private Database() {
    }

    public static void init(ServletContext context) {
        url = context.getInitParameter("db.url");
        user = context.getInitParameter("db.user");
        password = context.getInitParameter("db.password");
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException ex) {
            throw new IllegalStateException("MySQL driver not found", ex);
        }
    }

    public static Connection getConnection() throws SQLException {
        if (url == null) {
            throw new IllegalStateException("Database is not initialized");
        }
        return DriverManager.getConnection(url, user, password);
    }
}
