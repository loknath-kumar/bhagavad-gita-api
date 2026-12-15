package com.loknathkumar.bhagavadgita.api.content;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.loknathkumar.bhagavadgita.api.content.ContentModels.Chapter;
import com.loknathkumar.bhagavadgita.api.content.ContentModels.Edition;
import com.loknathkumar.bhagavadgita.api.content.ContentModels.SearchResult;
import com.loknathkumar.bhagavadgita.api.content.ContentModels.Verse;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;

@RestController
@RequestMapping("/api/v1")
@Validated
public class ContentController {

    private final ContentService content;

    public ContentController(ContentService content) {
        this.content = content;
    }

    /**
     * The whole edition (chapters and verses with default translations). The app downloads this
     * once on first launch and keeps it for offline reading. Supports If-None-Match.
     */
    @GetMapping("/edition")
    public ResponseEntity<Edition> edition(@RequestHeader(value = "If-None-Match", required = false) String ifNoneMatch) {
        Edition e = content.edition();
        // Weak ETag: Tomcat does not gzip responses that carry a strong one.
        String etag = "W/\"" + e.version() + "\"";
        if (ifNoneMatch != null && ifNoneMatch.replace("W/", "").equals(etag.replace("W/", ""))) return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(etag).build();
        return ResponseEntity.ok().eTag(etag).cacheControl(CacheControl.maxAge(1, TimeUnit.DAYS)).body(e);
    }

    @GetMapping("/chapters")
    public List<Chapter> chapters() {
        return content.chapters();
    }

    @GetMapping("/chapters/{number}")
    public Chapter chapter(@PathVariable @Min(1) @Max(18) int number) {
        return content.chapter(number).orElseThrow(() -> notFound("Chapter " + number));
    }

    @GetMapping("/chapters/{number}/verses")
    public List<Verse> chapterVerses(@PathVariable @Min(1) @Max(18) int number) {
        return content.chapterVerses(number);
    }

    @GetMapping("/verses/daily")
    public Verse daily(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return content.daily(date);
    }

    /** A verse by stable id, e.g. BG2.47, with every available translation. */
    @GetMapping("/verses/{id}")
    public Verse verse(@PathVariable @Pattern(regexp = "BG\\d{1,2}\\.\\d{1,2}") String id) {
        return content.verse(id).orElseThrow(() -> notFound("Verse " + id));
    }

    @GetMapping("/search")
    public SearchResult search(@RequestParam String q,
                               @RequestParam(defaultValue = "all") @Pattern(regexp = "all|sanskrit|hindi|english") String scope,
                               @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit) {
        return content.search(q, scope, limit);
    }

    private static ResponseStatusException notFound(String what) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, what + " not found");
    }
}
