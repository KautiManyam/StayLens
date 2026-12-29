package com.staylens.ingest;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Removes personal data from review text before it is stored. Pure Java, no network.
 *
 * <p>Passes, in order:
 * <ol>
 *   <li>contact details: {@code [EMAIL]}, {@code [URL]}, {@code [PHONE]} (US and international),
 *       {@code [ADDRESS]} (street-address-like patterns and PO boxes);</li>
 *   <li>the review's own reviewer name as {@code [GUEST]} and the listing's host name as
 *       {@code [HOST]} (case-insensitive, whole words);</li>
 *   <li>any other capitalised word in the bundled list of ~5,000 common first names as
 *       {@code [NAME]}. Names that are also common English words, months, places or brands
 *       ({@code name_common_words.txt}: "Grace", "May", "Will", "Rose", "Summer", "Bill",
 *       "Charlotte"...) are only replaced when a strong name cue is present ("our host Will",
 *       "Thanks, Grace!", "[NAME] and Rose"), so "Grace period" and "May was lovely" stay
 *       unchanged. Sentence-initial words that are common English words are never replaced on
 *       their own. Words inside known place/brand phrases ({@code name_protected_phrases.txt}:
 *       "Trader Joe's", "Max Patch") are left alone.</li>
 * </ol>
 * Instances are immutable and thread-safe.
 */
public final class Redactor {

    public enum Type { EMAIL, URL, PHONE, ADDRESS, GUEST, HOST, NAME }

    /** Redacted text plus how many replacements of each type were made. */
    public record Result(String text, Map<Type, Integer> counts) {
        public int total() {
            return counts.values().stream().mapToInt(Integer::intValue).sum();
        }

        public int count(Type type) {
            return counts.getOrDefault(type, 0);
        }
    }

    // ---- contact-detail patterns ----

    private static final Pattern EMAIL = Pattern.compile(
            "(?i)(?<![\\w.%+-])[a-z0-9._%+_-]+@[a-z0-9-]+(?:\\.[a-z0-9-]+)*\\.[a-z]{2,}\\b"
                    + "|(?i)\\b[a-z0-9._%+-]+\\s*(?:\\(at\\)|\\[at\\])\\s*[a-z0-9-]+\\s*(?:\\.|\\(dot\\)|\\[dot\\]|\\s+dot\\s+)\\s*[a-z]{2,6}\\b"
                    + "|(?i)\\b[a-z0-9._%+-]+\\s+at\\s+[a-z0-9-]+\\s+dot\\s+(?:com|net|org|edu)\\b");

    private static final String TLDS = "com|net|org|io|co|us|edu|gov|info|biz|me|ly|app|site|online|travel|rentals";

    private static final Pattern URL = Pattern.compile(
            "(?i)\\b(?:https?://|www\\.)[^\\s<>\"]+"
                    + "|(?i)\\b[a-z0-9][a-z0-9-]*(?:\\.[a-z0-9-]+)*\\.(?:" + TLDS + ")\\b(?:/[^\\s<>\"]*)?");

    private static final Pattern PHONE = Pattern.compile(
            // international: +44 20 7946 0958, +33 (0)1 23 45 67 89
            "(?<![\\w+])\\+\\d{1,3}(?:[\\s.-]?\\(?\\d{1,4}\\)?){2,6}(?!\\d)"
                    // North American: (828) 555-1234, 828.555.1234, 8285551234, +1 828 555 1234
                    + "|(?<![\\w$])(?:1[\\s.-]?)?\\(?\\d{3}\\)?[\\s.-]?\\d{3}[\\s.-]?\\d{4}(?![\\w])"
                    // local 7-digit: 555-1234
                    + "|(?<![\\w$.-])\\d{3}[.-]\\d{4}(?![\\w.-])");

    private static final String STREET_TYPES = "Street|St|Avenue|Ave|Road|Rd|Drive|Dr|Lane|Ln|Boulevard|Blvd|Court|Ct"
            + "|Circle|Cir|Way|Place|Pl|Terrace|Ter|Trail|Trl|Loop|Pike|Square|Sq|Alley|Cove|Crossing|Hollow|Ridge Rd";

