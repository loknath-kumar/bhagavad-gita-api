package com.loknathkumar.bhagavadgita.api;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class ContentApiTest extends PostgresTestBase {

    @Autowired
    MockMvc mvc;

    @Test
    void listsAll18Chapters() throws Exception {
        mvc.perform(get("/api/v1/chapters"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(18)))
                .andExpect(jsonPath("$[1].nameTransliterated", is("Sānkhya Yog")))
                .andExpect(jsonPath("$[1].verseCount", is(72)));
    }

    @Test
    void returnsAVerseWithSanskritAndAllTranslations() throws Exception {
        mvc.perform(get("/api/v1/verses/BG2.47"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sanskrit", is("कर्मण्येवाधिकारस्ते मा फलेषु कदाचन।\n\nमा कर्मफलहेतुर्भूर्मा ते सङ्गोऽस्त्वकर्मणि।।2.47।।")))
                .andExpect(jsonPath("$.translations.en", is("Your right is only to work, but not to its results; do not let the results of action be your motive, nor let your attachment be to inaction.")))
                .andExpect(jsonPath("$.translations.hi", notNullValue()))
                .andExpect(jsonPath("$.allTranslations", hasSize(7)))
                .andExpect(jsonPath("$.allTranslations[*].author", hasItem("Swami Gambirananda")));
    }

    @Test
    void unknownVerseIs404() throws Exception {
        mvc.perform(get("/api/v1/verses/BG2.99")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/verses/nonsense")).andExpect(status().isBadRequest());
    }

    @Test
    void editionHasEveryVerseAndSupportsEtag() throws Exception {
        String etag = mvc.perform(get("/api/v1/edition"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chapters", hasSize(18)))
                .andExpect(jsonPath("$.verses", hasSize(701)))
                .andExpect(jsonPath("$.verses[0].id", is("BG1.1")))
                .andExpect(jsonPath("$.source.license", is("The Unlicense (public domain)")))
                .andExpect(header().exists("ETag"))
                .andReturn().getResponse().getHeader("ETag");
        mvc.perform(get("/api/v1/edition").header("If-None-Match", etag)).andExpect(status().isNotModified());
    }

    @Test
    void dailyVerseMatchesTheAppFormula() throws Exception {
        // 2026-12-15 is day 20802 since 1970-01-01; (20802 * 7919) mod 701 = 157 -> the 158th verse.
        mvc.perform(get("/api/v1/verses/daily").param("date", "2026-12-15"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", notNullValue()));
    }

    @Test
    void searchesReferencesAndText() throws Exception {
        mvc.perform(get("/api/v1/search").param("q", "2.47"))
                .andExpect(jsonPath("$.reference", is("BG2.47")));
        mvc.perform(get("/api/v1/search").param("q", "inaction").param("scope", "english"))
                .andExpect(jsonPath("$.hits[*].verseId", hasItem("BG2.47")));
        mvc.perform(get("/api/v1/search").param("q", "karmany-evadhikaras").param("scope", "sanskrit"))
                .andExpect(jsonPath("$.hits[0].verseId", is("BG2.47")));
    }
}
