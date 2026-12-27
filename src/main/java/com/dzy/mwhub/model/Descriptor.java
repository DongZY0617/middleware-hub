package com.dzy.mwhub.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class Descriptor {
    private String id;
    private String name;
    private String category;
    private String version = "";
    private String backend = "local-process";
    private boolean installed = true;
    private int port;
    private int memoryMb;
    private String home = "";
    private String serviceName;
    private String configFile;
    private String dataDir;
    private String logFile;
    private String start = "";
    private String stop = "";
    private String adminUrl;
    private String composeFile;
    private String composeService;
    private String containerName;
    private String configTemplate = "";
    private List<String> dependsOn = new ArrayList<>();
    private HealthSpec healthCheck = new HealthSpec();
    private Map<String, String> legacyScripts = new LinkedHashMap<>();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getVersion() { return version; }
    public void setVersion(String version) { this.version = version; }
    public String getBackend() { return backend; }
    public void setBackend(String backend) { this.backend = backend; }
    public boolean isInstalled() { return installed; }
    public void setInstalled(boolean installed) { this.installed = installed; }
    public int getPort() { return port; }
    public void setPort(int port) { this.port = port; }
    public int getMemoryMb() { return memoryMb; }
    public void setMemoryMb(int memoryMb) { this.memoryMb = memoryMb; }
    public String getHome() { return home; }
    public void setHome(String home) { this.home = home; }
    public String getServiceName() { return serviceName; }
    public void setServiceName(String serviceName) { this.serviceName = serviceName; }
    public String getConfigFile() { return configFile; }
    public void setConfigFile(String configFile) { this.configFile = configFile; }
    public String getDataDir() { return dataDir; }
    public void setDataDir(String dataDir) { this.dataDir = dataDir; }
    public String getLogFile() { return logFile; }
    public void setLogFile(String logFile) { this.logFile = logFile; }
    public String getStart() { return start; }
    public void setStart(String start) { this.start = start; }
    public String getStop() { return stop; }
    public void setStop(String stop) { this.stop = stop; }
    public String getAdminUrl() { return adminUrl; }
    public void setAdminUrl(String adminUrl) { this.adminUrl = adminUrl; }
    public String getComposeFile() { return composeFile; }
    public void setComposeFile(String composeFile) { this.composeFile = composeFile; }
    public String getComposeService() { return composeService; }
    public void setComposeService(String composeService) { this.composeService = composeService; }
    public String getContainerName() { return containerName; }
    public void setContainerName(String containerName) { this.containerName = containerName; }
    public String getConfigTemplate() { return configTemplate; }
    public void setConfigTemplate(String configTemplate) { this.configTemplate = configTemplate; }
    public List<String> getDependsOn() { return dependsOn; }
    public void setDependsOn(List<String> dependsOn) { this.dependsOn = dependsOn == null ? new ArrayList<>() : dependsOn; }
    public HealthSpec getHealthCheck() { return healthCheck; }
    public void setHealthCheck(HealthSpec healthCheck) { this.healthCheck = healthCheck == null ? new HealthSpec() : healthCheck; }
    public Map<String, String> getLegacyScripts() { return legacyScripts; }
    public void setLegacyScripts(Map<String, String> legacyScripts) { this.legacyScripts = legacyScripts == null ? new LinkedHashMap<>() : legacyScripts; }

    public static class HealthSpec {
        private String type = "tcp";
        private String command;
        private String expect;
        private String url;
        private int expectStatus = 200;

        public String getType() { return type; }
        public void setType(String type) { this.type = type; }
        public String getCommand() { return command; }
        public void setCommand(String command) { this.command = command; }
        public String getExpect() { return expect; }
        public void setExpect(String expect) { this.expect = expect; }
        public String getUrl() { return url; }
        public void setUrl(String url) { this.url = url; }
        public int getExpectStatus() { return expectStatus; }
        public void setExpectStatus(int expectStatus) { this.expectStatus = expectStatus; }
    }

    public static class Stack {
        private String id;
        private String name;
        private String description = "";
        private List<String> services = new ArrayList<>();
        private Object launchTargets;

        public String getId() { return id; }
        public void setId(String id) { this.id = id; }
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
        public List<String> getServices() { return services; }
        public void setServices(List<String> services) { this.services = services == null ? new ArrayList<>() : services; }
        public Object getLaunchTargets() { return launchTargets; }
        public void setLaunchTargets(Object launchTargets) { this.launchTargets = launchTargets; }
    }
}
