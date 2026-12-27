package com.dzy.mwhub.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "mwhub")
public class MwhubProperties {
    private String registryPath = "registry/middlewares.yaml";
    private String localRegistryPath = "registry/middlewares.local.yaml";
    private String userRegistryPath;
    private java.util.List<String> scanRoots = new java.util.ArrayList<>();
    private String dbPath;
    private String logDir;
    private long commandTimeoutMs = 15000;
    private long healthTimeoutMs = 15000;
    private int healthRetries = 3;

    public String getRegistryPath() { return registryPath; }
    public void setRegistryPath(String registryPath) { this.registryPath = registryPath; }
    public String getUserRegistryPath() { return userRegistryPath; }
    public void setUserRegistryPath(String userRegistryPath) { this.userRegistryPath = userRegistryPath; }
    public String getLocalRegistryPath() { return localRegistryPath; }
    public void setLocalRegistryPath(String localRegistryPath) { this.localRegistryPath = localRegistryPath; }
    public java.util.List<String> getScanRoots() { return scanRoots; }
    public void setScanRoots(java.util.List<String> scanRoots) { this.scanRoots = scanRoots; }
    public String getDbPath() { return dbPath; }
    public void setDbPath(String dbPath) { this.dbPath = dbPath; }
    public String getLogDir() { return logDir; }
    public void setLogDir(String logDir) { this.logDir = logDir; }
    public long getCommandTimeoutMs() { return commandTimeoutMs; }
    public void setCommandTimeoutMs(long commandTimeoutMs) { this.commandTimeoutMs = commandTimeoutMs; }
    public long getHealthTimeoutMs() { return healthTimeoutMs; }
    public void setHealthTimeoutMs(long healthTimeoutMs) { this.healthTimeoutMs = healthTimeoutMs; }
    public int getHealthRetries() { return healthRetries; }
    public void setHealthRetries(int healthRetries) { this.healthRetries = healthRetries; }
}
