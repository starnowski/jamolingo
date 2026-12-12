package com.github.starnowski.jamolingo.core.operators.url;

import com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult;

/**
 * Represents the result of parsing all OData system query options for a single {@link
 * UrlParserMode}.
 */
public interface UrlResult extends OlingoOperatorResult {

  /** Facet branch key used for the count pipeline in {@link UrlParserMode#LIST_COUNT} mode. */
  String FACET_COUNT_KEY = "count";

  /** Facet branch key used for the list pipeline in {@link UrlParserMode#LIST_COUNT} mode. */
  String FACET_LIST_KEY = "list";

  /**
   * Returns the {@link UrlParserMode} for which this result was generated.
   *
   * @return the URL parser mode
   */
  default UrlParserMode getMode() {
    return UrlParserMode.fromOperatorType(getOperatorType());
  }
}
