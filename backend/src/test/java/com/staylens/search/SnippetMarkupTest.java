package com.staylens.search;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SnippetMarkupTest {

    @Test
    void escapesHtmlAndOnlyEmitsMarkTags() {
        String headline = "a < b & \u0001hot\u0002 <img src=x onerror=alert(1)> \"q\" 'x'";
        assertThat(HybridSearchRepository.markup(headline))
                .isEqualTo("a &lt; b &amp; <mark>hot</mark> &lt;img src=x onerror=alert(1)&gt; &quot;q&quot; &#39;x&#39;");
    }

    @Test
    void restoresRedactionTokenCutByHeadlineFragment() {
        assertThat(HybridSearchRepository.markup("HOST]’s house … ask NAME] and [GUEST]"))
                .isEqualTo("[HOST]’s house … ask [NAME] and [GUEST]");
    }

    @Test
    void truncatesOnWordBoundaryWithEllipsis() {
        String text = "word ".repeat(100);
        String t = HybridSearchRepository.truncate(text, 200);
        assertThat(t).endsWith("…").hasSizeLessThanOrEqualTo(201);
        assertThat(HybridSearchRepository.truncate("short", 200)).isEqualTo("short");
    }

    @Test
    void escapeStripsControlCharacters() {
        assertThat(Html.escape("a\u0007b\nc")).isEqualTo("a b\nc");
    }
}
