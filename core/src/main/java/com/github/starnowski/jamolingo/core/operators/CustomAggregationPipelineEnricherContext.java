package com.github.starnowski.jamolingo.core.operators;

import com.github.starnowski.jamolingo.core.api.EdmMongoContextFacade;
import com.github.starnowski.jamolingo.core.operators.url.UrlParserMode;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import org.bson.conversions.Bson;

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

  /**
   * Returns an unmodifiable snapshot of MongoDB aggregation pipeline stages already accumulated in
   * the current pipeline scope (root pipeline, current $facet branch, or $expand $lookup
   * sub-pipeline) at the moment this enricher is invoked.
   *
   * @return unmodifiable list of current pipeline stages, empty list by default
   */
  default List<Bson> getCurrentStages() {
    return Collections.emptyList();
  }

  /**
   * Returns an unmodifiable snapshot of {@link OlingoOperatorResult} instances already produced in
   * the current pipeline scope before this enricher runs.
   *
   * @return unmodifiable list of preceding operator results, empty list by default
   */
  default List<OlingoOperatorResult> getPrecedingOperatorResults() {
    return Collections.emptyList();
  }

  /**
   * For {@link CustomAggregationPipelineEnricherPosition#AFTER} enrichers, returns the {@link
   * OlingoOperatorResult} produced by the target operator immediately preceding this hook (or its
   * latest replacement from an earlier chained AFTER enricher). Empty for {@link
   * CustomAggregationPipelineEnricherPosition#BEFORE} enrichers or when the target operator was not
   * invoked or produced no result.
   *
   * @return optional target operator result, empty by default
   */
  default Optional<OlingoOperatorResult> getCurrentOperatorResult() {
    return Optional.empty();
  }

  /**
   * Returns the active {@link UrlParserMode} when invoked from {@code UrlParser}.
   *
   * @return optional active URL parser mode, empty by default
   */
  default Optional<UrlParserMode> getUrlParserMode() {
    return Optional.empty();
  }

  /**
   * Returns the active {@link EdmMongoContextFacade} for the current root or expanded entity scope.
   *
   * @return optional active EDM-to-Mongo context facade, empty by default
   */
  default Optional<EdmMongoContextFacade> getEdmMongoContextFacade() {
    return Optional.empty();
  }
}
