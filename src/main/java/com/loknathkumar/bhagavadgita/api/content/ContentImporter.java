package com.loknathkumar.bhagavadgita.api.content;

import java.io.IOException;
import java.io.InputStream;
import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.loknathkumar.bhagavadgita.api.config.AppProperties;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Loads the bundled gita/gita edition into an empty database.
 *
 * Sanskrit, transliteration and word meanings are stored exactly as published, apart from trimming
 * surrounding whitespace. Translations lose their leading "।।2.47।।" number, since clients show it.
 */
@Component
public class ContentImporter implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ContentImporter.class);
    private static final String SOURCE_ID = "gita-gita";
    private static final String DIR = "content/gita-gita/";
    private static final Pattern NUMBER_PREFIX = Pattern.compile("^।।\\s*\\d+\\.\\d+\\s*।।\\s*");

    /** Default translation per language, as shown in the app. */
    static final Map<String, String> DEFAULT_AUTHORS = Map.of("hi", "Swami Ramsukhdas", "en", "Swami Sivananda");

    private final JdbcClient jdbc;
    private final ObjectMapper json;
    private final AppProperties props;
    private final ContentRepository repo;
    private final TransactionTemplate tx;

    public ContentImporter(JdbcClient jdbc, ObjectMapper json, AppProperties props, ContentRepository repo,
                           TransactionTemplate tx) {
        this.tx = tx;
        this.jdbc = jdbc;
        this.json = json;
        this.props = props;
        this.repo = repo;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        if (!props.importOnStartup()) return;
        if (repo.verseCount() > 0) {
            log.info("Content already present ({} verses); skipping import", repo.verseCount());
            return;
        }
        JsonNode chapters = read("chapters.json");
        JsonNode verses = read("verse.json");
        JsonNode translations = read("translation.json");
        tx.executeWithoutResult(status -> importAll(chapters, verses, translations));
    }

    void importAll(JsonNode chapters, JsonNode verses, JsonNode translations) {

        jdbc.sql("INSERT INTO content_sources (id, name, url, license, notes) VALUES (:id, :name, :url, :license, :notes)")
                .param("id", SOURCE_ID).param("name", "gita/gita").param("url", "https://github.com/gita/gita")
                .param("license", "The Unlicense (public domain)")
                .param("notes", "Translation rights should be confirmed with each publisher before commercial release.")
                .update();

        for (JsonNode c : chapters) {
            jdbc.sql("""
                    INSERT INTO chapters (number, name, name_transliterated, name_translation, name_meaning,
                                          summary_en, summary_hi, verse_count)
                    VALUES (:n, :name, :tr, :translation, :meaning, :en, :hi, :count)
                    """)
                    .param("n", c.get("chapter_number").asInt())
                    .param("name", text(c, "name")).param("tr", text(c, "name_transliterated"))
                    .param("translation", text(c, "name_translation")).param("meaning", text(c, "name_meaning"))
                    .param("en", text(c, "chapter_summary")).param("hi", text(c, "chapter_summary_hindi"))
                    .param("count", c.get("verses_count").asInt())
                    .update();
        }

        Map<String, String> verseIdBySourceId = new HashMap<>();
        for (JsonNode v : verses) {
            String id = "BG" + v.get("chapter_number").asInt() + "." + v.get("verse_number").asInt();
            verseIdBySourceId.put(v.get("id").asString(), id);
            jdbc.sql("""
                    INSERT INTO verses (id, chapter_number, verse_number, sanskrit, transliteration, word_meanings, source_id)
                    VALUES (:id, :c, :v, :sa, :tr, :wm, :src)
                    """)
                    .param("id", id).param("c", v.get("chapter_number").asInt()).param("v", v.get("verse_number").asInt())
                    .param("sa", text(v, "text")).param("tr", text(v, "transliteration")).param("wm", text(v, "word_meanings"))
                    .param("src", SOURCE_ID)
                    .update();
        }

        Map<String, String> authorIds = new HashMap<>();
        int count = 0;
        for (JsonNode t : translations) {
            String author = text(t, "authorName");
            String lang = switch (text(t, "lang")) {
                case "hindi" -> "hi";
                case "english" -> "en";
                default -> null;
            };
            String verseId = verseIdBySourceId.get(t.get("verse_id").asString());
            if (lang == null || verseId == null) continue;
            String authorId = authorIds.computeIfAbsent(author, name -> {
                String slug = slug(name);
                jdbc.sql("INSERT INTO authors (id, name) VALUES (:id, :name)").param("id", slug).param("name", name).update();
                return slug;
            });
            String body = NUMBER_PREFIX.matcher(text(t, "description")).replaceFirst("").trim();
            jdbc.sql("""
                    INSERT INTO translations (verse_id, author_id, language, text, is_default, source_id)
                    VALUES (:v, :a, :l, :t, :d, :src)
                    """)
                    .param("v", verseId).param("a", authorId).param("l", lang).param("t", body)
                    .param("d", author.equals(DEFAULT_AUTHORS.get(lang))).param("src", SOURCE_ID)
                    .update();
            count++;
        }
        log.info("Imported {} chapters, {} verses, {} translations by {} authors",
                chapters.size(), verses.size(), count, authorIds.size());
    }

    private JsonNode read(String file) throws IOException {
        try (InputStream in = new ClassPathResource(DIR + file).getInputStream()) {
            return json.readTree(in);
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode v = node.get(field);
        return v == null || v.isNull() ? null : v.asString().trim();
    }

    static String slug(String name) {
        String ascii = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return ascii.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
    }
}
