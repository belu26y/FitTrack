package com.fittrack.backend;

import java.math.BigDecimal;
import java.util.regex.Pattern;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

public final class CantidadJson {
    private CantidadJson() {}

    public static final class Entera extends ValueDeserializer<Integer> {
        @Override
        public Integer deserialize(JsonParser parser, DeserializationContext context) {
            if (parser.currentToken() != JsonToken.VALUE_NUMBER_INT || parser.getString().startsWith("-"))
                return context.reportInputMismatch(this, "Se requiere un entero sin signo.");
            return parser.getIntValue();
        }
    }

    public static final class Decimal extends ValueDeserializer<BigDecimal> {
        private static final Pattern FORMATO = Pattern.compile("[0-9]+(?:\\.[0-9]{1,2})?");

        @Override
        public BigDecimal deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.currentToken().isNumeric() || !FORMATO.matcher(parser.getString()).matches())
                return context.reportInputMismatch(this, "Se requiere un decimal sin signo de hasta dos decimales.");
            return parser.getDecimalValue();
        }
    }
}