    private static final Pattern ADDRESS = Pattern.compile(
            "\\b\\d{1,6}[A-Za-z]?\\s+(?:[NSEW]\\.?\\s+)?(?:[A-Z][A-Za-z'-]*\\s+){1,4}(?:" + STREET_TYPES + ")\\b\\.?"
                    + "(?:,?\\s*(?:Apt|Apartment|Unit|Suite|Ste|#)\\.?\\s*#?[A-Za-z0-9-]+)?"
                    + "|(?i)\\bP\\.?\\s?O\\.?\\s*Box\\s+\\d+");

    // ---- person-name machinery ----

    /** Word tokens for the person-name pass ("&" is a token so "Will & [NAME]" chains work). */
    private static final Pattern TOKEN = Pattern.compile("\\p{L}[\\p{L}\\p{M}]*|&");
    private static final Pattern CONTRACTION = Pattern.compile("^['’](?:t|ll|re|ve|d|m)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern NAME_SPLIT = Pattern.compile("\\s*(?:&|\\+|/|,|\\band\\b|\\bund\\b|\\by\\b|\\bet\\b)\\s*",
            Pattern.CASE_INSENSITIVE);

    /** Previous word that marks the next capitalised word as a person's name. */
    private static final Set<String> CUE_BEFORE = Set.of(
            "mr", "mrs", "ms", "miss", "dr", "host", "hosts", "hostess", "cohost", "cohosts", "hi", "hello",
            "hey", "dear", "thanks", "thx", "ty", "named", "manager", "owner", "owners", "husband", "wife",
            "partner", "son", "daughter", "brother", "sister", "friend", "uncle", "aunt", "grandma",
            "grandpa", "mom", "dad", "boyfriend", "girlfriend", "fiance", "fiancé", "fiancée");

    /** Common English words that must not be read as names at the start of a sentence. */
    private static final Set<String> SENTENCE_START_WORDS = Set.of(
            "so", "do", "my", "an", "as", "at", "in", "on", "or", "if", "no", "ok", "oh", "we", "us", "go",
            "very", "great", "nice", "lovely", "perfect", "super", "clean", "cozy", "cute", "best", "thanks",
            "wonderful", "amazing", "beautiful", "quiet", "easy", "close", "excellent", "highly", "awesome");

    /** First names that are also everyday lower-case words; a host/guest with this name only matches capitalised. */
    private static final Set<String> LOWERCASE_WORDS = Set.of(
            "pat", "sue", "rob", "bob", "drew", "jack", "mark", "frank", "guy", "ray", "grant", "dean", "gene",
            "van", "mac", "jean", "sandy", "carol", "iris", "lily", "dawn", "terry", "kelly", "crystal", "ivy",
            "joy", "hope", "faith", "grace", "rose", "will", "may", "bill", "art", "don", "chase", "rich", "max");

    private final Set<String> firstNames;
    private final Set<String> commonWordNames;
    private final List<Pattern> protectedPhrases;

