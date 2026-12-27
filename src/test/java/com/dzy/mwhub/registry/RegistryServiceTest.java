package com.dzy.mwhub.registry;

import com.dzy.mwhub.config.MwhubProperties;
import com.dzy.mwhub.model.Descriptor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RegistryServiceTest {
    @TempDir
    Path tmp;

    @Test
    void localRegistryOverridesShippedDefaults() throws Exception {
        Path base = tmp.resolve("base.yaml");
        Files.writeString(base, """
                services: []
                templates:
                  - id: mysql
                    name: MySQL
                    backend: docker
                    port: 3306
                    healthCheck: { type: tcp }
                  - id: redis
                    name: Redis
                    backend: docker
                    port: 6379
                    healthCheck: { type: tcp }
                stacks:
                  - id: basic
                    name: Basic
                    services: [mysql, redis]
                """);
        Path local = tmp.resolve("local.yaml");
        Files.writeString(local, """
                services:
                  - id: mysql
                    name: MySQL
                    backend: windows-service
                    installed: true
                    serviceName: MySQL84
                    port: 3306
                    healthCheck: { type: cli, command: "mysqladmin ping", expect: "alive" }
                stacks:
                  - id: basic
                    name: Basic (local)
                    services: [mysql]
                """);

        MwhubProperties props = new MwhubProperties();
        props.setRegistryPath(base.toString());
        props.setLocalRegistryPath(local.toString());
        props.setUserRegistryPath(tmp.resolve("user.yaml").toString());

        RegistryService registry = new RegistryService(props);
        registry.load();

        assertTrue(registry.get("mysql").isInstalled());
        assertEquals("windows-service", registry.get("mysql").getBackend());
        assertFalse(registry.get("redis").isInstalled());
        assertEquals("Basic (local)", registry.stacks().get("basic").getName());
        assertEquals(List.of("mysql"), registry.stacks().get("basic").getServices());
    }

    @Test
    void addedDescriptorIsPersistedToUserRegistry() throws Exception {
        Path base = tmp.resolve("base.yaml");
        Files.writeString(base, "services: []\ntemplates: []\nstacks: []\n");
        Path user = tmp.resolve("user.yaml");

        MwhubProperties props = new MwhubProperties();
        props.setRegistryPath(base.toString());
        props.setLocalRegistryPath(tmp.resolve("none.yaml").toString());
        props.setUserRegistryPath(user.toString());

        RegistryService first = new RegistryService(props);
        first.load();
        Descriptor d = new Descriptor();
        d.setId("rocketmq");
        d.setName("RocketMQ");
        d.setBackend("local-process");
        d.setPort(9876);
        first.add(d);
        assertTrue(Files.exists(user));

        RegistryService second = new RegistryService(props);
        second.load();
        assertNotNull(second.get("rocketmq"));
        assertEquals(9876, second.get("rocketmq").getPort());
    }

    @Test
    void rejectsUnknownBackend() {
        MwhubProperties props = new MwhubProperties();
        props.setRegistryPath(tmp.resolve("none.yaml").toString());
        props.setLocalRegistryPath(tmp.resolve("none2.yaml").toString());
        props.setUserRegistryPath(tmp.resolve("user.yaml").toString());
        RegistryService registry = new RegistryService(props);
        registry.load();
        Descriptor d = new Descriptor();
        d.setId("x");
        d.setName("X");
        d.setBackend("magic");
        assertThrows(IllegalArgumentException.class, () -> registry.add(d));
    }

    @Test
    void reloadsWhenLocalFileChanges() throws Exception {
        Path base = tmp.resolve("base.yaml");
        Files.writeString(base, """
                services: []
                templates:
                  - id: mysql
                    name: MySQL
                    backend: docker
                    port: 3306
                    healthCheck: { type: tcp }
                stacks: []
                """);
        Path local = tmp.resolve("local.yaml");
        Files.writeString(local, """
                services:
                  - id: mysql
                    name: MySQL
                    backend: windows-service
                    installed: true
                    port: 3306
                    healthCheck: { type: tcp }
                """);

        MwhubProperties props = new MwhubProperties();
        props.setRegistryPath(base.toString());
        props.setLocalRegistryPath(local.toString());
        props.setUserRegistryPath(tmp.resolve("user.yaml").toString());
        RegistryService registry = new RegistryService(props);
        registry.load();
        assertTrue(registry.get("mysql").isInstalled());
        assertFalse(registry.maybeReload());

        Files.writeString(local, "services: []\n");
        Files.setLastModifiedTime(local, java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis() + 2000));
        assertTrue(registry.maybeReload());
        assertFalse(registry.get("mysql").isInstalled());
        assertFalse(registry.maybeReload());
    }

    @Test
    void stackChangesPersistAndCanHideShippedStacks() throws Exception {
        Path base = tmp.resolve("base.yaml");
        Files.writeString(base, """
                services: []
                templates:
                  - id: mysql
                    name: MySQL
                    backend: docker
                    healthCheck: { type: tcp }
                  - id: redis
                    name: Redis
                    backend: docker
                    healthCheck: { type: tcp }
                stacks:
                  - id: basic
                    name: Basic
                    services: [mysql, redis]
                """);
        Path user = tmp.resolve("user.yaml");
        MwhubProperties props = new MwhubProperties();
        props.setRegistryPath(base.toString());
        props.setLocalRegistryPath(tmp.resolve("none.yaml").toString());
        props.setUserRegistryPath(user.toString());

        RegistryService first = new RegistryService(props);
        first.load();
        Descriptor.Stack custom = new Descriptor.Stack();
        custom.setId("custom");
        custom.setName("Custom");
        custom.setServices(List.of("mysql"));
        first.saveStack(custom);
        first.deleteStack("basic");
        assertTrue(Files.exists(user));

        RegistryService second = new RegistryService(props);
        second.load();
        assertNull(second.stacks().get("basic"));
        assertEquals("Custom", second.stacks().get("custom").getName());
        assertEquals(List.of("mysql"), second.stacks().get("custom").getServices());

        Descriptor.Stack bad = new Descriptor.Stack();
        bad.setId("bad");
        bad.setName("Bad");
        bad.setServices(List.of("unknown-service"));
        assertThrows(IllegalArgumentException.class, () -> second.saveStack(bad));
    }
}
