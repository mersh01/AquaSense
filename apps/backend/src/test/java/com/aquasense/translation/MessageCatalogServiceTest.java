package com.aquasense.translation;

import com.aquasense.translation.application.MessageCatalogService;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MessageCatalogServiceTest {

    @Test
    void interpolatesNamedPlaceholders() {
        assertThat(MessageCatalogService.interpolate(
                        "Your AquaSense code is {code}. It expires in {minutes} minutes.",
                        Map.of("code", "123456", "minutes", 10)))
                .isEqualTo("Your AquaSense code is 123456. It expires in 10 minutes.");
    }
}
