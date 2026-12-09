package com.github.starnowski.jamolingo.core.operators.filter;

import com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult;
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType;

/** Represents the result of processing an OData $filter system query option. */
public interface FilterOperatorResult extends OlingoOperatorResult {

  /**
   * Returns {@link OlingoOperatorType#FILTER}.
   *
   * @return the FILTER operator type
   */
  @Override
  default OlingoOperatorType getOperatorType() {
    return OlingoOperatorType.FILTER;
  }
}
