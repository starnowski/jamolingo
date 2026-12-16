package com.github.starnowski.jamolingo.core.operators;

/**
 * Execution position of a {@link CustomAggregationPipelineEnricher} relative to a target OData
 * operator.
 */
public enum CustomAggregationPipelineEnricherPosition {
  /** Execute before the target OData operator stages are added. */
  BEFORE,
  /** Execute after the target OData operator stages are added. */
  AFTER
}
