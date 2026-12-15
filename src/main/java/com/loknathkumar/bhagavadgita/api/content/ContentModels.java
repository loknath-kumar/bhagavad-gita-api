package com.loknathkumar.bhagavadgita.api.content;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.Map;

/** Response shapes for the content API. */
public final class ContentModels {

    private ContentModels() {}

    public record Source(String id, String name, String url, String license, Map<String, String> translations) {}

    public record Summary(String en, String hi) {}

    public record Chapter(int number, String name, String nameTransliterated, String nameTranslation,
                          String nameMeaning, Summary summary, int verseCount) {}

    public record Translation(String language, String author, String text) {}

    /**
     * A verse. {@code translations} holds the default translation per language, keyed "hi" and "en",
     * which is the shape the app uses. {@code allTranslations} lists every translation with its author.
     */
    public record Verse(String id, int chapter, int verse, String sanskrit, String transliteration,
                        String wordMeanings, Map<String, String> translations,
                        @JsonInclude(JsonInclude.Include.NON_EMPTY) List<Translation> allTranslations) {}

    /** The whole edition in one document, downloaded by the app on first launch. */
    public record Edition(String version, Source source, List<Chapter> chapters, List<Verse> verses) {}

    public record SearchHit(String verseId, int chapter, int verse, String field, String text) {}

    public record SearchResult(String query, String reference, List<SearchHit> hits) {}
}
