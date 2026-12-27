package com.dzy.mwhub.core.adapter;

import com.dzy.mwhub.config.MwhubProperties;
import com.dzy.mwhub.model.Descriptor;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Linux systemd backend. Starting/stopping system units usually requires root or a polkit rule. */
@Component
public class SystemdServiceAdapter implements ServiceAdapter {
    private final MwhubProperties props;

    public SystemdServiceAdapter(MwhubProperties props) { this.props = props; }

    private String svc(Descriptor d) {
        String name = d.getServiceName();
        if (name == null || name.isBlank()) throw new IllegalStateException("descriptor 缺少 serviceName: " + d.getId());
        return name;
    }

    private String run(String... cmd) throws Exception {
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        if (!p.waitFor(Math.max(5000, props.getCommandTimeoutMs()), TimeUnit.MILLISECONDS)) {
            p.destroyForcibly();
            throw new IllegalStateException("命令超时: " + String.join(" ", cmd));
        }
        if (p.exitValue() != 0) {
            throw new IllegalStateException("命令失败 (" + p.exitValue() + "): " + String.join(" ", cmd) + " → " + out);
        }
        return out;
    }

    @Override
    public boolean isRunning(Descriptor d) {
        try { return "active".equalsIgnoreCase(run("systemctl", "is-active", svc(d))); }
        catch (Exception e) { return false; }
    }

    @Override
    public void start(Descriptor d) throws Exception {
        if (isRunning(d)) return;
        run("systemctl", "start", svc(d));
    }

    @Override
    public void stop(Descriptor d) throws Exception {
        if (!isRunning(d)) return;
        run("systemctl", "stop", svc(d));
    }

    @Override
    public Long pid(Descriptor d) {
        try {
            String v = run("systemctl", "show", "-p", "MainPID", "--value", svc(d));
            long pid = Long.parseLong(v.trim());
            return pid > 0 ? pid : null;
        } catch (Exception e) { return null; }
    }

    @Override
    public List<String> tailLogs(Descriptor d, int lines) {
        try {
            String out = run("journalctl", "-u", svc(d), "-n", String.valueOf(lines), "--no-pager");
            return Arrays.asList(out.split("\\R"));
        } catch (Exception e) { return List.of("journalctl 不可用: " + e.getMessage()); }
    }
}
