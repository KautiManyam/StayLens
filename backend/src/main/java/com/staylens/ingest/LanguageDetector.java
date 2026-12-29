package com.staylens.ingest;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Pure-Java "is this English?" heuristic, no network and no model.
 *
 * <p>Words are matched against small function-word lists for English and the other languages
 * most common in Inside Airbnb reviews (Spanish, French, German, Italian, Portuguese, Dutch).
 * Text is English when English function words (plus a short list of very common English review
 * words, so "Great place!" counts) make up a large enough share of the words and beat every
 * other language. Text that is mostly non-Latin script (CJK, Cyrillic, Arabic, ...) is never
 * English.
 */
public final class LanguageDetector {

    private static final Pattern WORD = Pattern.compile("[^\\p{L}']+");

    private static final Set<String> EN = set("""
            a about above after again against all also am an and any are aren't as at be because been
            before being below between both but by can can't cannot could couldn't did didn't do does
            doesn't doing don't down during each few for from further had hadn't has hasn't have haven't
            having he her here hers herself him himself his how i i'm i've i'd i'll if in into is isn't it
            it's its itself just let's me more most much my myself no nor not now of off on once only or
            other our ours ourselves out over own same she should so some such than that that's the their
            theirs them themselves then there there's these they they're this those through to too under
            until up very was wasn't we we're we've we'd we'll were weren't what when where which while who
            whom why will with won't would wouldn't you you're you've your yours yourself yourselves
            well really definitely again everything anything nothing there's
            """);

    /** Very common English review vocabulary, so short reviews like "Great stay, clean." are recognised. */
    private static final Set<String> EN_REVIEW = set("""
            great place stay stayed nice clean lovely wonderful amazing perfect awesome excellent good
            beautiful cozy cute comfortable host hosts location loved love recommend highly home house
            room view views spot fantastic gorgeous quiet thanks thank everything helpful friendly easy
            super fun best ever experience time weekend trip again would come back definitely
            communication responsive accommodating spacious peaceful relaxing beds bed kitchen walk
            downtown close convenient value price exactly described pictures cabin cottage apartment
            location comfy cozy views neighborhood distance near walking walkable area check located
            amenities responsive spacious parking getaway absolutely charming peaceful private little
            recommended stunning relaxing tidy safe spotless accurate fast wifi hot tub coffee porch deck
            fire pit dog dogs pet mountain mountains family kids night nights enjoyed enjoy much lots plenty
            need needed stocked equipped appointed decorated unique accommodating gracious kind sweet
            hospitality hostess studio suite treehouse loft bungalow town restaurants breweries shops
            minutes drive short quick quaint perfectly pictures photos listed smooth seamless worth
            space stars star wonderful lovely gorgeous incredible beautifully adorable quaint super
            check-in checkin checkout instructions extremely truly absolutely overall happy glad
            """);

    private static final Map<String, Set<String>> OTHER = Map.of(
            "es", foreign("""
                    el la los las un una unos unas y o pero de del al en con por para sin sobre es son
                    fue era muy mas más lo le les se su sus que qué como cómo todo todos toda muy bien
                    estuvo estaba nos nuestra nuestro casa lugar excelente gracias hermoso hermosa
                    limpio limpia también """),
            "fr", foreign("""
                    le la les un une des et ou mais de du au aux en dans avec pour par sur est sont
                    était très tres nous vous ils elle il ce cet cette qui que tout tous bien merci
                    logement séjour notre nos à chez pas ne endroit propre agréable """),
            "de", foreign("""
                    der die das ein eine einen und oder aber von zu im in mit für auf ist sind war
                    waren sehr wir ihr sie es nicht auch alles gut schön schöne unterkunft wohnung
                    gastgeber danke wieder gerne immer """),
            "it", foreign("""
                    il lo la i gli le un una e o ma di da in con per su è sono era molto noi voi
                    che tutto bene grazie casa posto bellissimo bellissima pulito pulita """),
            "pt", foreign("""
                    o a os as um uma e ou mas de do da dos das em no na com por para é são foi
                    era muito nós que tudo bem obrigado obrigada casa lugar ótimo ótima limpo limpa """),
            "nl", foreign("""
                    de het een en of maar van te in met voor op is zijn was waren erg zeer wij we
                    jullie niet ook alles goed mooi heel fijn bedankt huis plek """));

    private LanguageDetector() {}

    public static boolean isEnglish(String text) {
        if (text == null || text.isBlank()) return false;

        int letters = 0, latin = 0;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            if (Character.isLetter(cp)) {
                letters++;
                if (Character.UnicodeScript.of(cp) == Character.UnicodeScript.LATIN) latin++;
            }
            i += Character.charCount(cp);
        }
        if (letters == 0 || latin < letters * 0.8) return false;

        String[] words = Arrays.stream(WORD.split(text.toLowerCase(Locale.ROOT).replace('’', '\'')))
                .map(w -> w.replaceAll("^'+|'+$", ""))
                .filter(w -> !w.isEmpty())
                .toArray(String[]::new);
        if (words.length == 0) return false;

        int enHits = 0;
        for (String w : words) {
            if (EN.contains(w) || EN_REVIEW.contains(w)) enHits++;
        }
        int best = 0;
        for (Set<String> other : OTHER.values()) {
            int c = 0;
            for (String w : words) if (other.contains(w)) c++;
            best = Math.max(best, c);
        }
        double share = enHits / (double) words.length;
        // Short texts need a higher share; telegraphic reviews ("Great location, super clean,
        // comfortable beds") have few function words, so review vocabulary counts too.
        return enHits > best && share >= (words.length < 6 ? 0.5 : 0.3);
    }

    /** A foreign function-word list minus words that are also English ("a", "in", "is", "was"). */
    private static Set<String> foreign(String words) {
        Set<String> s = set(words);
        s.removeAll(EN);
        s.removeAll(EN_REVIEW);
        return s;
    }

    private static Set<String> set(String words) {
        return new HashSet<>(Arrays.asList(words.trim().split("\\s+")));
    }
}
