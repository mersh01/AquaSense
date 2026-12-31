package com.aquasense.translation;

import com.aquasense.translation.application.TranslationExceptions.InvalidTranslationValueException;
import com.aquasense.translation.application.TranslationExceptions.UnknownTranslationKeyException;
import com.aquasense.translation.application.TranslationValueRules;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TranslationValueRulesTest {

    @Test
    void rejectsUnknownKeysHtmlAndChangedPlaceholders() {
        assertThatThrownBy(() -> TranslationValueRules.requireKnownKey("missing.key", Set.of("common.save")))
                .isInstanceOf(UnknownTranslationKeyException.class);
        assertThatThrownBy(() -> TranslationValueRules.requirePlainText("<b>Save</b>"))
                .isInstanceOf(InvalidTranslationValueException.class);
        assertThatThrownBy(() -> TranslationValueRules.requireMatchingPlaceholders("Welcome, {name}", "Welcome"))
                .isInstanceOf(InvalidTranslationValueException.class);
        TranslationValueRules.requireMatchingPlaceholders("Welcome, {name}", "እንኳን ደህና መጡ, {name}");
        assertThat(TranslationValueRules.requirePlainText("  Save  ")).isEqualTo("Save");
    }
}
