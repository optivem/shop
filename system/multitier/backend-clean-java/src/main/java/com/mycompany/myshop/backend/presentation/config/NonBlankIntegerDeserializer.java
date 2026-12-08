package com.mycompany.myshop.backend.presentation.config;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

/**
 * Reads an {@link Integer} like Jackson does, except that an empty string is a malformed value, not
 * a missing one: Jackson would otherwise coerce {@code ""} to {@code null}, so a typed optional field
 * could not tell "left out" from "sent empty".
 */
public class NonBlankIntegerDeserializer extends ValueDeserializer<Integer> {

    @Override
    public Integer deserialize(JsonParser parser, DeserializationContext context) {
        if (parser.hasToken(JsonToken.VALUE_STRING) && parser.getString().isBlank()) {
            return (Integer) context.handleWeirdStringValue(
                    Integer.class, parser.getString(), "an empty string is not a valid integer");
        }
        return context.readValue(parser, Integer.class);
    }
}
