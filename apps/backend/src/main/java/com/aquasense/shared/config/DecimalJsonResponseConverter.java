package com.aquasense.shared.config;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.module.SimpleModule;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.lang.Nullable;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;

/** Opt-in precision for clients that would otherwise parse decimal numbers as doubles. */
final class DecimalJsonResponseConverter extends MappingJackson2HttpMessageConverter {

    private static final MediaType DECIMAL_JSON = MediaType.valueOf("application/vnd.aquasense.decimal+json");

    DecimalJsonResponseConverter(ObjectMapper mapper) {
        super(mapper.copy().registerModule(new SimpleModule("decimal-strings")
                .addSerializer(BigDecimal.class, new JsonSerializer<BigDecimal>() {
                    @Override
                    public void serialize(BigDecimal value, JsonGenerator generator, SerializerProvider serializers)
                            throws IOException {
                        generator.writeString(value.toPlainString());
                    }
                })));
        setSupportedMediaTypes(List.of(DECIMAL_JSON));
    }

    @Override
    protected boolean canRead(@Nullable MediaType mediaType) {
        return false;
    }

    @Override
    protected boolean canWrite(@Nullable MediaType mediaType) {
        // Exclude the default/wildcard response negotiation path.
        return mediaType != null && DECIMAL_JSON.includes(mediaType);
    }
}
