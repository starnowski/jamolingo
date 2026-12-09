package com.github.starnowski.jamolingo.core.operators.apply;

import com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult;
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType;

/** Represents the result of parsing an OData apply option. */
public interface ApplyOperatorResult extends OlingoOperatorResult {

  /**
   * Returns {@link OlingoOperatorType#APPLY}.
   *
   * @return the APPLY operator type
   */
  @Override
  default OlingoOperatorType getOperatorType() {
    return OlingoOperatorType.APPLY;
  }
}
