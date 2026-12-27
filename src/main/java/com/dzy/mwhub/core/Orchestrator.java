package com.dzy.mwhub.core;

import com.dzy.mwhub.config.MwhubProperties;
import com.dzy.mwhub.core.adapter.AdapterFactory;
import com.dzy.mwhub.core.adapter.ServiceAdapter;
import com.dzy.mwhub.model.Descriptor;
import com.dzy.mwhub.registry.RegistryService;
import com.dzy.mwhub.store.SqliteStore;
import com.dzy.mwhub.web.SseHub;
import org.springframework.stereotype.Component;

import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

@Component
public class Orchestrator {
    private final RegistryService registry;
    private final AdapterFactory adapters;
    private final HealthProbe probe;
    private final PortPrecheck portPrecheck;
    private final SqliteStore store;
    private final SseHub sse;
    private final MwhubProperties props;
    private final ExecutorService executor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "mwhub-orchestrator");
        t.setDaemon(true);
        return t;
    });
    private final Map<String, RuntimeState> states = new ConcurrentHashMap<>();
    private final Map<String, Long> lastStatusSync = new ConcurrentHashMap<>();
    private static final long STATUS_SYNC_TTL_MS = 2000;
    private volatile long lastReadyMs;
    private volatile String lastScene = "";

    public Orchestrator(RegistryService registry, AdapterFactory adapters, HealthProbe probe,
                        PortPrecheck portPrecheck, SqliteStore store, SseHub sse, MwhubProperties props) {
        this.registry = registry;
        this.adapters = adapters;
        this.probe = probe;
        this.portPrecheck = portPrecheck;
        this.store = store;
        this.sse = sse;
        this.props = props;
        registry.descriptors().forEach((id, d) -> {
            RuntimeState st = new RuntimeState();
            st.status = d.isInstalled() ? "STOPPED" : "NOT_INSTALLED";
            states.put(id, st);
        });
    }

    public static class RuntimeState {
        public String status = "STOPPED";
        public Long pid;
        public String lastError = "";
        public String probeMessage = "";
        public long startedAt;
        private final Deque<String> logs = new ArrayDeque<>();
        public synchronized void log(String line) {
            logs.addLast(new SimpleDateFormat("HH:mm:ss").format(new Date()) + "  " + line);
            while (logs.size() > 200) logs.pollFirst();
        }
        public synchronized List<String> tail(int n) {
            List<String> all = new ArrayList<>(logs);
            return all.size() <= n ? all : all.subList(all.size() - n, all.size());
        }
    }

    public RuntimeState state(String id) { return states.get(id); }

    public boolean startService(String id) {
        Descriptor d = registry.get(id);
        if (d == null) throw new IllegalArgumentException("未登记的标识: " + id);
        if (!d.isInstalled()) throw new IllegalStateException(d.getName() + " 尚未安装，请先补全 descriptor");
        RuntimeState st = states.computeIfAbsent(id, k -> new RuntimeState());
        long t0 = System.currentTimeMillis();
        String cmd = d.getStart();

        if ("embedded".equals(d.getBackend())) {
            synchronized (st) { st.status = "RUNNING"; st.probeMessage = "随宿主应用运行"; st.log("嵌入式组件状态同步"); }
            publish("state", id, "就绪", "嵌入式组件");
            return true;
        }
        synchronized (st) {
            if ("RUNNING".equals(st.status) || "STARTING".equals(st.status)) return true;
            st.lastError = "";
            st.status = "STARTING";
            st.log("PRECHECK 端口 " + (d.getPort() > 0 ? d.getPort() : "N/A"));
        }
        publish("state", id, "STARTING", "开始启动 " + d.getName());

        try {
            Map<Integer, Integer> owners = portPrecheck.listening();
            Integer owner = d.getPort() > 0 ? owners.get(d.getPort()) : null;
            if (owner != null && !owner.equals(st.pid)) {
                String name = portPrecheck.processName(owner);
                throw new IllegalStateException("端口 " + d.getPort() + " 已被 PID " + owner
                        + (name.isBlank() ? "" : " (" + name + ")") + " 占用，请先释放");
            }
            synchronized (st) { st.log("EXEC " + cmd); }
            ServiceAdapter adapter = adapters.of(d);
            adapter.start(d);
            HealthProbe.Result r = probe.probe(d);
            if (!r.ok()) {
                try { adapter.stop(d); } catch (Exception ignored) {}
                throw new IllegalStateException("健康检查未通过: " + r.message());
            }
            synchronized (st) {
                st.status = "RUNNING";
                st.pid = adapter.pid(d);
                st.startedAt = System.currentTimeMillis();
                st.probeMessage = r.message();
                st.log("PROBE OK → RUNNING" + (st.pid == null ? "" : " pid=" + st.pid));
            }
            long dur = System.currentTimeMillis() - t0;
            String output = String.join("\n", st.tail(12));
            store.block("$ " + cmd, "就绪", dur, output);
            store.audit("local", "启动服务", id, cmd);
            publish("state", id, "RUNNING", d.getName() + " 就绪 (" + dur + "ms)");
            return true;
        } catch (Exception e) {
            synchronized (st) {
                st.status = "FAILED";
                st.lastError = e.getMessage();
                st.log("ERROR " + e.getMessage());
            }
            long dur = System.currentTimeMillis() - t0;
            store.block("$ " + cmd, "故障", dur, String.join("\n", st.tail(12)));
            store.audit("local", "启动失败", id, e.getMessage());
            publish("state", id, "FAILED", d.getName() + ": " + e.getMessage());
            return false;
        }
    }

    public boolean stopService(String id) {
        Descriptor d = registry.get(id);
        if (d == null) throw new IllegalArgumentException("未登记的标识: " + id);
        RuntimeState st = states.get(id);
        if (st == null || "NOT_INSTALLED".equals(st.status)) return false;
        long t0 = System.currentTimeMillis();
        String cmd = stopCommand(d);

        if ("embedded".equals(d.getBackend())) {
            synchronized (st) { st.status = "STOPPED"; st.log("嵌入式组件随宿主应用停止"); }
            publish("state", id, "STOPPED", d.getName() + " 已停止");
            return true;
        }
        synchronized (st) {
            if ("STOPPED".equals(st.status) || "STOPPING".equals(st.status)) return true;
            st.status = "STOPPING";
            st.log("STOP " + cmd);
        }
        publish("state", id, "STOPPING", "停止 " + d.getName());
        try {
            adapters.of(d).stop(d);
            synchronized (st) {
                st.status = "STOPPED";
                st.pid = null;
                st.log("PORT " + d.getPort() + " RELEASED");
            }
            long dur = System.currentTimeMillis() - t0;
            store.block("$ " + cmd, "完成", dur, String.join("\n", st.tail(12)));
            store.audit("local", "停止服务", id, cmd);
            publish("state", id, "STOPPED", d.getName() + " 已停止");
            return true;
        } catch (Exception e) {
            synchronized (st) { st.status = "FAILED"; st.lastError = e.getMessage(); st.log("ERROR " + e.getMessage()); }
            publish("state", id, "FAILED", d.getName() + " 停止失败: " + e.getMessage());
            return false;
        }
    }

    private String stopCommand(Descriptor d) {
        if ("embedded".equals(d.getBackend())) return "(embedded)";
        if (d.getStop() != null && !d.getStop().isBlank()) return d.getStop();
        return switch (d.getBackend() == null ? "" : d.getBackend()) {
            case "docker" -> "docker compose stop " + (d.getComposeService() == null ? d.getId() : d.getComposeService());
            case "systemd" -> "systemctl stop " + d.getServiceName();
            case "windows-service" -> "sc stop " + d.getServiceName();
            default -> "stop " + d.getId();
        };
    }

    public void startStack(String stackId) {
        Descriptor.Stack s = requireStack(stackId);
        lastScene = stackId;
        executor.submit(() -> {
            long t0 = System.currentTimeMillis();
            List<String> order = order(s);
            StringBuilder report = new StringBuilder();
            for (String id : order) {
                Descriptor d = registry.get(id);
                if (d == null || !d.isInstalled()) continue;
                boolean ok = startService(id);
                report.append(id).append(ok ? " OK\n" : " FAILED\n");
                if (!ok) {
                    publish("event", stackId, "编排中止", "依赖链后续服务未启动");
                    break;
                }
            }
            lastReadyMs = System.currentTimeMillis() - t0;
            store.audit("local", "启动场景", stackId, report.toString().trim());
            publish("event", stackId, "场景就绪", s.getName() + " 耗时 " + lastReadyMs + "ms");
        });
    }

    public void stopStack(String stackId) {
        Descriptor.Stack s = requireStack(stackId);
        executor.submit(() -> {
            List<String> order = new ArrayList<>(order(s));
            Collections.reverse(order);
            for (String id : order) {
                RuntimeState st = states.get(id);
                if (st != null && "RUNNING".equals(st.status)) stopService(id);
            }
            publish("event", stackId, "场景休眠", s.getName() + " 已全部停止");
        });
    }

    private Descriptor.Stack requireStack(String id) {
        Descriptor.Stack s = registry.stacks().get(id);
        if (s == null) throw new IllegalArgumentException("未知场景: " + id);
        return s;
    }

    private List<String> order(Descriptor.Stack s) {
        Map<String, List<String>> deps = registry.descriptors().entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, e -> e.getValue().getDependsOn(), (a, b) -> a, LinkedHashMap::new));
        return Topology.sort(s.getServices(), deps);
    }

    private void publish(String type, String id, String status, String message) {
        Map<String, Object> ev = new LinkedHashMap<>();
        ev.put("type", type);
        ev.put("id", id);
        ev.put("status", status);
        ev.put("message", message);
        ev.put("ts", new SimpleDateFormat("HH:mm:ss").format(new Date()));
        sse.publish(ev);
    }

    /**
     * Refresh idle states (STOPPED/RUNNING) from the real adapter so that opening the console
     * shows truthful status for services that were started outside Middleware Hub.
     * Throttled per service to avoid spawning a process on every /api/state call.
     */
    private void syncStatus(String id, Descriptor d, RuntimeState st) {
        if (!d.isInstalled()) return;
        String current = st.status;
        if (!"STOPPED".equals(current) && !"RUNNING".equals(current)) return;
        long now = System.currentTimeMillis();
        Long prev = lastStatusSync.get(id);
        if (prev != null && now - prev < STATUS_SYNC_TTL_MS) return;
        lastStatusSync.put(id, now);
        try {
            boolean up = adapters.of(d).isRunning(d);
            synchronized (st) {
                if (up && "STOPPED".equals(st.status)) {
                    st.status = "RUNNING";
                    if (st.startedAt == 0) st.startedAt = now;
                } else if (!up && "RUNNING".equals(st.status)) {
                    st.status = "STOPPED";
                    st.pid = null;
                }
            }
        } catch (Exception ignored) {
            // platform mismatch or missing tooling: keep the last known state
        }
    }

    /** Align runtime states with the current registry after a reload. */
    public void syncRegistry() {
        Set<String> ids = registry.descriptors().keySet();
        states.keySet().retainAll(ids);
        lastStatusSync.keySet().retainAll(ids);
        registry.descriptors().forEach((id, d) -> states.computeIfAbsent(id, k -> {
            RuntimeState x = new RuntimeState();
            x.status = d.isInstalled() ? "STOPPED" : "NOT_INSTALLED";
            return x;
        }));
    }

    public Map<String, Object> snapshot() {
        if (registry.maybeReload()) syncRegistry();
        List<Map<String, Object>> services = new ArrayList<>();
        registry.snapshotDescriptors().forEach((id, d) -> {
            RuntimeState st = states.computeIfAbsent(id, k -> {
                RuntimeState x = new RuntimeState();
                x.status = d.isInstalled() ? "STOPPED" : "NOT_INSTALLED";
                return x;
            });
            syncStatus(id, d, st);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("descriptor", d);
            m.put("status", st.status);
            m.put("pid", st.pid);
            m.put("lastError", st.lastError);
            m.put("probeMessage", st.probeMessage);
            m.put("startedAt", st.startedAt);
            m.put("logs", st.tail(60));
            services.add(m);
        });
        long running = services.stream().filter(x -> "RUNNING".equals(x.get("status"))).count();
        long installed = services.stream().filter(x -> ((Descriptor) x.get("descriptor")).isInstalled()).count();
        int mem = services.stream().filter(x -> "RUNNING".equals(x.get("status")))
                .mapToInt(x -> ((Descriptor) x.get("descriptor")).getMemoryMb()).sum();
        int ports = services.stream().filter(x -> "RUNNING".equals(x.get("status"))
                && ((Descriptor) x.get("descriptor")).getPort() > 0).mapToInt(x -> 1).sum();

        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("running", running);
        metrics.put("installed", installed);
        metrics.put("total", services.size());
        metrics.put("memoryMb", mem);
        metrics.put("listeningPorts", ports);
        metrics.put("lastReadyMs", lastReadyMs);
        metrics.put("lastScene", lastScene);
        metrics.put("portOwners", portPrecheck.listening());

        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("services", services);
        snap.put("stacks", registry.snapshotStacks());
        snap.put("metrics", metrics);
        snap.put("serverTime", new SimpleDateFormat("HH:mm:ss").format(new Date()));
        return snap;
    }

    public String configYaml(String stackId) {
        Descriptor.Stack s = requireStack(stackId);
        StringBuilder sb = new StringBuilder();
        sb.append("# ").append(s.getName()).append(" · 由 Middleware Hub 注册表生成\n");
        for (String id : order(s)) {
            Descriptor d = registry.get(id);
            if (d == null || d.getConfigTemplate().isBlank()) continue;
            sb.append("\n# ").append(d.getName()).append(" (").append(d.getBackend()).append(")\n");
            sb.append(d.getConfigTemplate().trim()).append('\n');
        }
        return sb.toString();
    }

    public List<String> logs(String id, int tail) {
        RuntimeState st = states.get(id);
        if (st == null) return List.of();
        List<String> lines = new ArrayList<>(st.tail(Math.max(1, Math.min(200, tail))));
        Descriptor d = registry.get(id);
        if (d != null && lines.size() < 10) {
            try { lines.addAll(adapters.of(d).tailLogs(d, 10)); } catch (Exception ignored) {}
        }
        return lines;
    }

    public long getCommandTimeoutMs() { return props.getCommandTimeoutMs(); }
}
