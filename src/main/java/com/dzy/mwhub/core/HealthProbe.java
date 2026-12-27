package com.dzy.mwhub.core;

import com.dzy.mwhub.config.MwhubProperties;
import com.dzy.mwhub.model.Descriptor;
import org.springframework.stereotype.Component;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

@Component
public class HealthProbe {
    private final MwhubProperties props;

    public HealthProbe(MwhubProperties props) { this.props = props; }

    public Result probe(Descriptor d) {
        long deadline = System.currentTimeMillis() + props.getHealthTimeoutMs();
        String last = "unknown";
        int attempts = Math.max(1, props.getHealthRetries());
        for (int i = 0; i < attempts; i++) {
            last = once(d);
            if (last == null) return new Result(true, describe(d), System.currentTimeMillis());
            if (System.currentTimeMillis() >= deadline) break;
            try { Thread.sleep(250L * (i + 1)); } catch (InterruptedException e) { Thread.currentThread().interrupt(); break; }
        }
        return new Result(false, last, System.currentTimeMillis());
    }

    private String once(Descriptor d) {
        Descriptor.HealthSpec h = d.getHealthCheck();
        String type = h.getType() == null ? "tcp" : h.getType().toLowerCase();
        try {
            switch (type) {
                case "tcp": {
                    if (d.getPort() <= 0) return null;
                    try (Socket s = new Socket()) {
                        s.connect(new InetSocketAddress("127.0.0.1", d.getPort()), 1500);
                    }
                    return null;
                }
                case "http": {
                    if (h.getUrl() == null || h.getUrl().isBlank()) return "http 探针未配置 url";
                    HttpURLConnection conn = (HttpURLConnection) new URL(h.getUrl()).openConnection();
                    conn.setConnectTimeout(2000);
                    conn.setReadTimeout(2000);
                    int status = conn.getResponseCode();
                    if (status != h.getExpectStatus()) return "http 状态 " + status + "，期望 " + h.getExpectStatus();
                    if (h.getExpect() != null && !h.getExpect().isBlank()) {
                        String body = new String(conn.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                        if (!body.contains(h.getExpect())) return "http 响应不含期望内容: " + h.getExpect();
                    }
                    return null;
                }
                case "cli": {
                    if (h.getCommand() == null || h.getCommand().isBlank()) return "cli 探针未配置 command";
                    Process p = new ProcessBuilder("cmd", "/c", h.getCommand()).redirectErrorStream(true).start();
                    String output = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                    boolean finished = p.waitFor(5, TimeUnit.SECONDS);
                    if (!finished) { p.destroyForcibly(); return "cli 探针超时: " + h.getCommand(); }
                    if (p.exitValue() != 0) return "cli 退出码 " + p.exitValue() + ": " + output.trim();
                    if (h.getExpect() != null && !h.getExpect().isBlank()
                            && !output.toLowerCase().contains(h.getExpect().toLowerCase())) {
                        return "cli 输出不含 " + h.getExpect() + ": " + output.trim();
                    }
                    return null;
                }
                case "host-application":
                case "log-keyword":
                default:
                    return null;
            }
        } catch (Exception e) {
            return "探针异常 (" + type + "): " + e.getMessage();
        }
    }

    private String describe(Descriptor d) {
        Descriptor.HealthSpec h = d.getHealthCheck();
        if (h.getCommand() != null && !h.getCommand().isBlank()) return "cli · " + h.getCommand();
        if (h.getUrl() != null && !h.getUrl().isBlank()) return "http · " + h.getUrl();
        return "tcp · 127.0.0.1:" + d.getPort();
    }

    public record Result(boolean ok, String message, long checkedAt) {}
}
