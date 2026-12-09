package com.github.starnowski.jamolingo.core.operators.apply;

import com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult;
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType;

/**
 * Represents aggregation pipeline stages added directly by an OData $apply item parser rather than
 * delegated to another OData operator parser.
 */
public interface ApplyNestedStageResult extends OlingoOperatorResult {

  @Override
  default OlingoOperatorType getOperatorType() {
    return OlingoOperatorType.APPLY_ITEM;
  }
}
