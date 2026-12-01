package com.personalproject.linkdlnrefferal.util;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CsvUtilsTest {

    @Test
    void parseHandlesQuotedValuesEscapedQuotesAndNewlines() {
        String csv = "\uFEFFFirst Name,Notes\r\n"
                + "Ada,\"Met, at \"\"Analytical\"\"\nEngineers\"\" event\"\r\n";

        List<List<String>> rows = CsvUtils.parse(csv);

        assertThat(rows).hasSize(2);
        assertThat(rows.get(0)).containsExactly("First Name", "Notes");
        assertThat(rows.get(1)).containsExactly("Ada", "Met, at \"Analytical\"\nEngineers\" event");
    }

    @Test
    void formatRowEscapesValuesThatNeedQuoting() {
        String row = CsvUtils.formatRow(List.of("Ada", "Met, at \"Analytical\"\nEngineers", ""));

        assertThat(row).isEqualTo("Ada,\"Met, at \"\"Analytical\"\"\nEngineers\",");
    }

    @Test
    void parseRejectsUnclosedQuotedFields() {
        assertThatThrownBy(() -> CsvUtils.parse("First Name,Notes\r\nAda,\"unfinished"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("CSV contains an unclosed quoted field");
    }
}
