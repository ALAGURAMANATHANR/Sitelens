package com.seoanalytics.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class KeywordKeysTest {

    @Test
    void sameIdentityAlwaysProducesTheSameKey() {
        String first = KeywordKeys.of("SEO Tools", "example.com", "2840", "en", "DESKTOP");
        String second = KeywordKeys.of("  seo tools  ", "Example.com", "2840", "EN", "desktop");
        assertThat(first).isEqualTo(second).startsWith("k_").hasSize(18);
    }

    @Test
    void differentIdentityProducesDifferentKeys() {
        String base = KeywordKeys.of("seo tools", "example.com", "2840", "en", "DESKTOP");
        assertThat(KeywordKeys.of("seo audit", "example.com", "2840", "en", "DESKTOP")).isNotEqualTo(base);
        assertThat(KeywordKeys.of("seo tools", "other.com", "2840", "en", "DESKTOP")).isNotEqualTo(base);
        assertThat(KeywordKeys.of("seo tools", "example.com", "2826", "en", "DESKTOP")).isNotEqualTo(base);
        assertThat(KeywordKeys.of("seo tools", "example.com", "2840", "de", "DESKTOP")).isNotEqualTo(base);
        assertThat(KeywordKeys.of("seo tools", "example.com", "2840", "en", "MOBILE")).isNotEqualTo(base);
    }
}

class DomainsTest {

    @Test
    void normalizesBareDomainsAndUrls() {
        assertThat(Domains.normalize("example.com")).isEqualTo("example.com");
        assertThat(Domains.normalize("WWW.Example.com")).isEqualTo("example.com");
        assertThat(Domains.normalize("https://www.example.com/path?x=1")).isEqualTo("example.com");
        assertThat(Domains.normalize("example.com:443")).isEqualTo("example.com");
    }

    @Test
    void rejectsInvalidDomains() {
        assertThatThrownBy(() -> Domains.normalize("not a domain"))
                .isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> Domains.normalize(""))
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    void matchesSubdomainsButNotSuffixLookalikes() {
        assertThat(Domains.hostMatches("example.com", "example.com")).isTrue();
        assertThat(Domains.hostMatches("www.example.com", "example.com")).isTrue();
        assertThat(Domains.hostMatches("blog.example.com", "example.com")).isTrue();
        assertThat(Domains.hostMatches("notexample.com", "example.com")).isFalse();
        assertThat(Domains.hostMatches("example.com.evil.net", "example.com")).isFalse();
    }
}

class LocationsTest {

    @Test
    void resolvesLocationsByNameAndCode() {
        assertThat(Locations.resolveLocation("2840")).get()
                .extracting(Locations.Location::name).isEqualTo("United States");
        assertThat(Locations.resolveLocation("united states")).get()
                .extracting(Locations.Location::code).isEqualTo("2840");
        assertThat(Locations.resolveLocation("atlantis")).isEmpty();
    }

    @Test
    void resolvesIsoCountryAliasesToCanonicalCodes() {
        assertThat(Locations.resolveLocation("us")).get()
                .extracting(Locations.Location::code).isEqualTo("2840");
        assertThat(Locations.resolveLocation("UK")).get()
                .extracting(Locations.Location::code).isEqualTo("2826");
        assertThat(Locations.resolveLocation("gb")).get()
                .extracting(Locations.Location::name).isEqualTo("United Kingdom");
        assertThat(Locations.resolveLocation("in")).get()
                .extracting(Locations.Location::name).isEqualTo("India");
    }

    @Test
    void resolvesLanguagesByNameAndCode() {
        assertThat(Locations.resolveLanguage("en")).get()
                .extracting(Locations.Language::name).isEqualTo("English");
        assertThat(Locations.resolveLanguage("German")).get()
                .extracting(Locations.Language::code).isEqualTo("de");
        assertThat(Locations.resolveLanguage("klingon")).isEmpty();
    }

    @Test
    void deviceParsingAcceptsLabelsAndNames() {
        assertThat(Device.parseOrThrow("Desktop")).isEqualTo(Device.DESKTOP);
        assertThat(Device.parseOrThrow("mobile")).isEqualTo(Device.MOBILE);
        assertThat(Device.DESKTOP.providerValue()).isEqualTo("desktop");
        assertThatThrownBy(() -> Device.parseOrThrow("tablet")).isInstanceOf(RuntimeException.class);
    }
}
