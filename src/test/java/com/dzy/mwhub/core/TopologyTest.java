package com.dzy.mwhub.core;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class TopologyTest {
    @Test
    void sortsDependenciesBeforeDependents() {
        Map<String, List<String>> deps = Map.of(
                "seata", List.of("nacos", "mysql"),
                "nacos", List.of("mysql"),
                "mysql", List.of());
        List<String> order = Topology.sort(List.of("seata", "nacos", "mysql"), deps);
        assertEquals("mysql", order.get(0));
        assertEquals("nacos", order.get(1));
        assertEquals("seata", order.get(2));
    }

    @Test
    void ignoresDependenciesOutsideTheRequestedSet() {
        Map<String, List<String>> deps = Map.of("xxl-job", List.of("mysql"));
        assertEquals(List.of("xxl-job"), Topology.sort(List.of("xxl-job"), deps));
    }

    @Test
    void rejectsCycles() {
        Map<String, List<String>> deps = Map.of(
                "a", List.of("b"),
                "b", List.of("a"));
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> Topology.sort(List.of("a", "b"), deps));
        assertTrue(ex.getMessage().contains("循环依赖"));
    }
}
