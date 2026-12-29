package com.staylens.ask;

/** Plain-text truncation for excerpts and citation snippets. */
final class Snippets {

    private Snippets() {}

    static String plainSnippet(String text, int max) {
        if (text == null) return "";
        String clean = text.strip();
        if (clean.length() <= max) return clean;
        int cut = clean.lastIndexOf(' ', max);
        return clean.substring(0, cut > max / 2 ? cut : max).stripTrailing() + "…";
    }
}
