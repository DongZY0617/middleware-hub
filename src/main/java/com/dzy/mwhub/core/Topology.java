package com.dzy.mwhub.core;

import java.util.*;

public final class Topology {
    private Topology() {}

    /** 拓扑排序：依赖先于依赖方。returns ids in start order. */
    public static List<String> sort(Collection<String> ids, Map<String, List<String>> deps) {
        Set<String> all = new LinkedHashSet<>(ids);
        Set<String> visiting = new HashSet<>();
        Set<String> visited = new HashSet<>();
        List<String> out = new ArrayList<>();
        for (String id : all) visit(id, all, deps, visiting, visited, out);
        return out;
    }

    private static void visit(String id, Set<String> all, Map<String, List<String>> deps,
                              Set<String> visiting, Set<String> visited, List<String> out) {
        if (visited.contains(id)) return;
        if (!visiting.add(id)) throw new IllegalArgumentException("检测到循环依赖: " + id);
        for (String d : deps.getOrDefault(id, List.of())) {
            if (all.contains(d)) visit(d, all, deps, visiting, visited, out);
        }
        visiting.remove(id);
        visited.add(id);
        out.add(id);
    }
}
