package com.vrms.database;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Opens a NEW connection per call. Callers must close it
 * (use try-with-resources) — this keeps transactions isolated from each other.
 * Credentials come from DBConfig (environment variables / local properties file).
 */
public class DBConnection {

    private static DBConfig config;

    public static synchronized Connection getConnection() throws SQLException {
        try {
            if (config == null) config = DBConfig.load();
            Class.forName("com.mysql.cj.jdbc.Driver");
            Connection c = DriverManager.getConnection(config.url(), config.user(), config.password());
            c.setAutoCommit(true);
            return c;
        } catch (DBConfig.ConfigException e) {
            throw new SQLException(e.getMessage());
        } catch (ClassNotFoundException e) {
            throw new SQLException("MySQL JDBC driver not found.\n" +
                    "Make sure lib/mysql-connector-j-8.0.33.jar is on the classpath (see README).");
        } catch (SQLException e) {
            String msg = String.valueOf(e.getMessage());
            if (msg.contains("Access denied"))
                throw new SQLException("Database login failed.\nCheck db.user / db.password in config/db.properties.");
            if (msg.contains("Unknown database"))
                throw new SQLException("The database was not found.\nRun sql/vrms_database.sql first (see README).");
            if (msg.contains("Communications link failure") || msg.contains("Connection refused"))
                throw new SQLException("Cannot reach the MySQL server.\nMake sure MySQL is running and db.url is correct.");
            throw new SQLException("Database error: " + msg);
        }
    }

    /** Used at app start-up. Returns null if OK, otherwise a user-friendly error message. */
    public static String checkConnection() {
        try (Connection c = getConnection()) {
            return null;
        } catch (SQLException e) {
            return e.getMessage();
        }
    }

    public static boolean testConnection() { return checkConnection() == null; }

    /** Kept for API compatibility; connections are now closed by the callers. */
    public static void closeConnection() { }

    /** Test hook. */
    static synchronized void resetConfigForTests() { config = null; }
}
