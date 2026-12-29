package com.staylens.ingest;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class LanguageDetectorTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "We had a wonderful time! The cottage was very comfortable.",
            "Great location, super clean, comfortable beds, highly recommend.",
            "Great place!",
            "Perfect.",
            "Lovely stay, quiet neighborhood and an easy walk to downtown Asheville.",
            "The hosts were responsive and the hot tub was amazing."
    })
    void english(String text) {
        assertThat(LanguageDetector.isEnglish(text)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "La casa es muy bonita y limpia, nos encantó todo. Gracias por todo!",
            "Excelente lugar, muy tranquilo y cómodo.",
            "Très bien situé, logement propre et agréable. Merci !",
            "Sehr schöne Unterkunft, wir haben uns wohl gefühlt und kommen gerne wieder.",
            "Casa bellissima e molto pulita, grazie di tutto.",
            "Muito bom, tudo limpo e o lugar é ótimo.",
            "Heel mooi huis en alles was goed geregeld.",
            "非常好的房子，干净舒适。",
            "Очень уютный дом, всё понравилось.",
            "",
            "   ",
            "!!! :) 10/10"
    })
    void notEnglish(String text) {
        assertThat(LanguageDetector.isEnglish(text)).isFalse();
    }
}