    public Redactor(Set<String> firstNames, Set<String> commonWordNames, List<String> protectedPhrases) {
        this.firstNames = lowerAll(firstNames);
        this.commonWordNames = lowerAll(commonWordNames);
        List<Pattern> phrases = new ArrayList<>();
        for (String phrase : protectedPhrases) {
            phrases.add(Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(phrase) + "(?![\\p{L}\\p{N}])",
                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE));
        }
        this.protectedPhrases = List.copyOf(phrases);
    }

    /** Loads the bundled word lists from the classpath. */
    public static Redactor fromClasspath() {
        return new Redactor(
                new HashSet<>(readResource("/first_names.txt")),
                new HashSet<>(readResource("/name_common_words.txt")),
                readResource("/name_protected_phrases.txt"));
    }

    public int firstNameCount() {
        return firstNames.size();
    }

    /**
     * @param text         plain-text review (HTML already stripped)
     * @param reviewerName the review's own reviewer_name (may be null)
     * @param hostName     the listing's host_name (may be null)
     */
    public Result redact(String text, String reviewerName, String hostName) {
        return redact(text, reviewerName, hostName, null);
    }

    /** Callback for auditing the name pass offline: every capitalised first-name word and what became of it. */
    interface NameAudit {
        /** @param decision the placeholder type, or null when the word was kept */
        void word(String word, Type decision, boolean commonWord);
    }

    Result redact(String text, String reviewerName, String hostName, NameAudit audit) {
        EnumMap<Type, Integer> counts = new EnumMap<>(Type.class);
        if (text == null || text.isEmpty()) {
            return new Result(text == null ? "" : text, counts);
        }
        String s = text;
        s = replace(s, EMAIL, Type.EMAIL, counts, m -> "[EMAIL]");
        s = replace(s, URL, Type.URL, counts, m -> "[URL]" + trailingPunctuation(m.group()));
        s = replace(s, PHONE, Type.PHONE, counts, m -> digitCount(m.group()) >= 7 ? "[PHONE]" : null);
        s = replace(s, ADDRESS, Type.ADDRESS, counts, m -> "[ADDRESS]");

        PersonNames guest = PersonNames.of(reviewerName, this);
        PersonNames host = PersonNames.of(hostName, this);
        s = replacePhrases(s, guest.phrases, "[GUEST]", Type.GUEST, counts);
        s = replacePhrases(s, host.phrases, "[HOST]", Type.HOST, counts);
        s = redactPersonTokens(s, guest, host, counts, audit);
        return new Result(s, counts);
    }

    // ------------------------------------------------------------------------------------------

    private static String replace(String s, Pattern p, Type type, Map<Type, Integer> counts,
                                  Function<Matcher, String> replacement) {
        Matcher m = p.matcher(s);
        StringBuilder out = null;
        int last = 0;
        while (m.find()) {
            String rep = replacement.apply(m);
            if (rep == null) continue;
            if (out == null) out = new StringBuilder(s.length());
            out.append(s, last, m.start()).append(rep);
            last = m.end();
            counts.merge(type, 1, Integer::sum);
        }
        if (out == null) return s;
        return out.append(s, last, s.length()).toString();
    }

    private static String trailingPunctuation(String url) {
        int end = url.length();
        while (end > 0 && ".,;:!?)]}'\"".indexOf(url.charAt(end - 1)) >= 0) end--;
        return url.substring(end);
    }

    private static int digitCount(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) if (Character.isDigit(s.charAt(i))) n++;
        return n;
    }

    private String replacePhrases(String s, List<Pattern> phrases, String placeholder, Type type,
                                  Map<Type, Integer> counts) {
        for (Pattern p : phrases) {
            List<int[]> prot = protectedSpans(s);
            s = replace(s, p, type, counts, m -> overlaps(prot, m.start(), m.end()) ? null : placeholder);
        }
        return s;
    }

    private List<int[]> protectedSpans(String s) {
        List<int[]> spans = new ArrayList<>();
        for (Pattern p : protectedPhrases) {
            Matcher m = p.matcher(s);
            while (m.find()) spans.add(new int[]{m.start(), m.end()});
        }
        return spans;
    }

    private static boolean overlaps(List<int[]> spans, int start, int end) {
        for (int[] span : spans) {
            if (start < span[1] && end > span[0]) return true;
        }
        return false;
    }

    private record Tok(int start, int end, String word, String lower) {}

    private String redactPersonTokens(String s, PersonNames guest, PersonNames host, Map<Type, Integer> counts,
                                      NameAudit audit) {
        List<Tok> toks = new ArrayList<>();
        Matcher m = TOKEN.matcher(s);
        while (m.find()) {
            toks.add(new Tok(m.start(), m.end(), m.group(), m.group().toLowerCase(Locale.ROOT)));
        }
        if (toks.isEmpty()) return s;
        List<int[]> prot = protectedSpans(s);

        Type[] decision = new Type[toks.size()];
        boolean[] ambiguous = new boolean[toks.size()];
        for (int i = 0; i < toks.size(); i++) {
            Tok t = toks.get(i);
            if (isPlaceholder(s, t) || isContraction(s, t) || overlaps(prot, t.start, t.end)) continue;
            if (guest.matches(t.word, t.lower)) {
                decision[i] = Type.GUEST;
            } else if (host.matches(t.word, t.lower)) {
                decision[i] = Type.HOST;
            } else if (isCapitalised(t.word) && firstNames.contains(t.lower)) {
                if (commonWordNames.contains(t.lower)) {
                    ambiguous[i] = true;
                    if (hasCueBefore(s, toks, i)) decision[i] = Type.NAME;
                } else if (isSentenceInitial(s, t.start) && SENTENCE_START_WORDS.contains(t.lower)) {
                    ambiguous[i] = true;
                } else {
                    decision[i] = Type.NAME;
                }
            }
        }
        // "Will and [NAME]", "[HOST] & Rose": an ambiguous word joined by and/& to a name is a name.
        boolean changed = true;
        while (changed) {
            changed = false;
            for (int i = 0; i < toks.size(); i++) {
                if (!ambiguous[i] || decision[i] != null) continue;
                if (joinedToName(s, toks, decision, i, i + 2) || joinedToName(s, toks, decision, i, i - 2)) {
                    decision[i] = Type.NAME;
                    changed = true;
                }
            }
        }

        StringBuilder out = new StringBuilder(s.length());
        int last = 0;
        for (int i = 0; i < toks.size(); i++) {
            Tok t = toks.get(i);
            if (audit != null && (decision[i] != null || (isCapitalised(t.word) && firstNames.contains(t.lower)))) {
                audit.word(t.word, decision[i], commonWordNames.contains(t.lower));
            }
            if (decision[i] == null) continue;
            out.append(s, last, t.start).append('[').append(decision[i].name()).append(']');
            last = t.end;
            counts.merge(decision[i], 1, Integer::sum);
        }
        return out.append(s, last, s.length()).toString();
    }

    /** True if token i and token j (j = i +/- 2) are joined by "and"/"&" and token j is a person. */
    private static boolean joinedToName(String s, List<Tok> toks, Type[] decision, int i, int j) {
        if (j < 0 || j >= toks.size()) return false;
        int a = Math.min(i, j), b = Math.max(i, j);
        Tok mid = toks.get(a + 1);
        if (!mid.lower.equals("and") && !mid.lower.equals("&")) return false;
        if (!onlySpaces(s, toks.get(a).end, mid.start) || !onlySpaces(s, mid.end, toks.get(b).start)) return false;
        Tok other = toks.get(j);
        return decision[j] != null
                || (isPlaceholder(s, other) && Set.of("NAME", "GUEST", "HOST").contains(other.word));
    }

    private static boolean onlySpaces(String s, int from, int to) {
        for (int i = from; i < to; i++) if (!Character.isWhitespace(s.charAt(i))) return false;
        return from <= to;
    }

    private static boolean hasCueBefore(String s, List<Tok> toks, int i) {
        if (i == 0) return false;
        Tok prev = toks.get(i - 1);
        if (!softGap(s, prev.end, toks.get(i).start)) return false;
        if (CUE_BEFORE.contains(prev.lower)) return true;
        if (i >= 2) {
            Tok prev2 = toks.get(i - 2);
            if (!softGap(s, prev2.end, prev.start)) return false;
            return (prev2.lower.equals("thank") && prev.lower.equals("you"))
                    || (prev2.lower.equals("thanks") && prev.lower.equals("to"))
                    || (prev2.lower.equals("thanks") && prev.lower.equals("again"))
                    || (prev2.lower.equals("host") && prev.lower.equals("is"))
                    || (prev2.lower.equals("host") && prev.lower.equals("was"))
                    || (prev2.lower.equals("hosts") && prev.lower.equals("were"));
        }
        return false;
    }

    /** Gap between two words that keeps them in the same phrase: spaces and commas only. */
    private static boolean softGap(String s, int from, int to) {
        for (int i = from; i < to; i++) {
            char c = s.charAt(i);
            if (!Character.isWhitespace(c) && c != ',' && c != '.' ) return false;
            if (c == '.' && !(i == from && isAbbrevBefore(s, from))) return false;
        }
        return true;
    }

    /** "Mr." / "Dr." etc. right before {@code dotIndex}. */
    private static boolean isAbbrevBefore(String s, int dotIndex) {
        int st = dotIndex;
        while (st > 0 && Character.isLetter(s.charAt(st - 1))) st--;
        String w = s.substring(st, dotIndex).toLowerCase(Locale.ROOT);
        return w.equals("mr") || w.equals("mrs") || w.equals("ms") || w.equals("dr");
    }

    static boolean isSentenceInitial(String s, int start) {
        int i = start - 1;
        while (i >= 0) {
            char c = s.charAt(i);
            if (Character.isWhitespace(c) && c != '\n') { i--; continue; }
            if ("\"'(“‘*-–—[".indexOf(c) >= 0) { i--; continue; }
            break;
        }
        if (i < 0) return true;
        char c = s.charAt(i);
        return c == '.' || c == '!' || c == '?' || c == '\n' || c == '…' || c == ':' || c == ';'
                || Character.getType(c) == Character.OTHER_SYMBOL || Character.isSurrogate(c);
    }

    private static boolean isPlaceholder(String s, Tok t) {
        return t.start > 0 && s.charAt(t.start - 1) == '[' && t.end < s.length() && s.charAt(t.end) == ']';
    }

    private static boolean isContraction(String s, Tok t) {
        if (t.end >= s.length()) return false;
        return CONTRACTION.matcher(s.subSequence(t.end, Math.min(s.length(), t.end + 4))).find();
    }

    static boolean isCapitalised(String w) {
        if (!Character.isUpperCase(w.codePointAt(0))) return false;
        for (int i = 1; i < w.length(); i++) {
            if (Character.isLowerCase(w.charAt(i))) return true;
        }
        return false; // ALL CAPS or single letter
    }

    /** The tokens and multi-word phrases of one person (reviewer or host) to redact. */
    private record PersonNames(List<Pattern> phrases, Set<String> looseTokens, Set<String> strictTokens) {

        static PersonNames of(String raw, Redactor r) {
            if (raw == null || raw.isBlank()) return new PersonNames(List.of(), Set.of(), Set.of());
            List<Pattern> phrases = new ArrayList<>();
            Set<String> loose = new LinkedHashSet<>();
            Set<String> strict = new LinkedHashSet<>();
            for (String part : NAME_SPLIT.split(raw.strip())) {
                List<String> words = new ArrayList<>();
                Matcher m = TOKEN.matcher(part);
                while (m.find()) if (!m.group().equals("&")) words.add(m.group());
                if (words.isEmpty()) continue;
                boolean person = words.size() == 1
                        || (words.size() <= 3 && r.firstNames.contains(words.getFirst().toLowerCase(Locale.ROOT)));
                if (words.size() > 1) {
                    StringBuilder re = new StringBuilder("(?<![\\p{L}\\p{N}\\[])");
                    for (int i = 0; i < words.size(); i++) {
                        if (i > 0) re.append("[\\s.-]+");
                        re.append(Pattern.quote(words.get(i)));
                    }
                    re.append("(?![\\p{L}\\p{N}\\]])");
                    phrases.add(Pattern.compile(re.toString(), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE));
                }
                for (String w : words) {
                    String lower = w.toLowerCase(Locale.ROOT);
                    if (lower.length() < 2) continue;
                    // "Mary Stewart Haynes" looks like a person (it starts with a first name), so every
                    // part is redacted on its own. "Blue Ridge Vacations" does not: only parts that are
                    // first names are redacted alone; the full phrase is handled above.
                    if (!person && !r.firstNames.contains(lower)) continue;
                    boolean commonWord = lower.length() <= 2 || r.commonWordNames.contains(lower)
                            || LOWERCASE_WORDS.contains(lower)
                            || SENTENCE_START_WORDS.contains(lower) || CUE_BEFORE.contains(lower);
                    (commonWord ? strict : loose).add(lower);
                }
            }
            // longest phrase first so "Mary Ann Smith" wins over "Mary Ann"
            phrases.sort((a, b) -> b.pattern().length() - a.pattern().length());
            return new PersonNames(phrases, loose, strict);
        }

        /** Loose tokens match in any case; strict ones (common words like "Will", initials like "AJ") only when they start upper-case. */
        boolean matches(String word, String lower) {
            if (looseTokens.contains(lower)) return true;
            return strictTokens.contains(lower) && Character.isUpperCase(word.codePointAt(0));
        }
    }

    private static Set<String> lowerAll(Set<String> words) {
        Set<String> out = new HashSet<>();
        for (String w : words) out.add(w.toLowerCase(Locale.ROOT).strip());
        return Collections.unmodifiableSet(out);
    }

    static List<String> readResource(String path) {
        try (InputStream in = Redactor.class.getResourceAsStream(path)) {
            if (in == null) throw new IllegalStateException("missing classpath resource " + path);
            List<String> lines = new ArrayList<>();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    line = line.strip();
                    if (!line.isEmpty() && !line.startsWith("#")) lines.add(line);
                }
            }
            return lines;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
