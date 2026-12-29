package com.staylens.ingest;

import com.staylens.ingest.Redactor.Type;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class RedactorTest {

    private static final Redactor R = Redactor.fromClasspath();

    private static Redactor.Result redact(String text) {
        return R.redact(text, null, null);
    }

    @Test
    void bundledNameListHasAboutFiveThousandNames() {
        assertThat(R.firstNameCount()).isBetween(4_900, 5_100);
    }

    // ---- reviewer and host names ----

    @Test
    void replacesReviewerAndHostNames() {
        var r = R.redact("Sarah here. Kevin was a fantastic host, KEVIN even left cookies. kevin rocks.", "Sarah", "Kevin");
        assertThat(r.text()).isEqualTo("[GUEST] here. [HOST] was a fantastic host, [HOST] even left cookies. [HOST] rocks.");
        assertThat(r.count(Type.GUEST)).isEqualTo(1);
        assertThat(r.count(Type.HOST)).isEqualTo(3);
        assertThat(r.total()).isEqualTo(4);
    }

    @Test
    void hostNameIsWholeWordOnly() {
        var r = R.redact("Ann's place was lovely and the annex was cozy.", null, "Ann");
        assertThat(r.text()).isEqualTo("[HOST]'s place was lovely and the annex was cozy.");
    }

    @Test
    void multiPersonHostNameRedactsEachPerson() {
        var r = R.redact("Thanks to Jim and Pam for a great stay. Pam's cookies!", null, "Jim And Pam");
        assertThat(r.text()).isEqualTo("Thanks to [HOST] and [HOST] for a great stay. [HOST]'s cookies!");
    }

    @Test
    void companyHostNameRedactedAsPhraseWithoutWipingPlaceWords() {
        var r = R.redact("Blue Ridge Getaways was responsive. Close to the Blue Ridge Parkway.", null, "Blue Ridge Getaways");
        assertThat(r.text()).isEqualTo("[HOST] was responsive. Close to the Blue Ridge Parkway.");
    }

    @Test
    void hostNamedLikeACommonWordOnlyMatchesWhenCapitalised() {
        var r = R.redact("Will was super helpful and we will be back.", null, "Will");
        assertThat(r.text()).isEqualTo("[HOST] was super helpful and we will be back.");
    }

    @Test
    void contractionsAreNotNames() {
        var r = R.redact("Don't miss the view. Don was great.", null, "Don");
        assertThat(r.text()).isEqualTo("Don't miss the view. [HOST] was great.");
    }

    // ---- other first names ----

    @Test
    void replacesOtherFirstNames() {
        var r = redact("We met Jennifer and Michael next door; Michael recommended a bakery.");
        assertThat(r.text()).isEqualTo("We met [NAME] and [NAME] next door; [NAME] recommended a bakery.");
        assertThat(r.count(Type.NAME)).isEqualTo(3);
    }

    @Test
    void replacesSentenceInitialNameThatIsNotACommonWord() {
        assertThat(redact("Jessica was so welcoming.").text()).isEqualTo("[NAME] was so welcoming.");
    }

    @Test
    void lowercaseNameLikeWordsAreLeftAlone() {
        assertThat(redact("we will be back in may for sure").text()).isEqualTo("we will be back in may for sure");
    }

    @Test
    void commonWordNameWithStrongCueIsRedacted() {
        assertThat(redact("Our host Will was great. Thanks, Grace! Dear Hope, thank you.").text())
                .isEqualTo("Our host [NAME] was great. Thanks, [NAME]! Dear [NAME], thank you.");
    }

    @Test
    void commonWordNameJoinedToANameIsRedacted() {
        assertThat(redact("Jennifer and Rose were wonderful hosts.").text())
                .isEqualTo("[NAME] and [NAME] were wonderful hosts.");
    }

    @Test
    void honorificsCueNames() {
        assertThat(redact("Mr. King showed us around.").text()).isEqualTo("Mr. [NAME] showed us around.");
    }

    // ---- false positives that must stay unchanged ----

    @ParameterizedTest
    @ValueSource(strings = {
            "Grace period for checkout was generous.",
            "May was lovely in the mountains.",
            "Will definitely return!",
            "Rose garden out back was in full bloom.",
            "Summer evenings on the porch were perfect.",
            "Bill for the cleaning fee was fair.",
            "We visited in June and again in August.",
            "The King bed and the Queen sofa bed were comfy.",
            "Hope to come back soon. Joy all around.",
            "Great stay in West Asheville, near the River Arts District.",
            "We drove up from Charlotte and Raleigh.",
            "Grabbed groceries at Trader Joe's and hiked Max Patch.",
            "Sierra Nevada brewery is a short drive away.",
            "Mount Mitchell was stunning at sunrise.",
            "HIGHLY RECOMMEND THIS PLACE",
            "Christian music played at the cafe next door. Murphy bed was comfy."
    })
    void commonWordsAndPlacesAreNotRedacted(String text) {
        var r = redact(text);
        assertThat(r.text()).isEqualTo(text);
        assertThat(r.total()).isZero();
    }

    // ---- contact details ----

    @Test
    void replacesEmails() {
        var r = redact("Email me at jane.doe+trips@gmail.com or JOHN_SMITH@Example.co.uk anytime.");
        assertThat(r.text()).isEqualTo("Email me at [EMAIL] or [EMAIL] anytime.");
        assertThat(r.count(Type.EMAIL)).isEqualTo(2);
    }

    @Test
    void replacesObfuscatedEmail() {
        assertThat(redact("write to bob (at) yahoo (dot) com").text()).isEqualTo("write to [EMAIL]");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Call (828) 555-1234 if you get lost.|Call [PHONE] if you get lost.",
            "Text 828-555-1234 for the code.|Text [PHONE] for the code.",
            "His cell is 828.555.1234.|His cell is [PHONE].",
            "Number 8285551234 works.|Number [PHONE] works.",
            "US: +1 828 555 1234 any time.|US: [PHONE] any time.",
            "UK mobile +44 7911 123456 too.|UK mobile [PHONE] too.",
            "Paris +33 1 23 45 67 89 office.|Paris [PHONE] office.",
            "Local 555-1234 only.|Local [PHONE] only."
    })
    void replacesPhoneNumbers(String in, String out) {
        assertThat(redact(in).text()).isEqualTo(out);
    }

    @Test
    void numbersThatAreNotPhonesStay() {
        String text = "Paid $1,234.00 for 3 nights in 2023-2024, 4.95 stars, 10/10, 15 min to downtown.";
        assertThat(redact(text).text()).isEqualTo(text);
    }

    @Test
    void replacesUrls() {
        var r = redact("Book direct at https://www.example.com/stay?id=5, see www.cabinfun.net or ashevillecabins.com.");
        assertThat(r.text()).isEqualTo("Book direct at [URL], see [URL] or [URL].");
        assertThat(r.count(Type.URL)).isEqualTo(3);
    }

    @Test
    void replacesStreetAddresses() {
        var r = redact("The house at 123 Main St. Apt 4 is cute, and 45 Old Haw Creek Road is nearby. Mail PO Box 77.");
        assertThat(r.text()).isEqualTo("The house at [ADDRESS] is cute, and [ADDRESS] is nearby. Mail [ADDRESS].");
        assertThat(r.count(Type.ADDRESS)).isEqualTo(3);
    }

    @Test
    void distancesAreNotAddresses() {
        String text = "Only 5 minutes drive to downtown and 2 blocks from the park.";
        assertThat(redact(text).text()).isEqualTo(text);
    }

    @Test
    void countsEveryReplacement() {
        var r = R.redact("Hi, I'm Tom. Lisa (our host) gave me lisa@host.com and 828-555-0000. Ask Brian too.",
                "Tom", "Lisa");
        assertThat(r.text()).isEqualTo("Hi, I'm [GUEST]. [HOST] (our host) gave me [EMAIL] and [PHONE]. Ask [NAME] too.");
        assertThat(r.total()).isEqualTo(5);
        assertThat(r.count(Type.GUEST)).isEqualTo(1);
        assertThat(r.count(Type.HOST)).isEqualTo(1);
        assertThat(r.count(Type.EMAIL)).isEqualTo(1);
        assertThat(r.count(Type.PHONE)).isEqualTo(1);
        assertThat(r.count(Type.NAME)).isEqualTo(1);
    }

    @Test
    void placeholdersAreNotReRedacted() {
        var r = R.redact("[NAME] said hi", "Name", "Host");
        assertThat(r.text()).isEqualTo("[NAME] said hi");
        assertThat(r.total()).isZero();
    }

    @Test
    void nullAndEmptyAreSafe() {
        assertThat(R.redact(null, null, null).text()).isEmpty();
        assertThat(R.redact("", "A", "B").total()).isZero();
    }
}
