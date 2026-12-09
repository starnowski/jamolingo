package com.github.starnowski.jamolingo.core.operators.expand;

import com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult;
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType;
import java.util.Map;

/** Represents the result of processing an OData $expand system query option. */
public interface ExpandOperatorResult extends OlingoOperatorResult {

  /**
   * Returns a map of expanded navigation property names to their corresponding expand element
   * metadata.
   *
   * @return map of navigation property names to ExpandElement instances
   */
  Map<String, ExpandElement> getExpandElements();

  /**
   * Returns {@link OlingoOperatorType#EXPAND}.
   *
   * @return the EXPAND operator type
   */
  @Override
  default OlingoOperatorType getOperatorType() {
    return OlingoOperatorType.EXPAND;
  }
}
