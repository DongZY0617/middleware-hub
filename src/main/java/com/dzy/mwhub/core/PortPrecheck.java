package com.dzy.mwhub.core;

import org.springframework.stereotype.Component;

import java.io.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class PortPrecheck {
    private static final Pattern WIN_LINE = Pattern.compile("^\\s*TCP\\s+\\S+:(\\d+)\\s+\\S+:\\d+\\s+LISTENING\\s+(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern SS_LINE = Pattern.compile("LISTEN\\s+\\d+\\s+\\d+\\s+[^\\s]*:(\\d+)\\s+.*?pid=(\\d+)");

    /** 返回 port -> 占用进程 PID（仅 LISTENING 状态） */
    public Map<Integer, Integer> listening() {
        boolean windows = System.getProperty("os.name", "").toLowerCase().contains("win");
        String out = windows ? exec("netstat", "-ano", "-p", "TCP") : exec("ss", "-ltnp");
        Map<Integer, Integer> map = new LinkedHashMap<>();
        Pattern pattern = windows ? WIN_LINE : SS_LINE;
        for (String line : out.split("\\R")) {
            Matcher m = pattern.matcher(line);
            if (m.find()) {
                try { map.put(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))); } catch (NumberFormatException ignored) {}
            }
        }
        return map;
    }

    public String processName(int pid) {
        if (pid <= 0) return "";
        boolean windows = System.getProperty("os.name", "").toLowerCase().contains("win");
        String out = windows ? exec("tasklist", "/FI", "PID eq " + pid, "/FO", "CSV", "/NH")
                : exec("ps", "-p", String.valueOf(pid), "-o", "comm=");
        if (windows && out.contains("\"")) {
            String[] parts = out.trim().split("\",\"");
            return parts.length > 0 ? parts[0].replace("\"", "").trim() : "";
        }
        return out.trim();
    }

    private String exec(String... cmd) {
        try {
            Process p = new ProcessBuilder(cmd).start();
            // Windows 中文环境下 netstat 输出可能为 GBK，按平台默认编码读取
            Charset cs = System.getProperty("os.name", "").toLowerCase().contains("win")
                    ? Charset.defaultCharset() : StandardCharsets.UTF_8;
            String out = new String(p.getInputStream().readAllBytes(), cs);
            p.waitFor(8, TimeUnit.SECONDS);
            return out;
        } catch (Exception e) {
            return "";
        }
    }
}
