package com.dzy.mwhub.core.adapter;

import java.io.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public final class FileTail {
    private FileTail() {}

    public static List<String> read(Path path, int limit) {
        if (path == null || !Files.exists(path)) return List.of();
        try {
            Charset cs = System.getProperty("os.name", "").toLowerCase().contains("win") && path.toString().toLowerCase().contains("server_log")
                    ? Charset.defaultCharset() : StandardCharsets.UTF_8;
            try (BufferedReader r = Files.newBufferedReader(path, cs)) {
                Deque<String> ring = new ArrayDeque<>();
                String line;
                while ((line = r.readLine()) != null) {
                    if (ring.size() >= limit) ring.pollFirst();
                    ring.addLast(line);
                }
                return new ArrayList<>(ring);
            }
        } catch (IOException e) {
            return List.of("读取日志失败: " + e.getMessage());
        }
    }
}
