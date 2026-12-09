package com.github.starnowski.jamolingo.core.operators.skip;

import com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult;
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType;

/** Represents the result of processing an OData $skip system query option. */
public interface SkipOperatorResult extends OlingoOperatorResult {

  /**
   * Returns the value specified for the $skip option.
   *
   * @return the skip value
   */
  int getSkipValue();

  /**
   * Returns {@link OlingoOperatorType#SKIP}.
   *
   * @return the SKIP operator type
   */
  @Override
  default OlingoOperatorType getOperatorType() {
    return OlingoOperatorType.SKIP;
  }
}
