package com.xh.sqlformat.console;

import com.intellij.execution.filters.ConsoleFilterProvider;
import com.intellij.execution.filters.Filter;
import com.intellij.openapi.project.Project;
import org.jetbrains.annotations.NotNull;

/** 注册控制台过滤器：让 MyBatis / SQL 日志打印出来时自动着色。 */
public final class SqlConsoleFilterProvider implements ConsoleFilterProvider {

    @Override
    public Filter[] getDefaultFilters(@NotNull Project project) {
        return new Filter[]{new SqlConsoleFilter()};
    }
}
