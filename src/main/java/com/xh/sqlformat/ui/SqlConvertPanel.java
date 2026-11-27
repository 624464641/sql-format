package com.xh.sqlformat.ui;

import com.intellij.openapi.ide.CopyPasteManager;
import com.intellij.openapi.project.Project;
import com.intellij.ui.JBColor;
import com.intellij.util.ui.JBUI;
import com.xh.sqlformat.core.SqlEngine;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.datatransfer.StringSelection;

/** 工具窗口的主面板。 */
public class SqlConvertPanel extends JPanel {

    private final SqlEditorField inputField;
    private final JTextArea paramsArea;
    private final SqlEditorField outputField;
    private final JLabel statusLabel;

    public SqlConvertPanel(Project project, String initialInput, String initialParams) {
        super(new GridBagLayout());
        setBorder(JBUI.Borders.empty(8));

        inputField = new SqlEditorField(project, initialInput == null ? "" : initialInput);
        paramsArea = new JTextArea(initialParams == null ? "" : initialParams, 3, 0);
        paramsArea.setLineWrap(true);
        paramsArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        paramsArea.setBorder(JBUI.Borders.empty(4));
        outputField = new SqlEditorField(project, "");
        outputField.setViewer(true);
        statusLabel = new JLabel("粘贴 SQL / MyBatis 日志，填写参数后点击「格式化并拼接」");
        statusLabel.setBorder(JBUI.Borders.emptyTop(4));

        JButton convertButton = new JButton("格式化并拼接");
        convertButton.addActionListener(e -> process());
        JButton copyButton = new JButton("复制结果");
        copyButton.addActionListener(e -> copyResult());
        JButton clearButton = new JButton("清空");
        clearButton.addActionListener(e -> clear());

        JPanel buttons = new JPanel();
        buttons.add(convertButton);
        buttons.add(copyButton);
        buttons.add(clearButton);

        int row = 0;
        addRow(new JLabel("原始 SQL / MyBatis 日志（Ctrl+Enter 执行转换）"), row++, 0.0, GridBagConstraints.NONE);
        addRow(wrap(inputField), row++, 1.0, GridBagConstraints.BOTH);
        addRow(new JLabel("参数（JSON / key=value / MyBatis Parameters 片段 / 逗号分隔值）"), row++, 0.0, GridBagConstraints.NONE);
        addRow(new JScrollPane(paramsArea), row++, 0.35, GridBagConstraints.BOTH);
        addRow(buttons, row++, 0.0, GridBagConstraints.NONE);
        addRow(new JLabel("可执行 SQL（彩色高亮，可直接复制执行）"), row++, 0.0, GridBagConstraints.NONE);
        addRow(wrap(outputField), row++, 1.0, GridBagConstraints.BOTH);
        addRow(statusLabel, row, 0.0, GridBagConstraints.NONE);

        inputField.registerKeyboardAction(e -> process(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.CTRL_DOWN_MASK),
                JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
    }

    public String getInputText() {
        return inputField.getText();
    }

    public String getParamsText() {
        return paramsArea.getText();
    }

    public String getResultText() {
        return outputField.getText();
    }

    public SqlEngine.Result process() {
        SqlEngine.Result result = SqlEngine.process(getInputText(), getParamsText());
        outputField.setText(result.getSql());
        if (result.hasWarnings()) {
            statusLabel.setText("提示：" + String.join("；", result.getWarnings()));
        } else {
            statusLabel.setText("已生成可执行 SQL（彩色高亮）");
        }
        return result;
    }

    /** 供右键动作调用：只把结果填进高亮展示区。 */
    public void showResult(String sql) {
        outputField.setText(sql == null ? "" : sql);
        statusLabel.setText("已生成可执行 SQL（彩色高亮，可直接复制）");
    }

    public void copyResult() {
        String sql = getResultText();
        if (!sql.trim().isEmpty()) {
            CopyPasteManager.getInstance().setContents(new StringSelection(sql));
            statusLabel.setText("结果已复制到剪贴板");
        }
    }

    public void clear() {
        inputField.setText("");
        paramsArea.setText("");
        outputField.setText("");
        statusLabel.setText("已清空");
    }

    private JComponent wrap(JComponent component) {
        JScrollPane scroll = new JScrollPane(component);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setBackground(JBColor.background());
        return scroll;
    }

    private void addRow(JComponent component, int row, double weightY, int fill) {
        GridBagConstraints gc = new GridBagConstraints();
        gc.gridx = 0;
        gc.gridy = row;
        gc.weightx = 1;
        gc.weighty = weightY;
        gc.fill = fill;
        gc.anchor = GridBagConstraints.WEST;
        gc.insets = new Insets(3, 0, 6, 0);
        add(component, gc);
    }
}
