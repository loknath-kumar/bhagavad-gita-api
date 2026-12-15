package com.loknathkumar.bhagavadgita.api.content;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.loknathkumar.bhagavadgita.api.content.ContentModels.Chapter;
import com.loknathkumar.bhagavadgita.api.content.ContentModels.SearchHit;
import com.loknathkumar.bhagavadgita.api.content.ContentModels.Source;
import com.loknathkumar.bhagavadgita.api.content.ContentModels.Summary;
import com.loknathkumar.bhagavadgita.api.content.ContentModels.Translation;
import com.loknathkumar.bhagavadgita.api.content.ContentModels.Verse;

@Repository
public class ContentRepository {

    private final JdbcClient jdbc;

    public ContentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long verseCount() {
        return jdbc.sql("SELECT count(*) FROM verses").query(Long.class).single();
    }

    public Optional<Source> source() {
        List<Source> sources = jdbc.sql("SELECT id, name, url, license FROM content_sources ORDER BY imported_at LIMIT 1")
                .query((rs, i) -> new Source(rs.getString("id"), rs.getString("name"), rs.getString("url"),
                        rs.getString("license"), defaultTranslators()))
                .list();
        return sources.stream().findFirst();
    }

    private Map<String, String> defaultTranslators() {
        Map<String, String> out = new LinkedHashMap<>();
        jdbc.sql("""
                SELECT DISTINCT t.language, a.name FROM translations t JOIN authors a ON a.id = t.author_id
                WHERE t.is_default ORDER BY t.language
                """).query((rs, i) -> out.put(rs.getString(1), rs.getString(2))).list();
        return out;
    }

    public List<Chapter> chapters() {
        return jdbc.sql("SELECT * FROM chapters ORDER BY number").query((rs, i) -> new Chapter(
                rs.getInt("number"), rs.getString("name"), rs.getString("name_transliterated"),
                rs.getString("name_translation"), rs.getString("name_meaning"),
                new Summary(rs.getString("summary_en"), rs.getString("summary_hi")), rs.getInt("verse_count")))
                .list();
    }

    public Optional<Chapter> chapter(int number) {
        return chapters().stream().filter(c -> c.number() == number).findFirst();
    }

    private static final String VERSE_SQL = """
            SELECT v.id, v.chapter_number, v.verse_number, v.sanskrit, v.transliteration, v.word_meanings,
                   t.language, t.text, t.is_default, a.name AS author
            FROM verses v
            LEFT JOIN translations t ON t.verse_id = v.id
            LEFT JOIN authors a ON a.id = t.author_id
            """;

    private List<Verse> queryVerses(String where, Map<String, ?> params) {
        Map<String, VerseBuilder> byId = new LinkedHashMap<>();
        jdbc.sql(VERSE_SQL + where + " ORDER BY v.chapter_number, v.verse_number, t.language, t.is_default DESC")
                .params(params)
                .query((rs, i) -> {
                    VerseBuilder b = byId.computeIfAbsent(rs.getString("id"), id -> {
                        try {
                            return new VerseBuilder(id, rs.getInt("chapter_number"), rs.getInt("verse_number"),
                                    rs.getString("sanskrit"), rs.getString("transliteration"), rs.getString("word_meanings"));
                        } catch (java.sql.SQLException e) {
                            throw new IllegalStateException(e);
                        }
                    });
                    String lang = rs.getString("language");
                    if (lang != null) {
                        Translation t = new Translation(lang, rs.getString("author"), rs.getString("text"));
                        b.all.add(t);
                        if (rs.getBoolean("is_default")) b.defaults.put(lang, t.text());
                    }
                    return b;
                })
                .list();
        return byId.values().stream().map(VerseBuilder::build).toList();
    }

    public List<Verse> allVerses() {
        return queryVerses("", Map.of());
    }

    public List<Verse> chapterVerses(int chapter) {
        return queryVerses("WHERE v.chapter_number = :c", Map.of("c", chapter));
    }

    public Optional<Verse> verse(String id) {
        return queryVerses("WHERE v.id = :id", Map.of("id", id)).stream().findFirst();
    }

    /** The n-th verse in reading order, 0-based. */
    public Optional<String> verseIdAt(long index) {
        return jdbc.sql("SELECT id FROM verses ORDER BY chapter_number, verse_number OFFSET :i LIMIT 1")
                .param("i", index).query(String.class).optional();
    }

    /**
     * Case- and accent-insensitive substring search over Sanskrit, transliteration, word meanings and
     * translations. {@code fields} limits where to look.
     */
    public List<SearchHit> search(String query, List<String> fields, int limit) {
        String like = "%" + query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        List<String> parts = new ArrayList<>();
        if (fields.contains("sanskrit")) {
            parts.add("SELECT id, chapter_number, verse_number, 'Sanskrit' AS field, sanskrit AS text, 1 AS rank FROM verses WHERE sanskrit ILIKE :q");
            parts.add("SELECT id, chapter_number, verse_number, 'Transliteration' AS field, transliteration AS text, 2 AS rank FROM verses WHERE unaccent(transliteration) ILIKE unaccent(:q)");
        }
        if (fields.contains("hindi")) {
            parts.add("SELECT v.id, v.chapter_number, v.verse_number, 'Hindi' AS field, t.text AS text, 3 AS rank FROM translations t JOIN verses v ON v.id = t.verse_id WHERE t.language = 'hi' AND t.is_default AND t.text ILIKE :q");
        }
        if (fields.contains("english")) {
            parts.add("SELECT v.id, v.chapter_number, v.verse_number, 'English' AS field, t.text AS text, 4 AS rank FROM translations t JOIN verses v ON v.id = t.verse_id WHERE t.language = 'en' AND t.is_default AND t.text ILIKE :q");
            parts.add("SELECT id, chapter_number, verse_number, 'Word meanings' AS field, word_meanings AS text, 5 AS rank FROM verses WHERE unaccent(word_meanings) ILIKE unaccent(:q)");
        }
        if (parts.isEmpty()) return List.of();
        String sql = "SELECT DISTINCT ON (chapter_number, verse_number) * FROM (" + String.join(" UNION ALL ", parts)
                + ") hits ORDER BY chapter_number, verse_number, rank LIMIT :limit";
        return jdbc.sql(sql).param("q", like).param("limit", limit)
                .query((rs, i) -> new SearchHit(rs.getString(1), rs.getInt(2), rs.getInt(3), rs.getString(4), rs.getString(5)))
                .list();
    }

    private static final class VerseBuilder {
        final String id;
        final int chapter;
        final int verse;
        final String sanskrit;
        final String transliteration;
        final String wordMeanings;
        final Map<String, String> defaults = new LinkedHashMap<>();
        final List<Translation> all = new ArrayList<>();

        VerseBuilder(String id, int chapter, int verse, String sanskrit, String transliteration, String wordMeanings) {
            this.id = id;
            this.chapter = chapter;
            this.verse = verse;
            this.sanskrit = sanskrit;
            this.transliteration = transliteration;
            this.wordMeanings = wordMeanings;
        }

        Verse build() {
            return new Verse(id, chapter, verse, sanskrit, transliteration, wordMeanings, defaults, all);
        }
    }
}
