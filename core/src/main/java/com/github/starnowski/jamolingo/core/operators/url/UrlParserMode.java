package com.github.starnowski.jamolingo.core.operators.url;

import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType;

/**
 * Execution modes supported by UrlParser for generating MongoDB aggregation pipelines from OData
 * system query options.
 */
public enum UrlParserMode {

  /**
   * Produces an aggregation pipeline returning collection documents (paginated or full result set).
   */
  LIST(OlingoOperatorType.URL_LIST),

  /**
   * Produces an aggregation pipeline returning the total count of documents matching pre-pagination
   * conditions ($apply, $search, $filter).
   */
  COUNT(OlingoOperatorType.URL_COUNT),

  /**
   * Produces an aggregation pipeline containing pre-pagination stages followed by a $facet stage
   * with separate count and list branches.
   */
  LIST_COUNT(OlingoOperatorType.URL_LIST_COUNT);

  private final OlingoOperatorType operatorType;

  UrlParserMode(OlingoOperatorType operatorType) {
    this.operatorType = operatorType;
  }

  /**
   * Returns the corresponding {@link OlingoOperatorType} for this mode.
   *
   * @return the operator type corresponding to this mode
   */
  public OlingoOperatorType getOperatorType() {
    return operatorType;
  }

  /**
   * Resolves the {@link UrlParserMode} corresponding to the given {@link OlingoOperatorType}.
   *
   * @param operatorType the URL operator type to resolve
   * @return the matching UrlParserMode
   * @throws IllegalArgumentException if operatorType is null or not a URL operator type
   */
  public static UrlParserMode fromOperatorType(OlingoOperatorType operatorType) {
    if (operatorType == null) {
      throw new IllegalArgumentException("operatorType cannot be null");
    }
    for (UrlParserMode mode : values()) {
      if (mode.operatorType == operatorType) {
        return mode;
      }
    }
    throw new IllegalArgumentException("Unsupported URL operator type: " + operatorType);
  }
}
