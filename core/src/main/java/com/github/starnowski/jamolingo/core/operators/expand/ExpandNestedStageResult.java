package com.github.starnowski.jamolingo.core.operators.expand;

import com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult;
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType;

/**
 * Represents aggregation pipeline stages added directly by
 * ODataExpandToMongoAggregationPipelineParser rather than delegated to another OData operator
 * parser.
 */
public interface ExpandNestedStageResult extends OlingoOperatorResult {

  @Override
  default OlingoOperatorType getOperatorType() {
    return OlingoOperatorType.EXPAND_NESTED_STAGE;
  }
}
