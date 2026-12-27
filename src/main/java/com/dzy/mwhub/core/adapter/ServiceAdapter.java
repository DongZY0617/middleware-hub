package com.dzy.mwhub.core.adapter;

import com.dzy.mwhub.model.Descriptor;
import java.util.List;

public interface ServiceAdapter {
    boolean isRunning(Descriptor d);
    void start(Descriptor d) throws Exception;
    void stop(Descriptor d) throws Exception;
    List<String> tailLogs(Descriptor d, int lines);
    default Long pid(Descriptor d) { return null; }
}
