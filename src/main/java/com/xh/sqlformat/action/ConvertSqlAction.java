package com.xh.sqlformat.action;

import com.intellij.notification.NotificationGroupManager;
import com.intellij.notification.NotificationType;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.ide.CopyPasteManager;
import com.intellij.openapi.project.Project;
import com.xh.sqlformat.core.SqlEngine;
import org.jetbrains.annotations.NotNull;

/**
 * 编辑器 / 控制台右键：直接把选中的 SQL 日志转成可执行 SQL，不弹确认框。
 * 普通编辑器：替换选中内容；控制台（只读）：复制到剪贴板。
 * 控制台日志本身由 SqlConsoleFilter 自动着色，无需打开任何工具窗口。
 */
public class ConvertSqlAction extends AnAction {

    @Override
    public void actionPerformed(@NotNull AnActionEvent event) {
        Project project = event.getProject();
        Editor editor = event.getData(CommonDataKeys.EDITOR);
        if (project == null || editor == null) {
            return;
        }

        Document document = editor.getDocument();
        boolean writable = document.isWritable();
        String selected = editor.getSelectionModel().getSelectedText();
        if (selected == null || selected.trim().isEmpty()) {
            selected = document.getText();
        }
        final int start = editor.getSelectionModel().getSelectionStart();
        final int end = editor.getSelectionModel().getSelectionEnd();

        SqlEngine.Result result = SqlEngine.process(selected, "");
        String sql = result.getSql();
        if (sql == null || sql.trim().isEmpty()) {
            return;
        }

        String message;
        if (writable) {
            final String target = sql;
            WriteCommandAction.runWriteCommandAction(
                    project, () -> document.replaceString(start, end, target));
            message = "已转换并替换选中内容";
        } else {
            CopyPasteManager.copyTextToClipboard(sql);
            message = result.hasWarnings()
                    ? "已转换并复制：" + String.join("；", result.getWarnings())
                    : "已转换 SQL 并复制到剪贴板";
        }

        NotificationGroupManager.getInstance()
                .getNotificationGroup("XH SQL")
                .createNotification(message, NotificationType.INFORMATION)
                .notify(project);
    }

    @Override
    public void update(@NotNull AnActionEvent event) {
        event.getPresentation().setEnabled(event.getProject() != null
                && event.getData(CommonDataKeys.EDITOR) != null);
    }
}
