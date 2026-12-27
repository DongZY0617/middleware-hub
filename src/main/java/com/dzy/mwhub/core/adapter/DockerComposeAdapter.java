package com.dzy.mwhub.core.adapter;

import com.dzy.mwhub.config.MwhubProperties;
import com.dzy.mwhub.model.Descriptor;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

@Component
public class DockerComposeAdapter implements ServiceAdapter {
    private final MwhubProperties props;

    public DockerComposeAdapter(MwhubProperties props) { this.props = props; }

    private String compose(Descriptor d, String... args) throws Exception {
        String service = d.getComposeService() == null || d.getComposeService().isBlank()
                ? d.getId() : d.getComposeService();
        List<String> cmd = new ArrayList<>(List.of("docker", "compose"));
        if (d.getComposeFile() != null && !d.getComposeFile().isBlank()) {
            Path file = Paths.get(d.getComposeFile());
            if (!file.isAbsolute() && d.getHome() != null && !d.getHome().isBlank()) {
                file = Paths.get(d.getHome()).resolve(d.getComposeFile());
            }
            cmd.add("-f");
            cmd.add(file.toString());
        }
        cmd.addAll(Arrays.asList(args));
        if (args.length > 0 && Set.of("up", "stop", "ps", "logs", "restart").contains(args[0])) cmd.add(service);
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (!p.waitFor(Math.max(5000, props.getCommandTimeoutMs()), TimeUnit.MILLISECONDS)) {
            p.destroyForcibly();
            throw new IllegalStateException("docker compose 超时: " + String.join(" ", cmd));
        }
        if (p.exitValue() != 0) {
            throw new IllegalStateException("docker compose 失败 (exit " + p.exitValue() + "): " + out.trim());
        }
        return out.trim();
    }

    @Override
    public boolean isRunning(Descriptor d) {
        try { return !compose(d, "ps", "-q").isBlank(); } catch (Exception e) { return false; }
    }

    @Override
    public void start(Descriptor d) throws Exception { compose(d, "up", "-d"); }

    @Override
    public void stop(Descriptor d) throws Exception { compose(d, "stop"); }

    @Override
    public List<String> tailLogs(Descriptor d, int lines) {
        try {
            String out = compose(d, "logs", "--tail", String.valueOf(lines), "--no-color");
            return out.isBlank() ? List.of() : Arrays.asList(out.split("\\R"));
        } catch (Exception e) { return List.of("docker compose logs 不可用: " + e.getMessage()); }
    }
}
