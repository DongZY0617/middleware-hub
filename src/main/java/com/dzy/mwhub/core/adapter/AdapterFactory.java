package com.dzy.mwhub.core.adapter;

import com.dzy.mwhub.model.Descriptor;
import org.springframework.stereotype.Component;

@Component
public class AdapterFactory {
    private final WindowsServiceAdapter windowsService;
    private final SystemdServiceAdapter systemd;
    private final DockerComposeAdapter docker;
    private final LocalProcessAdapter localProcess;
    private final EmbeddedAdapter embedded;

    public AdapterFactory(WindowsServiceAdapter windowsService, SystemdServiceAdapter systemd,
                          DockerComposeAdapter docker, LocalProcessAdapter localProcess, EmbeddedAdapter embedded) {
        this.windowsService = windowsService;
        this.systemd = systemd;
        this.docker = docker;
        this.localProcess = localProcess;
        this.embedded = embedded;
    }

    public ServiceAdapter of(Descriptor d) {
        String backend = d.getBackend() == null ? "" : d.getBackend();
        boolean windows = os().contains("win");
        boolean linux = os().contains("linux");
        return switch (backend) {
            case "windows-service" -> {
                if (!windows) throw new IllegalStateException("backend=windows-service 仅支持 Windows，当前系统: " + System.getProperty("os.name"));
                yield windowsService;
            }
            case "systemd" -> {
                if (!linux) throw new IllegalStateException("backend=systemd 仅支持 Linux，当前系统: " + System.getProperty("os.name"));
                yield systemd;
            }
            case "docker" -> docker;
            case "embedded" -> embedded;
            default -> localProcess;
        };
    }

    private static String os() {
        return System.getProperty("os.name", "").toLowerCase();
    }
}
