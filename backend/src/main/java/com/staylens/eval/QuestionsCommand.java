package com.staylens.eval;

import com.staylens.eval.EvalFiles.AskQuestion;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * {@code questions}: builds data/eval/ask_questions.json with labels that are checkable in SQL.
 * <ul>
 *   <li><b>Answerable</b> (40): a (listing, topic) pair where at least 3 of the listing's stored
 *       reviews match the topic's regex, so the reviews do discuss it.</li>
 *   <li><b>Unanswerable</b> (20): a pair where none of the listing's reviews match the topic's
 *       (deliberately broad) regex, so "the reviews don't say" is the right answer.</li>
 * </ul>
 * Selection is seeded and spreads questions across listings.
 */
@Component
public class QuestionsCommand implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(QuestionsCommand.class);

    record Topic(String key, String question, String regex) {}

    static final List<Topic> ANSWERABLE = List.of(
            new Topic("parking", "How is the parking?", "\\mparking\\M|\\mdriveway\\M"),
            new Topic("noise", "Is it quiet at night, or is there noise?", "\\mquiet\\M|\\mnois[ey]|\\mloud\\M"),
            new Topic("wifi", "Is the wifi reliable?", "wi-?fi|\\minternet\\M"),
            new Topic("kitchen", "Is the kitchen well equipped for cooking?", "\\mkitchen\\M"),
            new Topic("beds", "Are the beds comfortable?", "\\mbeds?\\M"),
            new Topic("checkin", "Was check-in easy?", "check[- ]?in|\\mkeypad\\M|\\mlockbox\\M|\\mkey code\\M"),
            new Topic("downtown", "How close is it to downtown?", "\\mdowntown\\M"),
            new Topic("clean", "Is the place clean?", "\\mclean"),
            new Topic("host", "How responsive is the host?", "\\mresponsive\\M|\\mcommunicat"),
            new Topic("kids", "Is it good for families with kids?", "\\mkids?\\M|\\mchildren\\M|\\mtoddlers?\\M"),
            new Topic("views", "Are there good views?", "\\mviews?\\M"),
            new Topic("dogs", "Is it a good place to bring a dog?", "\\mdogs?\\M|\\mpupp?(y|ies)?\\M"),
            new Topic("hottub", "How is the hot tub?", "hot ?tub"),
            new Topic("coffee", "Is coffee provided?", "\\mcoffee\\M"));

    static final List<Topic> UNANSWERABLE = List.of(
            new Topic("hottub_absent", "Is there a hot tub?", "hot ?tub|jacuzzi|\\mspa\\M|\\msoak"),
            new Topic("sauna", "Is there a sauna?", "sauna"),
            new Topic("piano", "Is there a piano?", "piano"),
            new Topic("ev", "Is there an EV charger?", "\\mev\\M|charger|charging|tesla|electric (car|vehicle)"),
            new Topic("pool", "Is there a swimming pool?", "\\mpools?\\M|\\mswim"),
            new Topic("gym", "Is there a gym or exercise equipment?", "\\mgym\\M|treadmill|exercis|workout|weights|peloton"),
            new Topic("ocean", "Can you see the ocean from the house?", "ocean|beach|\\msea\\M"),
            new Topic("theater", "Is there a home theater or projector?", "theat(er|re)|projector"),
            new Topic("elevator", "Is there an elevator?", "elevator|\\mlift\\M"),
            new Topic("pingpong", "Is there a ping pong table?", "ping ?pong|table tennis"));

    private final JdbcClient jdbc;

    public QuestionsCommand(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (args.getNonOptionArgs().isEmpty() || !args.getNonOptionArgs().getFirst().equals("questions")) return;
        Random rnd = new Random(7);
        List<AskQuestion> out = new ArrayList<>();
        Set<Long> used = new HashSet<>();
        pick(ANSWERABLE, true, 40, rnd, used, out, "a");
        pick(UNANSWERABLE, false, 20, rnd, used, out, "u");
        EvalFiles.write("ask_questions.json", out);
        log.info("questions: wrote {} answerable + {} unanswerable over {} listings",
                out.stream().filter(AskQuestion::answerable).count(),
                out.stream().filter(q -> !q.answerable()).count(), used.size());
    }

    private void pick(List<Topic> topics, boolean answerable, int total, Random rnd, Set<Long> used,
                      List<AskQuestion> out, String prefix) {
        record Cand(long listingId, int matches) {}
        List<List<Cand>> perTopic = new ArrayList<>();
        for (Topic t : topics) {
            List<Cand> c = new ArrayList<>(jdbc.sql("""
                            SELECT listing_id, count(*) FILTER (WHERE comments_redacted ~* :re) AS n
                            FROM reviews GROUP BY listing_id
                            HAVING count(*) >= 15
                            ORDER BY listing_id""")
                    .param("re", t.regex())
                    .query((rs, i) -> new Cand(rs.getLong(1), rs.getInt(2)))
                    .list()
                    .stream().filter(x -> answerable ? x.matches() >= 3 : x.matches() == 0).toList());
            Collections.shuffle(c, rnd);
            perTopic.add(c);
            log.info("questions: topic {} has {} eligible listings", t.key(), c.size());
        }
        int n = 0, round = 0;
        while (n < total && round < 50) {
            for (int ti = 0; ti < topics.size() && n < total; ti++) {
                Topic t = topics.get(ti);
                List<Cand> c = perTopic.get(ti);
                // prefer listings not used yet, to spread across the corpus
                Cand chosen = c.stream().filter(x -> !used.contains(x.listingId())).findFirst()
                        .orElse(c.isEmpty() ? null : c.get(round % c.size()));
                if (chosen == null) continue;
                c.remove(chosen);
                used.add(chosen.listingId());
                n++;
                out.add(new AskQuestion("%s%02d".formatted(prefix, n), chosen.listingId(), t.question(),
                        answerable, t.key(), chosen.matches()));
            }
            round++;
        }
    }
}
