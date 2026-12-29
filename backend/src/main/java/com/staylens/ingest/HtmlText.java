package com.staylens.ingest;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns the small amount of HTML found in Inside Airbnb text fields ({@code <br/>}, {@code <b>},
 * {@code &amp;}) into plain text: line-break tags become newlines, other tags are dropped,
 * entities are unescaped and runs of spaces are collapsed.
 */
public final class HtmlText {

    private static final Pattern BREAK = Pattern.compile("(?i)<\\s*(br|/p|p|/div|div|/li|li)\\b[^>]*>");
    private static final Pattern TAG = Pattern.compile("<[^>]{0,500}>");
    private static final Pattern ENTITY = Pattern.compile("&(#[xX][0-9a-fA-F]{1,6}|#\\d{1,7}|[a-zA-Z]{2,8});");
    private static final Pattern SPACES = Pattern.compile("[ \\t\\x0B\\f\\u00A0]+");
    private static final Pattern MANY_NEWLINES = Pattern.compile("\\s*\\n\\s*(\\n\\s*)+");
    private static final Pattern NEWLINE_SPACES = Pattern.compile(" *\\n *");

    private static final Map<String, String> NAMED = Map.ofEntries(
            Map.entry("amp", "&"), Map.entry("lt", "<"), Map.entry("gt", ">"),
            Map.entry("quot", "\""), Map.entry("apos", "'"), Map.entry("nbsp", " "),
            Map.entry("rsquo", "’"), Map.entry("lsquo", "‘"),
            Map.entry("rdquo", "”"), Map.entry("ldquo", "“"),
            Map.entry("ndash", "–"), Map.entry("mdash", "—"),
            Map.entry("hellip", "…"), Map.entry("eacute", "é"),
            Map.entry("egrave", "è"), Map.entry("aacute", "á"),
            Map.entry("ntilde", "ñ"), Map.entry("uuml", "ü"),
            Map.entry("ouml", "ö"), Map.entry("auml", "ä"),
            Map.entry("copy", "©"), Map.entry("reg", "®"), Map.entry("trade", "™"),
            Map.entry("deg", "°"), Map.entry("bull", "•"), Map.entry("middot", "·"));

    private HtmlText() {}

    public static String toPlainText(String html) {
        if (html == null) return "";
        String s = html.replace("\r\n", "\n").replace('\r', '\n');
        s = BREAK.matcher(s).replaceAll("\n");
        s = TAG.matcher(s).replaceAll(" ");
        s = unescape(s);
        s = SPACES.matcher(s).replaceAll(" ");
        s = NEWLINE_SPACES.matcher(s).replaceAll("\n");
        s = MANY_NEWLINES.matcher(s).replaceAll("\n\n");
        return s.strip();
    }

    static String unescape(String s) {
        if (s.indexOf('&') < 0) return s;
        Matcher m = ENTITY.matcher(s);
        StringBuilder out = new StringBuilder(s.length());
        while (m.find()) {
            String body = m.group(1);
            String rep;
            if (body.charAt(0) == '#') {
                try {
                    int cp = (body.charAt(1) == 'x' || body.charAt(1) == 'X')
                            ? Integer.parseInt(body.substring(2), 16)
                            : Integer.parseInt(body.substring(1));
                    rep = Character.isValidCodePoint(cp) ? new String(Character.toChars(cp)) : m.group();
                } catch (NumberFormatException e) {
                    rep = m.group();
                }
            } else {
                rep = NAMED.getOrDefault(body.toLowerCase(java.util.Locale.ROOT), m.group());
            }
            m.appendReplacement(out, Matcher.quoteReplacement(rep));
        }
        m.appendTail(out);
        return out.toString();
    }
}
