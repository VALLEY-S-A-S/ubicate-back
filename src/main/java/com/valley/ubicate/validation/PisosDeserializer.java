package com.valley.ubicate.validation;

import java.io.IOException;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;

public class PisosDeserializer extends JsonDeserializer<Integer> {

    @Override
    public Integer deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        if (parser.currentToken() == JsonToken.VALUE_NULL) {
            return null;
        }

        if (parser.currentToken() == JsonToken.VALUE_STRING) {
            String text = parser.getText();
            if (text == null || text.trim().isEmpty()) {
                return null;
            }
            throw new InvalidFormatException(parser, "El número de pisos debe ser un número entero", text, Integer.class);
        }

        if (parser.currentToken() != JsonToken.VALUE_NUMBER_INT) {
            throw new InvalidFormatException(parser, "El número de pisos debe ser un número entero",
                    parser.getValueAsString(), Integer.class);
        }

        return parser.getIntValue();
    }
}
