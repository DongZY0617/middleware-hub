package com.dzy.mwhub.store;

import com.dzy.mwhub.config.MwhubProperties;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

import java.nio.file.*;
import java.sql.*;
import java.util.*;

@Component
public class SqliteStore {
    private final MwhubProperties props;
    private String jdbcUrl;

    public SqliteStore(MwhubProperties props) { this.props = props; }

    @PostConstruct
    public void init() {
        String path = props.getDbPath();
        if (path == null || path.isBlank()) {
            path = Paths.get(System.getProperty("user.home"), ".mwhub", "mwhub.db").toString();
        }
        try {
            Path p = Paths.get(path);
            if (p.getParent() != null) Files.createDirectories(p.getParent());
            jdbcUrl = "jdbc:sqlite:" + p.toAbsolutePath();
            try (Connection c = conn(); Statement s = c.createStatement()) {
                s.execute("PRAGMA journal_mode=WAL");
                s.execute("CREATE TABLE IF NOT EXISTS audit (id INTEGER PRIMARY KEY AUTOINCREMENT, ts TEXT, actor TEXT, action TEXT, target TEXT, detail TEXT)");
                s.execute("CREATE TABLE IF NOT EXISTS blocks (id INTEGER PRIMARY KEY AUTOINCREMENT, ts TEXT, command TEXT, status TEXT, duration_ms INTEGER, output TEXT)");
            }
        } catch (Exception e) {
            throw new IllegalStateException("SQLite 初始化失败: " + e.getMessage(), e);
        }
    }

    private Connection conn() throws SQLException { return DriverManager.getConnection(jdbcUrl); }

    public void audit(String actor, String action, String target, String detail) {
        try (Connection c = conn(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO audit(ts,actor,action,target,detail) VALUES(?,?,?,?,?)")) {
            ps.setString(1, now()); ps.setString(2, actor); ps.setString(3, action);
            ps.setString(4, target); ps.setString(5, detail == null ? "" : detail);
            ps.executeUpdate();
        } catch (SQLException e) { System.err.println("[sqlite] audit insert failed: " + e.getMessage()); }
    }

    public void block(String command, String status, long durationMs, String output) {
        try (Connection c = conn(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO blocks(ts,command,status,duration_ms,output) VALUES(?,?,?,?,?)")) {
            ps.setString(1, now()); ps.setString(2, command); ps.setString(3, status);
            ps.setLong(4, durationMs); ps.setString(5, output == null ? "" : output);
            ps.executeUpdate();
        } catch (SQLException e) { System.err.println("[sqlite] block insert failed: " + e.getMessage()); }
    }

    public List<Map<String, Object>> latestAudit(int limit) {
        return query("SELECT ts,actor,action,target,detail FROM audit ORDER BY id DESC LIMIT " + clamp(limit),
                rs -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("ts", rs.getString("ts")); m.put("actor", rs.getString("actor"));
                    m.put("action", rs.getString("action")); m.put("target", rs.getString("target"));
                    m.put("detail", rs.getString("detail"));
                    return m;
                });
    }

    public List<Map<String, Object>> latestBlocks(int limit) {
        return query("SELECT ts,command,status,duration_ms,output FROM blocks ORDER BY id DESC LIMIT " + clamp(limit),
                rs -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("ts", rs.getString("ts")); m.put("command", rs.getString("command"));
                    m.put("status", rs.getString("status")); m.put("durationMs", rs.getLong("duration_ms"));
                    m.put("output", rs.getString("output"));
                    return m;
                });
    }

    private <T> List<T> query(String sql, Row<T> row) {
        List<T> out = new ArrayList<>();
        try (Connection c = conn(); Statement s = c.createStatement(); ResultSet rs = s.executeQuery(sql)) {
            while (rs.next()) out.add(row.apply(rs));
        } catch (SQLException e) { System.err.println("[sqlite] query failed: " + e.getMessage()); }
        return out;
    }

    @FunctionalInterface private interface Row<T> { T apply(ResultSet rs) throws SQLException; }
    private int clamp(int n) { return Math.max(1, Math.min(200, n)); }
    private String now() { return new java.text.SimpleDateFormat("HH:mm:ss").format(new java.util.Date()); }
}
