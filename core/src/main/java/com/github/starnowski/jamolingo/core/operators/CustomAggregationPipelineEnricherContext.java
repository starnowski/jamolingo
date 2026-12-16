package com.github.starnowski.jamolingo.core.operators;

/** Context passed to a {@link CustomAggregationPipelineEnricher} during pipeline generation. */
public interface CustomAggregationPipelineEnricherContext {

  /**
   * Returns the OData operator type for which the enricher is being executed.
   *
   * @return the target operator type
   */
  OlingoOperatorType getOperatorType();

  /**
   * Returns the execution position relative to the target operator.
   *
   * @return the execution position, or null if unspecified
   */
  default CustomAggregationPipelineEnricherPosition getPosition() {
    return null;
  }
}
