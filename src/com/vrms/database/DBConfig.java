package com.vrms.database;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Loads database settings WITHOUT hard-coding credentials.
 *
 * Lookup order (first match per setting wins):
 *   1. Environment variables  VRMS_DB_URL, VRMS_DB_USER, VRMS_DB_PASSWORD
 *   2. A properties file: the path in env VRMS_CONFIG, else ./config/db.properties,
 *      else ./db.properties   (keys: db.url, db.user, db.password)
 *
 * The real file (config/db.properties) is listed in .gitignore. Only
 * config/db.properties.example is committed.
 */
public final class DBConfig {

    public static final class ConfigException extends Exception {
        public ConfigException(String m) { super(m); }
    }

    private final String url, user, password;

    private DBConfig(String url, String user, String password) {
        this.url = url; this.user = user; this.password = password;
    }

    public String url()      { return url; }
    public String user()     { return user; }
    /** Never log this value. */
    public String password() { return password; }

    public static DBConfig load() throws ConfigException {
        Properties file = new Properties();
        String loadedFrom = null;
        for (String path : candidatePaths()) {
            File f = new File(path);
            if (f.isFile()) {
                try (InputStream in = new FileInputStream(f)) {
                    file.load(in);
                    loadedFrom = f.getPath();
                    break;
                } catch (IOException e) {
                    throw new ConfigException("Could not read configuration file '" + path + "': " + e.getMessage());
                }
            }
        }
        return from(System.getenv(), file, loadedFrom);
    }

    /** Package-visible for unit tests. */
    static DBConfig from(java.util.Map<String, String> env, Properties file, String loadedFrom)
            throws ConfigException {
        String url  = pick(env.get("VRMS_DB_URL"),      file.getProperty("db.url"));
        String user = pick(env.get("VRMS_DB_USER"),     file.getProperty("db.user"));
        String pass = pick(env.get("VRMS_DB_PASSWORD"), file.getProperty("db.password"));

        if (url == null || user == null) {
            throw new ConfigException(
                "Database is not configured.\n\n" +
                "Create 'config/db.properties' (copy config/db.properties.example)\n" +
                "or set the environment variables VRMS_DB_URL, VRMS_DB_USER and VRMS_DB_PASSWORD.\n\n" +
                "Missing: " + (url == null ? "db.url " : "") + (user == null ? "db.user" : ""));
        }
        if (!url.startsWith("jdbc:mysql:"))
            throw new ConfigException("db.url must start with 'jdbc:mysql:' (MySQL is the supported database).");
        return new DBConfig(url, user, pass == null ? "" : pass);
    }

    private static String[] candidatePaths() {
        String custom = System.getenv("VRMS_CONFIG");
        if (custom != null && !custom.trim().isEmpty())
            return new String[] { custom.trim() };
        return new String[] { "config/db.properties", "db.properties" };
    }

    private static String pick(String env, String file) {
        if (env != null && !env.trim().isEmpty()) return env.trim();
        if (file != null && !file.trim().isEmpty()) return file.trim();
        return null;
    }
}
