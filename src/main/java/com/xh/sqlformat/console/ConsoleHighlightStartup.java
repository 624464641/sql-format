package com.xh.sqlformat.console;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.startup.StartupActivity;
import org.jetbrains.annotations.NotNull;

/** 应用启动后安装控制台高亮监听器。 */
public final class ConsoleHighlightStartup implements StartupActivity {

    @Override
    public void runActivity(@NotNull Project project) {
        ConsoleHighlighter.getInstance().install();
    }
}
