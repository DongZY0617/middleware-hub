package com.dzy.mwhub.core.adapter;

import com.dzy.mwhub.config.MwhubProperties;
import com.dzy.mwhub.model.Descriptor;
import org.springframework.stereotype.Component;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

@Component
public class LocalProcessAdapter implements ServiceAdapter {
    private final MwhubProperties props;
    private final Map<String, Process> processes = new ConcurrentHashMap<>();

    public LocalProcessAdapter(MwhubProperties props) { this.props = props; }

    private Path logFile(Descriptor d) {
        Path dir = Paths.get(props.getLogDir() == null
                ? Paths.get(System.getProperty("user.home"), ".mwhub", "logs").toString()
                : props.getLogDir());
        try { Files.createDirectories(dir); } catch (IOException ignored) {}
        return dir.resolve(d.getId() + ".log");
    }

    @Override
    public boolean isRunning(Descriptor d) {
        Process p = processes.get(d.getId());
        return p != null && p.isAlive();
    }

    @Override
    public Long pid(Descriptor d) {
        Process p = processes.get(d.getId());
        return (p != null && p.isAlive()) ? p.pid() : null;
    }

    @Override
    public void start(Descriptor d) throws Exception {
        if (isRunning(d)) return;
        if (d.getStart() == null || d.getStart().isBlank()) {
            throw new IllegalStateException("descriptor 缺少 start 命令: " + d.getId());
        }
        File workDir = (d.getHome() != null && !d.getHome().isBlank() && Files.isDirectory(Paths.get(d.getHome())))
                ? Paths.get(d.getHome()).toFile() : new File(".");
        ProcessBuilder pb = new ProcessBuilder("cmd", "/c", d.getStart());
        pb.directory(workDir);
        pb.redirectErrorStream(true);
        pb.redirectOutput(ProcessBuilder.Redirect.appendTo(logFile(d).toFile()));
        Process p = pb.start();
        processes.put(d.getId(), p);
        Thread.sleep(400);
        if (!p.isAlive()) {
            processes.remove(d.getId());
            throw new IllegalStateException("进程在启动后立即退出，请查看 " + logFile(d));
        }
    }

    @Override
    public void stop(Descriptor d) throws Exception {
        Process p = processes.remove(d.getId());
        if (p == null || !p.isAlive()) return;
        if (System.getProperty("os.name", "").toLowerCase().contains("win")) {
            Process kill = new ProcessBuilder("taskkill", "/T", "/F", "/PID", String.valueOf(p.pid()))
                    .redirectErrorStream(true).start();
            kill.waitFor(10, TimeUnit.SECONDS);
        }
        if (p.isAlive()) p.destroyForcibly();
    }

    @Override
    public List<String> tailLogs(Descriptor d, int lines) {
        return FileTail.read(logFile(d), lines);
    }
}
