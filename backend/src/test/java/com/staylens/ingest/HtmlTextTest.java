package com.staylens.ingest;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HtmlTextTest {

    @Test
    void breaksBecomeNewlinesAndTagsAreDropped() {
        assertThat(HtmlText.toPlainText("<b>The space</b><br />Cozy.<br /><br /><br />Quiet &amp; clean."))
                .isEqualTo("The space\nCozy.\n\nQuiet & clean.");
    }

    @Test
    void entitiesAreUnescaped() {
        assertThat(HtmlText.toPlainText("It&#39;s &quot;great&quot; &#x2014; caf&eacute;&nbsp;nearby"))
                .isEqualTo("It's \"great\" — café nearby");
    }

    @Test
    void plainTextIsUnchangedApartFromWhitespace() {
        assertThat(HtmlText.toPlainText("  Great   place,\r\n  loved it.  ")).isEqualTo("Great place,\nloved it.");
        assertThat(HtmlText.toPlainText(null)).isEmpty();
    }
}
