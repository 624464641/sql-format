package com.xh.sqlformat.console;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class ConsoleHighlighterTest {

    @Test
    public void splitPreparingAndParametersKeepSqlBodyUntouched() {
        String input = "==>  Preparing: SELECT\n"
                + "AND TRIM(p.data_unit_name) != ''\n"
                + "FROM energy_instrument_management\n"
                + "AND TRIM(p.data_unit_name) != '' ==> Parameters: 251 (Long), 3076557253308000 (Long), OLWQ2-180 (String)\n"
                + "<==    Total: 1";

        String expected = "==>  Preparing:\n"
                + "SELECT\n"
                + "AND TRIM(p.data_unit_name) != ''\n"
                + "FROM energy_instrument_management\n"
                + "AND TRIM(p.data_unit_name) != ''\n"
                + "==> Parameters: 251 (Long), 3076557253308000 (Long), OLWQ2-180 (String)\n"
                + "<==    Total: 1";

        assertEquals(expected, ConsoleHighlighter.normalizeText(input));
    }

    @Test
    public void splitSingleLineLog() {
        String input = "==>  Preparing: SELECT * FROM t WHERE id = 1 ==> Parameters: 1 (Long)";
        String expected = "==>  Preparing:\nSELECT * FROM t WHERE id = 1\n==> Parameters: 1 (Long)";
        assertEquals(expected, ConsoleHighlighter.normalizeText(input));
    }

    @Test
    public void idempotent() {
        String input = "==>  Preparing: SELECT * FROM t ==> Parameters: 1 (Long)";
        String once = ConsoleHighlighter.normalizeText(input);
        assertEquals(once, ConsoleHighlighter.normalizeText(once));
        assertEquals(once, ConsoleHighlighter.normalizeText(ConsoleHighlighter.normalizeText(once)));
    }

    @Test
    public void noSpaceAfterColon() {
        assertEquals("==> Preparing:\nSELECT 1",
                ConsoleHighlighter.normalizeText("==> Preparing:SELECT 1"));
    }

    /** 真实日志里 Parameters 打成 "= = > Parameters :"，箭头字符间带空格。 */
    @Test
    public void spacedArrowAndSpaceBeforeColon() {
        String input = "ORDER BY m.id, p.id, h.start_time= = > Parameters : 2026 (LocalDateTime), 246 (Long) <= > Total : 0";
        String expected = "ORDER BY m.id, p.id, h.start_time\n= = > Parameters : 2026 (LocalDateTime), 246 (Long)\n<= > Total : 0";
        assertEquals(expected, ConsoleHighlighter.normalizeText(input));
    }

    @Test
    public void noSpaceBeforeArrow() {
        assertEquals("SELECT 1\n==> Parameters: 1 (Long)",
                ConsoleHighlighter.normalizeText("SELECT 1==> Parameters: 1 (Long)"));
    }
}
