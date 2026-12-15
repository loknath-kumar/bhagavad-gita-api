package com.loknathkumar.bhagavadgita.api.content;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

import com.loknathkumar.bhagavadgita.api.config.AppProperties;
import com.loknathkumar.bhagavadgita.api.content.ContentModels.Chapter;
import com.loknathkumar.bhagavadgita.api.content.ContentModels.Edition;
import com.loknathkumar.bhagavadgita.api.content.ContentModels.SearchHit;
import com.loknathkumar.bhagavadgita.api.content.ContentModels.SearchResult;
import com.loknathkumar.bhagavadgita.api.content.ContentModels.Verse;

@Service
public class ContentService {

    private static final Pattern REFERENCE = Pattern.compile("^\\s*(\\d{1,2})(?:\\s*[.:,\\s]\\s*(\\d{1,2}))?\\s*$");
    public static final List<String> SEARCH_FIELDS = List.of("sanskrit", "hindi", "english");

    private final ContentRepository repo;
    private final ZoneId zone;
    private volatile Edition edition;

    public ContentService(ContentRepository repo, AppProperties props) {
        this.repo = repo;
        this.zone = ZoneId.of(props.timeZone());
    }

    /** The full edition with default translations only. Content is fixed, so it is built once. */
    public Edition edition() {
        Edition e = edition;
        if (e == null) {
            List<Verse> verses = repo.allVerses().stream().map(ContentService::defaultsOnly).toList();
            String version = "gita-gita-" + verses.size() + "-" + Integer.toHexString(verses.hashCode());
            e = new Edition(version, repo.source().orElse(null), repo.chapters(), verses);
            edition = e;
        }
        return e;
    }

    public List<Chapter> chapters() {
        return edition().chapters();
    }

    public Optional<Chapter> chapter(int n) {
        return repo.chapter(n);
    }

    public List<Verse> chapterVerses(int n) {
        return repo.chapterVerses(n);
    }

    public Optional<Verse> verse(String id) {
        return repo.verse(id);
    }

    /**
     * The same verse for everyone on a given date. Matches the app's formula:
     * index = (days since 1970-01-01 × 7919) mod verse count.
     */
    public Verse daily(LocalDate date) {
        LocalDate d = date != null ? date : LocalDate.now(zone);
        long count = repo.verseCount();
        long index = Math.floorMod(d.toEpochDay() * 7919L, count);
        String id = repo.verseIdAt(index).orElseThrow();
        return repo.verse(id).orElseThrow();
    }

    /** "2.47" -> BG2.47; "2" -> BG2.1. Empty if not a valid reference. */
    public Optional<String> parseReference(String query) {
        Matcher m = REFERENCE.matcher(query);
        if (!m.matches()) return Optional.empty();
        int c = Integer.parseInt(m.group(1));
        int v = m.group(2) == null ? 1 : Integer.parseInt(m.group(2));
        return chapter(c).filter(ch -> v >= 1 && v <= ch.verseCount()).map(ch -> "BG" + c + "." + v);
    }

    public SearchResult search(String query, String scope, int limit) {
        String q = query.trim();
        String ref = parseReference(q).orElse(null);
        List<String> fields = "all".equals(scope) ? SEARCH_FIELDS : List.of(scope);
        List<SearchHit> hits = new ArrayList<>();
        if (q.length() >= 2) hits.addAll(repo.search(q, fields, limit));
        return new SearchResult(q, ref, hits);
    }

    private static Verse defaultsOnly(Verse v) {
        return new Verse(v.id(), v.chapter(), v.verse(), v.sanskrit(), v.transliteration(), v.wordMeanings(),
                v.translations(), List.of());
    }
}
