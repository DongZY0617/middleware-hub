package com.dzy.mwhub.registry;

import com.dzy.mwhub.config.MwhubProperties;
import com.dzy.mwhub.model.Descriptor;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;
import org.yaml.snakeyaml.Yaml;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class RegistryService {
    private static final Pattern SERVICE_NAME = Pattern.compile("^SERVICE_NAME:\\s*(\\S+)", Pattern.MULTILINE);
    private static final Pattern BINARY_PATH = Pattern.compile("BINARY_PATH_NAME\\s*:\\s*(.+)");
    private static final Pattern STATE = Pattern.compile("STATE\\s*:\\s*\\d+\\s+(\\w+)");
    private static final Set<String> KEYWORDS = Set.of(
            "mysql", "redis", "nginx", "tomcat", "kafka", "nacos", "elastic", "kibana",
            "seata", "zookeeper", "mongo", "dubbo", "xxl", "rabbit", "activemq", "gitea", "consul");
    private static final List<String> BINARIES = List.of(
            "mysqld", "redis-server", "nginx", "kafka-server-start", "elasticsearch",
            "nacos", "seata-server", "catalina", "mongo", "zookeeper-server-start");

    private final MwhubProperties props;
    private final ObjectMapper mapper = new ObjectMapper();
    private final Map<String, Descriptor> descriptors = new LinkedHashMap<>();
    private final Map<String, Descriptor.Stack> stacks = new LinkedHashMap<>();
    private final List<Map<String, Object>> userServices = new ArrayList<>();
    private final List<Map<String, Object>> userStacks = new ArrayList<>();
    private final Set<String> hiddenStacks = new LinkedHashSet<>();
    private volatile long loadedStamp;

    public RegistryService(MwhubProperties props) { this.props = props; }

    @PostConstruct
    public void load() {
        Path base = resolve(props.getRegistryPath());
        if (Files.exists(base)) {
            loadFile(base, false);
        } else {
            System.err.println("[registry] base registry not found: " + base);
        }
        // machine-specific descriptors (git-ignored) override the shipped defaults
        Path local = resolve(props.getLocalRegistryPath());
        if (Files.exists(local)) loadFile(local, true);

        Path user = userRegistryPath();
        if (Files.exists(user)) loadFile(user, true);
        hiddenStacks.forEach(stacks::remove);
        loadedStamp = stamp();
    }

    /** Re-read every registry layer from disk. Safe to call at runtime. */
    public synchronized void reload() {
        descriptors.clear();
        stacks.clear();
        userServices.clear();
        userStacks.clear();
        hiddenStacks.clear();
        load();
    }

    /** Reload automatically when a registry file changed on disk since the last load. */
    public synchronized boolean maybeReload() {
        if (stamp() == loadedStamp) return false;
        reload();
        return true;
    }

    /** Last-modified/size fingerprint of the three registry files. */
    private long stamp() {
        long s = 17;
        for (Path p : new Path[]{resolve(props.getRegistryPath()), resolve(props.getLocalRegistryPath()), userRegistryPath()}) {
            if (p == null) continue;
            try {
                s = s * 31 + p.hashCode();
                if (Files.exists(p)) s = s * 31 + Files.getLastModifiedTime(p).toMillis() + Files.size(p);
            } catch (Exception ignored) { }
        }
        return s;
    }

    /** Defensive copies so callers can iterate without holding the registry lock. */
    public synchronized Map<String, Descriptor> snapshotDescriptors() { return new LinkedHashMap<>(descriptors); }

    public synchronized List<Descriptor.Stack> snapshotStacks() { return new ArrayList<>(stacks.values()); }

    @SuppressWarnings("unchecked")
    private void loadFile(Path path, boolean override) {
        try (InputStream in = Files.newInputStream(path)) {
            Map<String, Object> root = new Yaml().load(in);
            if (root == null) return;
            for (Object o : list(root.get("services"))) {
                Descriptor d = mapper.convertValue(o, Descriptor.class);
                if (d.getId() == null) continue;
                if (override || !descriptors.containsKey(d.getId())) descriptors.put(d.getId(), d);
                if (path.equals(userRegistryPath())) userServices.add(asMap(o, d));
            }
            for (Object o : list(root.get("templates"))) {
                Descriptor d = mapper.convertValue(o, Descriptor.class);
                if (d.getId() == null) continue;
                d.setInstalled(false);
                descriptors.putIfAbsent(d.getId(), d);
            }
            for (Object o : list(root.get("stacks"))) {
                Descriptor.Stack s = mapper.convertValue(o, Descriptor.Stack.class);
                if (s.getId() == null) continue;
                stacks.put(s.getId(), s);
                if (path.equals(userRegistryPath())) {
                    userStacks.add(o instanceof Map ? (Map<String, Object>) o : mapper.convertValue(s, Map.class));
                }
            }
            if (path.equals(userRegistryPath())) {
                hiddenStacks.addAll(strings(root.get("hiddenStacks")));
            }
        } catch (Exception e) {
            System.err.println("[registry] failed to parse " + path + ": " + e.getMessage());
        }
    }

    private Map<String, Object> asMap(Object o, Descriptor d) {
        if (o instanceof Map) {
            @SuppressWarnings("unchecked") Map<String, Object> m = (Map<String, Object>) o;
            return m;
        }
        @SuppressWarnings("unchecked") Map<String, Object> m = mapper.convertValue(d, Map.class);
        return m;
    }

    public Path userRegistryPath() {
        if (props.getUserRegistryPath() != null && !props.getUserRegistryPath().isBlank()) {
            return resolve(props.getUserRegistryPath());
        }
        return Paths.get(System.getProperty("user.home"), ".mwhub", "user-registry.yaml");
    }

    private Path resolve(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String expanded = raw.replace("${user.home}", System.getProperty("user.home"));
        Path p = Paths.get(expanded);
        return p.isAbsolute() ? p : Paths.get("").toAbsolutePath().resolve(p).normalize();
    }

    public synchronized Descriptor add(Descriptor d) {
        if (d == null || d.getId() == null || d.getId().isBlank() || d.getName() == null || d.getName().isBlank()) {
            throw new IllegalArgumentException("id 与 name 不能为空");
        }
        if (!Set.of("windows-service", "systemd", "docker", "local-process", "embedded").contains(d.getBackend())) {
            throw new IllegalArgumentException("不支持的 backend: " + d.getBackend());
        }
        d.setId(d.getId().trim());
        descriptors.put(d.getId(), d);
        userServices.removeIf(m -> d.getId().equals(str(m.get("id"))));
        userServices.add(asMap(null, d));
        saveUserRegistry();
        return d;
    }

    /** Create or override a stack; stored in the user registry layer (highest precedence). */
    public synchronized Descriptor.Stack saveStack(Descriptor.Stack s) {
        if (s == null || s.getId() == null || s.getId().isBlank()
                || s.getName() == null || s.getName().isBlank()) {
            throw new IllegalArgumentException("场景 id 与 name 不能为空");
        }
        if (s.getServices() == null || s.getServices().isEmpty()) {
            throw new IllegalArgumentException("场景至少需要一个服务");
        }
        s.setId(s.getId().trim());
        List<String> unknown = s.getServices().stream().filter(id -> !descriptors.containsKey(id)).toList();
        if (!unknown.isEmpty()) throw new IllegalArgumentException("场景包含未登记的标识: " + String.join(", ", unknown));
        if (s.getDescription() == null) s.setDescription("");
        stacks.put(s.getId(), s);
        hiddenStacks.remove(s.getId());
        Map<String, Object> row = mapper.convertValue(s, Map.class);
        userStacks.removeIf(m -> s.getId().equals(str(m.get("id"))));
        userStacks.add(row);
        saveUserRegistry();
        return s;
    }

    /** Hide a stack (shipped or local) by writing a tombstone into the user registry. */
    public synchronized void deleteStack(String id) {
        if (id == null || !stacks.containsKey(id)) throw new IllegalArgumentException("未知场景: " + id);
        stacks.remove(id);
        hiddenStacks.add(id);
        userStacks.removeIf(m -> id.equals(str(m.get("id"))));
        saveUserRegistry();
    }

    private void saveUserRegistry() {
        try {
            Path path = userRegistryPath();
            if (path.getParent() != null) Files.createDirectories(path.getParent());
            Map<String, Object> root = new LinkedHashMap<>();
            root.put("services", userServices);
            root.put("stacks", userStacks);
            root.put("hiddenStacks", new ArrayList<>(hiddenStacks));
            try (Writer w = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                new Yaml().dump(root, w);
            }
        } catch (IOException e) {
            throw new IllegalStateException("保存用户注册表失败: " + e.getMessage(), e);
        }
    }

    public Map<String, Descriptor> descriptors() { return Collections.unmodifiableMap(descriptors); }
    public Map<String, Descriptor.Stack> stacks() { return Collections.unmodifiableMap(stacks); }
    public Descriptor get(String id) { return descriptors.get(id); }

    /** Read-only local scan: OS services + binaries on PATH + directories under configured roots. */
    public List<Map<String, Object>> scanLocal() {
        List<Map<String, Object>> result = new ArrayList<>();
        boolean windows = isWindows();
        if (windows) scanWindowsServices(result);
        else if (isMac()) scanBrewServices(result);
        else scanSystemdServices(result);
        scanBinaries(result);
        scanDirectories(result);
        return result;
    }

    private void scanWindowsServices(List<Map<String, Object>> result) {
        String out = exec("sc", "query", "state=", "all");
        Matcher m = SERVICE_NAME.matcher(out);
        Set<String> names = new LinkedHashSet<>();
        while (m.find()) names.add(m.group(1));
        for (String name : names) {
            if (KEYWORDS.stream().noneMatch(k -> name.toLowerCase().contains(k))) continue;
            String detail = exec("sc", "query", name);
            String qc = exec("sc", "qc", name);
            Matcher sm = STATE.matcher(detail);
            Matcher pm = BINARY_PATH.matcher(qc);
            result.add(row("windows-service", name, sm.find() ? sm.group(1) : "UNKNOWN",
                    pm.find() ? pm.group(1).trim() : ""));
        }
    }

    private void scanSystemdServices(List<Map<String, Object>> result) {
        String out = exec("systemctl", "list-units", "--type=service", "--all", "--no-legend", "--plain");
        for (String line : out.split("\\R")) {
            String[] parts = line.trim().split("\\s+");
            if (parts.length == 0 || parts[0].isBlank()) continue;
            String name = parts[0].replace(".service", "");
            if (KEYWORDS.stream().noneMatch(k -> name.toLowerCase().contains(k))) continue;
            String active = exec("systemctl", "is-active", name).trim().toUpperCase(Locale.ROOT);
            result.add(row("systemd", name, active.isBlank() ? "UNKNOWN" : active, ""));
        }
    }

    private void scanBrewServices(List<Map<String, Object>> result) {
        String out = exec("brew", "services", "list");
        for (String line : out.split("\\R")) {
            String[] parts = line.trim().split("\\s+");
            if (parts.length < 2) continue;
            String name = parts[0];
            if (KEYWORDS.stream().noneMatch(k -> name.toLowerCase().contains(k))) continue;
            result.add(row("brew", name, parts[1].toUpperCase(Locale.ROOT), ""));
        }
    }

    private void scanBinaries(List<Map<String, Object>> result) {
        for (String bin : BINARIES) {
            String out = isWindows() ? exec("where", bin) : exec("sh", "-c", "command -v " + bin);
            String path = out.lines().map(String::trim).filter(l -> !l.isBlank())
                    .filter(l -> { try { return Files.exists(Paths.get(l)); } catch (Exception e) { return false; } })
                    .findFirst().orElse("");
            if (!path.isBlank()) result.add(row("binary", bin, "ON_PATH", path));
        }
    }

    private void scanDirectories(List<Map<String, Object>> result) {
        for (String root : scanRoots()) {
            Path base = Paths.get(root);
            if (!Files.isDirectory(base)) continue;
            try (Stream<Path> stream = Files.walk(base, 3)) {
                stream.filter(Files::isDirectory)
                        .filter(p -> KEYWORDS.stream().anyMatch(k -> p.getFileName().toString().toLowerCase().contains(k)))
                        .limit(40)
                        .forEach(p -> result.add(row("directory", p.getFileName().toString(), "LOCAL_DIR",
                                p.toAbsolutePath().toString())));
            } catch (Exception ignored) {}
        }
    }

    private Map<String, Object> row(String kind, String name, String status, String path) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("kind", kind);
        row.put("serviceName", name);
        row.put("status", status);
        row.put("path", path == null ? "" : path);
        row.put("managedId", descriptors.keySet().stream()
                .filter(id -> name.toLowerCase().contains(id.toLowerCase().split("-")[0])
                        || id.equalsIgnoreCase(name))
                .findFirst().orElse(null));
        return row;
    }

    private List<String> scanRoots() {
        List<String> roots = new ArrayList<>();
        if (props.getScanRoots() != null) props.getScanRoots().stream().filter(s -> !s.isBlank()).forEach(roots::add);
        String custom = System.getProperty("mwhub.scan-roots", "");
        if (!custom.isBlank()) roots.addAll(Arrays.asList(custom.split("[;:]")));
        if (roots.isEmpty()) {
            String home = System.getProperty("user.home");
            if (isWindows()) {
                roots.addAll(List.of(home + "/dev", home + "/apps", "C:/Program Files", "C:/Program Files (x86)"));
            } else if (isMac()) {
                roots.addAll(List.of("/opt/homebrew", "/usr/local", home + "/dev"));
            } else {
                roots.addAll(List.of("/opt", "/usr/local", home + "/dev"));
            }
        }
        return roots;
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }

    private static boolean isMac() {
        return System.getProperty("os.name", "").toLowerCase().contains("mac");
    }

    static String exec(String... cmd) {
        try {
            Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            String output = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            p.waitFor(10, TimeUnit.SECONDS);
            return output;
        } catch (Exception e) {
            return "";
        }
    }

    @SuppressWarnings("unchecked")
    private static List<Object> list(Object o) { return o instanceof List ? (List<Object>) o : List.of(); }

    /** Accept YAML sequences as well as legacy !!set mappings written by SnakeYAML. */
    private static List<String> strings(Object o) {
        if (o instanceof Collection<?> c) {
            return c.stream().filter(Objects::nonNull).map(Object::toString)
                    .map(String::trim).filter(s -> !s.isEmpty()).toList();
        }
        if (o instanceof Map<?, ?> m) {
            return m.keySet().stream().filter(Objects::nonNull).map(Object::toString)
                    .map(String::trim).filter(s -> !s.isEmpty()).toList();
        }
        return List.of();
    }

    private static String str(Object o) { return o == null ? "" : o.toString(); }
}
