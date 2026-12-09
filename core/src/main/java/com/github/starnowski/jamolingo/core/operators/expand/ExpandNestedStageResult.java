package com.github.starnowski.jamolingo.core.operators.expand;

import com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult;
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType;

/**
 * Represents aggregation pipeline stages added directly by
 * ODataExpandToMongoAggregationPipelineParser rather than delegated to another OData operator
 * parser.
 */
public interface ExpandNestedStageResult extends OlingoOperatorResult {

  /**
   * Returns {@link OlingoOperatorType#EXPAND_NESTED_STAGE}.
   *
   * @return the EXPAND_NESTED_STAGE operator type
   */
  @Override
  default OlingoOperatorType getOperatorType() {
    return OlingoOperatorType.EXPAND_NESTED_STAGE;
  }
}
