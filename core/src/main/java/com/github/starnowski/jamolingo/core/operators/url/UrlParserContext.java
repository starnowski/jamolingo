package com.github.starnowski.jamolingo.core.operators.url;

import com.github.starnowski.jamolingo.core.api.EdmMongoContextFacade;
import com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnrichers;
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType;
import com.github.starnowski.jamolingo.core.operators.apply.ApplySearchToMongoPipelineParser;
import com.github.starnowski.jamolingo.core.operators.expand.ExpandParserContext;
import com.github.starnowski.jamolingo.core.operators.filter.MongoFilterVisitorCommonContext;
import com.github.starnowski.jamolingo.core.operators.orderby.OdataOrderByToMongoSortParserContext;
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchLookupParser;
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchOptions;
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoTextSearchParser;
import com.github.starnowski.jamolingo.core.operators.search.SearchOperatorResult;
import com.github.starnowski.jamolingo.core.operators.select.OdataSelectToMongoProjectParserContext;
import com.github.starnowski.jamolingo.core.utils.NavigationPropertyLookupContext;
import java.util.Collections;
import java.util.Map;
import java.util.Set;

/** Context configuration for parsing all OData system query options via UrlParser. */
public interface UrlParserContext {

  /** Default field name used for the MongoDB $count stage output. */
  String DEFAULT_COUNT_FIELD_NAME = "count";

  /**
   * Returns the ordered set of execution modes to generate pipelines for. Defaults to a single-item
   * set containing {@link UrlParserMode#LIST}.
   *
   * @return ordered set of URL parser modes
   */
  default Set<UrlParserMode> getModes() {
    return Collections.singleton(UrlParserMode.LIST);
  }

  /**
   * Returns the EDM-to-MongoDB context facade used to resolve property paths. If null, a default
   * facade is used.
   *
   * @return the EDM MongoDB context facade, or null to use the default
   */
  default EdmMongoContextFacade getEdmMongoContextFacade() {
    return null;
  }

  /**
   * Returns the field name used in the MongoDB $count stage.
   *
   * @return the count field name
   */
  default String getCountFieldName() {
    return DEFAULT_COUNT_FIELD_NAME;
  }

  /**
   * Returns the optional common context for the $filter visitor.
   *
   * @return the filter visitor common context, or null to use the default
   */
  default MongoFilterVisitorCommonContext getFilterVisitorCommonContext() {
    return null;
  }

  /**
   * Returns the optional context for the $orderby parser.
   *
   * @return the orderby parser context, or null to use the default
   */
  default OdataOrderByToMongoSortParserContext getOrderByParserContext() {
    return null;
  }

  /**
   * Returns the optional context for the $select parser.
   *
   * @return the select parser context, or null to use the default
   */
  default OdataSelectToMongoProjectParserContext getSelectParserContext() {
    return null;
  }

  /**
   * Returns the optional context for the $expand parser.
   *
   * @return the expand parser context, or null to use the default
   */
  default ExpandParserContext getExpandParserContext() {
    return null;
  }

  /**
   * Returns the optional primary text search parser used when $search is the first stage in the
   * pipeline.
   *
   * @return the search parser, or null if not configured
   */
  default ODataSearchToMongoTextSearchParser<
          ODataSearchToMongoAtlasSearchOptions, ? extends SearchOperatorResult>
      getSearchParser() {
    return null;
  }

  /**
   * Returns the optional Atlas Search lookup parser used when $search runs after earlier pipeline
   * stages such as $apply.
   *
   * @return the lookup search parser, or null if not configured
   */
  default ODataSearchToMongoAtlasSearchLookupParser getLookupSearchParser() {
    return null;
  }

  /**
   * Returns the optional MongoDB Atlas Search options passed to search parsers.
   *
   * @return the Atlas Search options, or null if not configured
   */
  default ODataSearchToMongoAtlasSearchOptions getSearchOptions() {
    return null;
  }

  /**
   * Returns the optional delegate search parser for search(...) transformations inside $apply.
   *
   * @return the apply search delegate parser, or null if not configured
   */
  default ApplySearchToMongoPipelineParser getApplySearchToMongoPipelineParser() {
    return null;
  }

  /**
   * Returns the optional navigation property lookup context used to build $lookup and $unset stages
   * when operators reference navigation properties.
   *
   * @return the navigation property lookup context, or null if not configured
   */
  default NavigationPropertyLookupContext getNavigationPropertyLookupContext() {
    return null;
  }

  /**
   * Returns the configuration controlling whether automatic navigation property lookup stages are
   * built for $select, $filter, $orderby, and $apply. Defaults to a configuration with all flags
   * disabled (false).
   *
   * @return the automatic navigation lookups stage builder configuration
   */
  default AutoNavigationLookupsStageBuilderConfig getAutoNavigationLookupsStageBuilderConfig() {
    return DefaultAutoNavigationLookupsStageBuilderConfig.builder().build();
  }

  /**
   * Returns custom aggregation pipeline enrichers registered in the global scope, executed as a
   * fallback during both root URL processing and $expand processing when no scope-specific enricher
   * is registered for a given operator type and position.
   *
   * @return map of operator type to custom aggregation pipeline enrichers
   */
  default Map<OlingoOperatorType, CustomAggregationPipelineEnrichers>
      getGlobalCustomAggregationPipelineEnrichers() {
    return Collections.emptyMap();
  }

  /**
   * Returns custom aggregation pipeline enrichers registered in the root scope, executed only
   * during root URL processing and taking priority over global enrichers for any operator type and
   * position where one or more root enrichers are registered.
   *
   * @return map of operator type to custom aggregation pipeline enrichers
   */
  default Map<OlingoOperatorType, CustomAggregationPipelineEnrichers>
      getRootCustomAggregationPipelineEnrichers() {
    return Collections.emptyMap();
  }

  /**
   * Returns custom aggregation pipeline enrichers registered in the expand scope, executed only
   * during $expand processing and taking priority over global enrichers for any operator type and
   * position where one or more expand enrichers are registered.
   *
   * @return map of operator type to custom aggregation pipeline enrichers
   */
  default Map<OlingoOperatorType, CustomAggregationPipelineEnrichers>
      getExpandCustomAggregationPipelineEnrichers() {
    return Collections.emptyMap();
  }

  /**
   * Returns whether entity key predicates from the root UriResourceEntitySet in UriInfo should be
   * translated into a $match stage and included in the generated aggregation pipeline. Defaults to
   * false for backward compatibility.
   *
   * @return true if key predicates should be translated into a $match stage, false otherwise
   */
  default boolean isIncludeKeyPredicates() {
    return false;
  }
}
