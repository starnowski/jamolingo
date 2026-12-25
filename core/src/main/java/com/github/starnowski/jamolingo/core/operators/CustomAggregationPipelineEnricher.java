package com.github.starnowski.jamolingo.core.operators;

import org.apache.olingo.server.api.uri.UriInfo;

/**
 * Functional interface for enriching a MongoDB aggregation pipeline with custom stages before or
 * after an OData operator, or amending/replacing the target operator's result in an {@link
 * CustomAggregationPipelineEnricherPosition#AFTER} hook.
 */
@FunctionalInterface
public interface CustomAggregationPipelineEnricher {

  /**
   * Produces custom aggregation pipeline stages or an amended operator result for the given OData
   * request and enricher context. The provided {@link CustomAggregationPipelineEnricherContext}
   * exposes the target operator type, execution position, unmodifiable snapshots of
   * already-accumulated stages and preceding operator results, the target operator's own result
   * (for AFTER hooks), the active {@code UrlParserMode}, and the active {@code
   * EdmMongoContextFacade}. Returning null is always a no-op. Returning a result with {@link
   * OlingoOperatorResult#isReplaceTargetOperatorResult()} set to false (the default) appends its
   * stages if non-empty and is a no-op if empty. Returning a result with {@link
   * OlingoOperatorResult#isReplaceTargetOperatorResult()} set to true from an AFTER hook replaces
   * the target operator's {@link OlingoOperatorResult} in place (or removes it when stages are
   * empty, or inserts the stages when the target operator produced no result); in a BEFORE hook, no
   * target operator exists yet so non-empty stages are appended.
   *
   * @param uriInfo the parsed OData URI information, or null if invoked without a UriInfo
   * @param context the enricher execution context describing the target operator, position, and
   *     current pipeline state
   * @return an operator result containing stages to add or replace, or null (or an empty-stages
   *     result with {@code isReplaceTargetOperatorResult() == false}) to make no changes
   */
  OlingoOperatorResult handle(UriInfo uriInfo, CustomAggregationPipelineEnricherContext context);
}
