package com.github.starnowski.jamolingo.core.operators.filter;

import org.apache.olingo.server.api.uri.queryoption.expression.Literal;
import org.bson.conversions.Bson;

/** Default implementation of the LiteralToBsonConverter. */
public class DefaultLiteralToBsonConverter implements LiteralToBsonConverter {
  @Override
  public Bson convert(Literal literal) {
    String text = literal.getText();
    if (text == null || "null".equals(text)) {
      return literal(null);
    }
    if (text.length() >= 2 && text.startsWith("'") && text.endsWith("'")) {
      return literal(
          text.substring(1, text.length() - 1)
              .replace("''", "'")); // placeholder, field comes later
    }
    try {
      return literal(Integer.parseInt(text));
    } catch (NumberFormatException e) {
      try {
        return literal(Long.parseLong(text));
      } catch (NumberFormatException e2) {
        try {
          return literal(Double.parseDouble(text));
        } catch (NumberFormatException ignored) {
        }
      }
    }
    return literal(text);
  }
}
