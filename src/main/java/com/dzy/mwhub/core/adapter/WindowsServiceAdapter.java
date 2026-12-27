package com.dzy.mwhub.core.adapter;

import com.dzy.mwhub.config.MwhubProperties;
import com.dzy.mwhub.model.Descriptor;
import org.springframework.stereotype.Component;

import java.io.*;
import java.nio.charset.Charset;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class WindowsServiceAdapter implements ServiceAdapter {
    private static final Pattern STATE = Pattern.compile("STATE\\s*:\\s*\\d+\\s+(\\w+)");
    private static final Pattern PID_LINE = Pattern.compile("PID\\s*:\\s*(\\d+)");
    private final MwhubProperties props;

    public WindowsServiceAdapter(MwhubProperties props) { this.props = props; }

    private String svc(Descriptor d) {
        if (d.getServiceName() == null || d.getServiceName().isBlank()) {
            throw new IllegalStateException("descriptor 缺少 serviceName: " + d.getId());
        }
        return d.getServiceName();
    }

    @Override
    public boolean isRunning(Descriptor d) {
        return "RUNNING".equalsIgnoreCase(state(svc(d)));
    }

    @Override
    public void start(Descriptor d) throws Exception {
        String name = svc(d);
        if (isRunning(d)) return;
        String out = run("sc", "start", name);
        if (failed(out)) throw failure("sc start", name, out);
        waitForState(name, "RUNNING");
    }

    @Override
    public void stop(Descriptor d) throws Exception {
        String name = svc(d);
        if (!isRunning(d)) return;
        String out = run("sc", "stop", name);
        if (failed(out)) throw failure("sc stop", name, out);
        waitForState(name, "STOPPED");
    }

    private static boolean failed(String out) {
        String low = out.toLowerCase();
        if (low.contains("1062") || out.contains("尚未启动")) return false; // already stopped
        return low.contains("failed") || out.contains("失败");
    }

    private static boolean accessDenied(String out) {
        return out.contains("拒绝访问") || out.toLowerCase().contains("access is denied") || out.contains("失败 5");
    }

    private static IllegalStateException failure(String action, String name, String out) {
        String hint = accessDenied(out) ? "（需要管理员权限：请以管理员身份运行 Middleware Hub）" : "";
        return new IllegalStateException(action + " " + name + " 失败" + hint + ": " + out.trim());
    }

    private void waitForState(String name, String target) throws Exception {
        long deadline = System.currentTimeMillis() + props.getCommandTimeoutMs();
        while (System.currentTimeMillis() < deadline) {
            String s = state(name);
            if (target.equalsIgnoreCase(s)) return;
            if ("STOPPED".equalsIgnoreCase(target) && "UNKNOWN".equalsIgnoreCase(s)) return;
            Thread.sleep(350);
        }
        throw new IllegalStateException("等待服务 " + name + " 进入 " + target + " 超时，当前: " + state(name));
    }

    private String state(String name) {
        Matcher m = STATE.matcher(run("sc", "query", name));
        return m.find() ? m.group(1) : "UNKNOWN";
    }

    @Override
    public Long pid(Descriptor d) {
        Matcher m = PID_LINE.matcher(run("sc", "queryex", svc(d)));
        if (m.find()) {
            try { return Long.parseLong(m.group(1)); } catch (NumberFormatException ignored) {}
        }
        return null;
    }

    @Override
    public List<String> tailLogs(Descriptor d, int lines) {
        if (d.getLogFile() != null && !d.getLogFile().isBlank()) {
            List<String> tail = FileTail.read(Paths.get(d.getLogFile()), lines);
            if (!tail.isEmpty()) return tail;
        }
        return List.of("SERVICE " + svc(d) + " STATE: " + state(svc(d)));
    }

    static String run(String... cmd) {
        try {
            Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            Charset cs = System.getProperty("os.name", "").toLowerCase().contains("win")
                    ? Charset.defaultCharset() : java.nio.charset.StandardCharsets.UTF_8;
            String out = new String(p.getInputStream().readAllBytes(), cs);
            p.waitFor(15, TimeUnit.SECONDS);
            return out;
        } catch (Exception e) {
            return "";
        }
    }
}
