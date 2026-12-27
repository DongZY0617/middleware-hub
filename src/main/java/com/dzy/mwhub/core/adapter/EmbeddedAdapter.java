package com.dzy.mwhub.core.adapter;

import com.dzy.mwhub.model.Descriptor;
import org.springframework.stereotype.Component;
import java.util.List;

/** 嵌入式组件（如业务应用内置的 Quartz）不拥有独立进程，仅展示状态与配置。 */
@Component
public class EmbeddedAdapter implements ServiceAdapter {
    @Override public boolean isRunning(Descriptor d) { return true; }
    @Override public void start(Descriptor d) { /* 随宿主应用启动 */ }
    @Override public void stop(Descriptor d) { /* 随宿主应用停止 */ }
    @Override public List<String> tailLogs(Descriptor d, int lines) { return List.of("嵌入式组件随宿主应用运行"); }
}
