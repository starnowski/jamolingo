package com.github.starnowski.jamolingo.core.operators;

import org.apache.olingo.server.api.uri.UriInfo;

/**
 * Functional interface for enriching a MongoDB aggregation pipeline with custom stages before or
 * after an OData operator.
 */
@FunctionalInterface
public interface CustomAggregationPipelineEnricher {

  /**
   * Produces custom aggregation pipeline stages for the given OData request and enricher context.
   *
   * @param uriInfo the parsed OData URI information, or null if invoked without a UriInfo
   * @param context the enricher execution context describing the target operator and position
   * @return an operator result containing stages to add, or null (or an empty-stages result) to add
   *     no stages
   */
  OlingoOperatorResult handle(UriInfo uriInfo, CustomAggregationPipelineEnricherContext context);
}
