package com.xh.sqlformat.core;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SqlEngineTest {

    @Test
    public void myBatisLogIsInlinedAndFormatted() {
        String log = "==>  Preparing: select id, name from user where id = ? and name = ?\n"
                + "==> Parameters: 123(Long), zhangsan(String)\n";
        SqlEngine.Result result = SqlEngine.process(log, "");
        assertTrue(result.getSql(), result.getSql().contains("123"));
        assertTrue(result.getSql(), result.getSql().contains("'zhangsan'"));
        assertTrue(result.getSql(), result.getSql().contains("WHERE"));
        assertFalse(result.getSql().contains("?"));
    }

    @Test
    public void myBatisXmlPlaceholdersWithJsonParams() {
        String sql = "select * from user where id = #{id} and name = #{name}";
        SqlEngine.Result result = SqlEngine.process(sql, "{\"id\": 12, \"name\": \"O'Brien\"}");
        assertTrue(result.getSql(), result.getSql().contains("id = 12"));
        assertTrue(result.getSql(), result.getSql().contains("'O''Brien'"));
        assertFalse(result.getSql().contains("#{"));
    }

    @Test
    public void dollarPlaceholderIsRaw() {
        SqlEngine.Result result = SqlEngine.process("select ${column} from t", "{\"column\":\"create_time\"}");
        assertTrue(result.getSql(), result.getSql().contains("create_time"));
        assertFalse(result.getSql().contains("'create_time'"));
    }

    @Test
    public void jdbcQuestionMarksWithCommaList() {
        SqlEngine.Result result = SqlEngine.process("select * from t where a = ? and b = ? and c = ?",
                "1, 'hello', null");
        assertTrue(result.getSql(), result.getSql().contains("a = 1"));
        assertTrue(result.getSql(), result.getSql().contains("'hello'"));
        assertTrue(result.getSql(), result.getSql().contains("NULL"));
    }

    @Test
    public void namedParametersWithKeyValueLines() {
        SqlEngine.Result result = SqlEngine.process("select * from t where id = :id and status = :status",
                "id=9\nstatus=1");
        assertTrue(result.getSql(), result.getSql().contains("id = 9"));
        assertTrue(result.getSql(), result.getSql().contains("status = 1"));
    }

    @Test
    public void inClauseWithListParam() {
        SqlEngine.Result result = SqlEngine.process("select * from t where id in (#{ids})",
                "{\"ids\":[1,2,3]}");
        assertTrue(result.getSql(), result.getSql().contains("IN (1, 2, 3)"));
    }

    @Test
    public void placeholdersInsideStringAndCommentArePreserved() {
        String sql = "select '?' as x, #{a} -- #{a}\nfrom t where id = #{a}";
        SqlEngine.Result result = SqlEngine.process(sql, "a=7");
        assertTrue(result.getSql(), result.getSql().contains("'?'"));
        assertTrue(result.getSql(), result.getSql().contains("-- #{a}"));
        assertTrue(result.getSql(), result.getSql().contains("id = 7"));
    }

    @Test
    public void crudFormatting() {
        assertTrue(SqlEngine.process("update t set a = 1, b = 2 where id = 3", "").getSql().contains("UPDATE"));
        assertTrue(SqlEngine.process("delete from t where id = 3", "").getSql().contains("DELETE FROM"));
        assertTrue(SqlEngine.process("insert into t (a,b) values (1,2)", "").getSql().contains("INSERT INTO"));
    }
}
