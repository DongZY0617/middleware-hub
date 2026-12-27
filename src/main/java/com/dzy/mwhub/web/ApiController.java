package com.dzy.mwhub.web;

import com.dzy.mwhub.core.Orchestrator;
import com.dzy.mwhub.core.Topology;
import com.dzy.mwhub.model.Descriptor;
import com.dzy.mwhub.registry.RegistryService;
import com.dzy.mwhub.store.SqliteStore;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api")
public class ApiController {
    private final Orchestrator orchestrator;
    private final RegistryService registry;
    private final SqliteStore store;
    private final SseHub sse;

    public ApiController(Orchestrator orchestrator, RegistryService registry, SqliteStore store, SseHub sse) {
        this.orchestrator = orchestrator;
        this.registry = registry;
        this.store = store;
        this.sse = sse;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of("ok", true, "service", "middleware-hub", "bind", "127.0.0.1");
    }

    @GetMapping("/state")
    public Map<String, Object> state() { return orchestrator.snapshot(); }

    @GetMapping(value = "/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter events() { return sse.subscribe(); }

    @GetMapping("/blocks")
    public Map<String, Object> blocks(@RequestParam(defaultValue = "30") int limit) {
        return Map.of("items", store.latestBlocks(limit));
    }

    @GetMapping("/audit")
    public Map<String, Object> audit(@RequestParam(defaultValue = "50") int limit) {
        return Map.of("items", store.latestAudit(limit));
    }

    @GetMapping("/services/{id}/logs")
    public Map<String, Object> logs(@PathVariable String id, @RequestParam(defaultValue = "80") int tail) {
        return Map.of("id", id, "lines", orchestrator.logs(id, tail));
    }

    @PostMapping("/services/{id}/start")
    public ResponseEntity<Map<String, Object>> start(@PathVariable String id) {
        try {
            boolean ok = orchestrator.startService(id);
            return ResponseEntity.ok(Map.of("ok", ok, "id", id));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "error", e.getMessage()));
        }
    }

    @PostMapping("/services/{id}/stop")
    public ResponseEntity<Map<String, Object>> stop(@PathVariable String id) {
        try {
            boolean ok = orchestrator.stopService(id);
            return ResponseEntity.ok(Map.of("ok", ok, "id", id));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "error", e.getMessage()));
        }
    }

    @PostMapping("/stacks/{id}/up")
    public ResponseEntity<Map<String, Object>> stackUp(@PathVariable String id) {
        try {
            orchestrator.startStack(id);
            store.audit("local", "启动场景", id, "");
            return ResponseEntity.ok(Map.of("ok", true, "accepted", true, "stack", id));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "error", e.getMessage()));
        }
    }

    @PostMapping("/stacks/{id}/down")
    public ResponseEntity<Map<String, Object>> stackDown(@PathVariable String id) {
        try {
            orchestrator.stopStack(id);
            return ResponseEntity.ok(Map.of("ok", true, "accepted", true, "stack", id));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "error", e.getMessage()));
        }
    }

    @GetMapping("/stacks/{id}/config")
    public ResponseEntity<Map<String, Object>> config(@PathVariable String id) {
        try {
            return ResponseEntity.ok(Map.of("ok", true, "stack", id, "yaml", orchestrator.configYaml(id)));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "error", e.getMessage()));
        }
    }

    @GetMapping("/stacks/{id}/topology")
    public ResponseEntity<Map<String, Object>> topology(@PathVariable String id) {
        Descriptor.Stack s = registry.stacks().get(id);
        if (s == null) return ResponseEntity.badRequest().body(Map.of("ok", false, "error", "未知场景: " + id));
        Map<String, List<String>> deps = registry.descriptors().entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, e -> e.getValue().getDependsOn(), (a, b) -> a, LinkedHashMap::new));
        try {
            List<String> order = Topology.sort(s.getServices(), deps);
            return ResponseEntity.ok(Map.of("ok", true, "order", order, "cycles", false));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.ok(Map.of("ok", false, "error", e.getMessage(), "cycles", true));
        }
    }

    @GetMapping("/scan")
    public Map<String, Object> scan() {
        return Map.of("ok", true, "services", registry.scanLocal());
    }

    @PostMapping("/registry")
    public ResponseEntity<Map<String, Object>> add(@RequestBody Descriptor d) {
        try {
            Descriptor saved = registry.add(d);
            return ResponseEntity.ok(Map.of("ok", true, "id", saved.getId()));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "error", e.getMessage()));
        }
    }

    @PostMapping("/registry/reload")
    public ResponseEntity<Map<String, Object>> reloadRegistry() {
        try {
            registry.reload();
            orchestrator.syncRegistry();
            store.audit("local", "重载注册表", "registry", "");
            sse.publish(Map.of("type", "state", "id", "registry", "title", "重载注册表", "detail", "注册表已从磁盘重新加载"));
            return ResponseEntity.ok(Map.of("ok", true,
                    "services", registry.snapshotDescriptors().size(),
                    "stacks", registry.snapshotStacks().size()));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "error", e.getMessage()));
        }
    }

    @PostMapping("/stacks")
    public ResponseEntity<Map<String, Object>> saveStack(@RequestBody Descriptor.Stack stack) {
        try {
            Descriptor.Stack saved = registry.saveStack(stack);
            store.audit("local", "保存场景", saved.getId(), String.join(", ", saved.getServices()));
            sse.publish(Map.of("type", "state", "id", saved.getId(), "title", "场景已保存", "detail", saved.getName()));
            return ResponseEntity.ok(Map.of("ok", true, "id", saved.getId()));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "error", e.getMessage()));
        }
    }

    @DeleteMapping("/stacks/{id}")
    public ResponseEntity<Map<String, Object>> deleteStack(@PathVariable String id) {
        try {
            registry.deleteStack(id);
            store.audit("local", "删除场景", id, "");
            sse.publish(Map.of("type", "state", "id", id, "title", "场景已删除", "detail", id));
            return ResponseEntity.ok(Map.of("ok", true, "id", id));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "error", e.getMessage()));
        }
    }
}
