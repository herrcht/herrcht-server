package io.github.herrcht.apps.status.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SupportedLanguageTest {

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "invalid", "zz", "123", "english"})
    @DisplayName("Should fallback to 'en' when language parameter is null, blank or unsupported")
    void shouldFallbackToEnglishForInvalidValues(String input) {
        assertEquals("en", SupportedLanguage.resolveCode(input));
        assertEquals(SupportedLanguage.EN, SupportedLanguage.fromCode(input));
    }

    @Test
    @DisplayName("Should resolve valid ISO 639-1 codes and regional tags")
    void shouldResolveValidCodesAndRegionalTags() {
        assertEquals("pt", SupportedLanguage.resolveCode("pt"));
        assertEquals("pt", SupportedLanguage.resolveCode("PT"));
        assertEquals("pt", SupportedLanguage.resolveCode("pt-BR"));
        assertEquals("pt", SupportedLanguage.resolveCode("pt_BR"));
        assertEquals("es", SupportedLanguage.resolveCode("  es-AR  "));
        assertEquals("de", SupportedLanguage.resolveCode("de"));
        assertEquals("ja", SupportedLanguage.resolveCode("ja-JP"));
    }
}