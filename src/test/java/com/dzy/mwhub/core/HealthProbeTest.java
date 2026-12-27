package com.dzy.mwhub.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HealthProbeTest {

    @Test
    void tokenizeKeepsQuotedExecutablePathWithSpaces() {
        List<String> tokens = HealthProbe.tokenize(
                "\"C:\\Program Files\\Redis\\redis-cli.exe\" -h 127.0.0.1 -p 6379 ping");
        assertEquals(List.of("C:\\Program Files\\Redis\\redis-cli.exe", "-h", "127.0.0.1", "-p", "6379", "ping"), tokens);
    }

    @Test
    void tokenizeHandlesSimpleCommand() {
        assertEquals(List.of("redis-cli", "-h", "127.0.0.1", "ping"),
                HealthProbe.tokenize("  redis-cli   -h 127.0.0.1 ping  "));
    }

    @Test
    void directCommandDoesNotGoThroughShell() {
        List<String> cmd = HealthProbe.cliProcess("\"C:\\Program Files\\MySQL\\mysqladmin.exe\" -h 127.0.0.1 ping").command();
        assertEquals("C:\\Program Files\\MySQL\\mysqladmin.exe", cmd.get(0));
        assertEquals(4, cmd.size());
    }

    @Test
    void shellSyntaxFallsBackToPlatformShell() {
        String raw = "echo PONG | findstr PONG";
        List<String> cmd = HealthProbe.cliProcess(raw).command();
        assertEquals(3, cmd.size());
        assertEquals(raw, cmd.get(2));
        boolean windows = System.getProperty("os.name", "").toLowerCase().contains("win");
        assertEquals(windows ? "cmd" : "sh", cmd.get(0));
        assertTrue(cmd.get(1).equals(windows ? "/c" : "-c"));
    }
}
