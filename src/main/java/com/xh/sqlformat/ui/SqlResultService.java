package com.xh.sqlformat.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowManager;
import org.jetbrains.annotations.NotNull;

/**
 * 保存当前项目的 XH SQL 工具窗口面板，供右键动作把转换结果送进带高亮的展示区。
 */
public final class SqlResultService {

    private final Project project;
    private SqlConvertPanel panel;
    private String pendingResult;

    public SqlResultService(@NotNull Project project) {
        this.project = project;
    }

    public static SqlResultService getInstance(@NotNull Project project) {
        return project.getService(SqlResultService.class);
    }

    /** 工具窗口创建时注册面板。 */
    public void registerPanel(SqlConvertPanel panel) {
        this.panel = panel;
        if (pendingResult != null) {
            panel.showResult(pendingResult);
            pendingResult = null;
        }
    }

    /**
     * 显示转换结果：自动激活工具窗口并把 SQL 填进彩色展示区。
     * 如果窗口还没创建，先记下结果，等窗口创建时再填。
     */
    public void showResult(String sql) {
        if (panel != null) {
            panel.showResult(sql);
        } else {
            pendingResult = sql;
        }
        ToolWindow window = ToolWindowManager.getInstance(project).getToolWindow("XH SQL");
        if (window != null) {
            window.activate(() -> { }, true);
        }
    }
}
