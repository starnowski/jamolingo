package com.github.starnowski.jamolingo.core.operators.url;

import com.github.starnowski.jamolingo.core.api.EdmMongoContextFacade;
import com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnricher;
import com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnricherPosition;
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
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Default immutable implementation of {@link UrlParserContext}. */
public class DefaultUrlParserContext implements UrlParserContext {

  private final Set<UrlParserMode> modes;
  private final EdmMongoContextFacade edmMongoContextFacade;
  private final String countFieldName;
  private final MongoFilterVisitorCommonContext filterVisitorCommonContext;
  private final OdataOrderByToMongoSortParserContext orderByParserContext;
  private final OdataSelectToMongoProjectParserContext selectParserContext;
  private final ExpandParserContext expandParserContext;
  private final ODataSearchToMongoTextSearchParser<
          ODataSearchToMongoAtlasSearchOptions, ? extends SearchOperatorResult>
      searchParser;
  private final ODataSearchToMongoAtlasSearchLookupParser lookupSearchParser;
  private final ODataSearchToMongoAtlasSearchOptions searchOptions;
  private final ApplySearchToMongoPipelineParser applySearchToMongoPipelineParser;
  private final NavigationPropertyLookupContext navigationPropertyLookupContext;
  private final AutoNavigationLookupsStageBuilderConfig autoNavigationLookupsStageBuilderConfig;
  private final Map<OlingoOperatorType, CustomAggregationPipelineEnrichers>
      globalCustomAggregationPipelineEnrichers;
  private final Map<OlingoOperatorType, CustomAggregationPipelineEnrichers>
      rootCustomAggregationPipelineEnrichers;
  private final Map<OlingoOperatorType, CustomAggregationPipelineEnrichers>
      expandCustomAggregationPipelineEnrichers;
  private final boolean includeKeyPredicates;

  /**
   * Constructs a new DefaultUrlParserContext with automatic navigation lookups disabled by default.
   *
   * @param modes the ordered collection of execution modes (defaults to LIST if null or empty)
   * @param edmMongoContextFacade the EDM-to-MongoDB context facade
   * @param countFieldName the count field name (defaults to "count" if null or empty)
   * @param filterVisitorCommonContext the optional common context for $filter
   * @param orderByParserContext the optional context for $orderby
   * @param selectParserContext the optional context for $select
   * @param expandParserContext the optional context for $expand
   * @param searchParser the optional primary search parser
   * @param lookupSearchParser the optional lookup search parser
   * @param searchOptions the optional Atlas Search options
   * @param applySearchToMongoPipelineParser the optional search parser for $apply search(...)
   * @param navigationPropertyLookupContext the optional navigation property lookup context
   * @throws IllegalArgumentException if modes contains a null element
   */
  public DefaultUrlParserContext(
      Collection<UrlParserMode> modes,
      EdmMongoContextFacade edmMongoContextFacade,
      String countFieldName,
      MongoFilterVisitorCommonContext filterVisitorCommonContext,
      OdataOrderByToMongoSortParserContext orderByParserContext,
      OdataSelectToMongoProjectParserContext selectParserContext,
      ExpandParserContext expandParserContext,
      ODataSearchToMongoTextSearchParser<
              ODataSearchToMongoAtlasSearchOptions, ? extends SearchOperatorResult>
          searchParser,
      ODataSearchToMongoAtlasSearchLookupParser lookupSearchParser,
      ODataSearchToMongoAtlasSearchOptions searchOptions,
      ApplySearchToMongoPipelineParser applySearchToMongoPipelineParser,
      NavigationPropertyLookupContext navigationPropertyLookupContext) {
    this(
        modes,
        edmMongoContextFacade,
        countFieldName,
        filterVisitorCommonContext,
        orderByParserContext,
        selectParserContext,
        expandParserContext,
        searchParser,
        lookupSearchParser,
        searchOptions,
        applySearchToMongoPipelineParser,
        navigationPropertyLookupContext,
        null);
  }

  /**
   * Constructs a new DefaultUrlParserContext.
   *
   * @param modes the ordered collection of execution modes (defaults to LIST if null or empty)
   * @param edmMongoContextFacade the EDM-to-MongoDB context facade
   * @param countFieldName the count field name (defaults to "count" if null or empty)
   * @param filterVisitorCommonContext the optional common context for $filter
   * @param orderByParserContext the optional context for $orderby
   * @param selectParserContext the optional context for $select
   * @param expandParserContext the optional context for $expand
   * @param searchParser the optional primary search parser
   * @param lookupSearchParser the optional lookup search parser
   * @param searchOptions the optional Atlas Search options
   * @param applySearchToMongoPipelineParser the optional search parser for $apply search(...)
   * @param navigationPropertyLookupContext the optional navigation property lookup context
   * @param autoNavigationLookupsStageBuilderConfig the optional configuration for automatic
   *     navigation property lookup stage building (defaults to all flags false if null)
   * @throws IllegalArgumentException if modes contains a null element
   */
  public DefaultUrlParserContext(
      Collection<UrlParserMode> modes,
      EdmMongoContextFacade edmMongoContextFacade,
      String countFieldName,
      MongoFilterVisitorCommonContext filterVisitorCommonContext,
      OdataOrderByToMongoSortParserContext orderByParserContext,
      OdataSelectToMongoProjectParserContext selectParserContext,
      ExpandParserContext expandParserContext,
      ODataSearchToMongoTextSearchParser<
              ODataSearchToMongoAtlasSearchOptions, ? extends SearchOperatorResult>
          searchParser,
      ODataSearchToMongoAtlasSearchLookupParser lookupSearchParser,
      ODataSearchToMongoAtlasSearchOptions searchOptions,
      ApplySearchToMongoPipelineParser applySearchToMongoPipelineParser,
      NavigationPropertyLookupContext navigationPropertyLookupContext,
      AutoNavigationLookupsStageBuilderConfig autoNavigationLookupsStageBuilderConfig) {
    this(
        modes,
        edmMongoContextFacade,
        countFieldName,
        filterVisitorCommonContext,
        orderByParserContext,
        selectParserContext,
        expandParserContext,
        searchParser,
        lookupSearchParser,
        searchOptions,
        applySearchToMongoPipelineParser,
        navigationPropertyLookupContext,
        autoNavigationLookupsStageBuilderConfig,
        Collections.emptyMap(),
        Collections.emptyMap(),
        Collections.emptyMap());
  }

  /**
   * Constructs a new DefaultUrlParserContext with custom aggregation pipeline enrichers.
   *
   * @param modes the ordered collection of execution modes (defaults to LIST if null or empty)
   * @param edmMongoContextFacade the EDM-to-MongoDB context facade
   * @param countFieldName the count field name (defaults to "count" if null or empty)
   * @param filterVisitorCommonContext the optional common context for $filter
   * @param orderByParserContext the optional context for $orderby
   * @param selectParserContext the optional context for $select
   * @param expandParserContext the optional context for $expand
   * @param searchParser the optional primary search parser
   * @param lookupSearchParser the optional lookup search parser
   * @param searchOptions the optional Atlas Search options
   * @param applySearchToMongoPipelineParser the optional search parser for $apply search(...)
   * @param navigationPropertyLookupContext the optional navigation property lookup context
   * @param autoNavigationLookupsStageBuilderConfig the optional configuration for automatic
   *     navigation property lookup stage building (defaults to all flags false if null)
   * @param globalCustomAggregationPipelineEnrichers optional global custom enrichers map
   * @param rootCustomAggregationPipelineEnrichers optional root custom enrichers map
   * @param expandCustomAggregationPipelineEnrichers optional expand custom enrichers map
   * @throws IllegalArgumentException if modes contains a null element or any enricher map contains
   *     a null key
   */
  public DefaultUrlParserContext(
      Collection<UrlParserMode> modes,
      EdmMongoContextFacade edmMongoContextFacade,
      String countFieldName,
      MongoFilterVisitorCommonContext filterVisitorCommonContext,
      OdataOrderByToMongoSortParserContext orderByParserContext,
      OdataSelectToMongoProjectParserContext selectParserContext,
      ExpandParserContext expandParserContext,
      ODataSearchToMongoTextSearchParser<
              ODataSearchToMongoAtlasSearchOptions, ? extends SearchOperatorResult>
          searchParser,
      ODataSearchToMongoAtlasSearchLookupParser lookupSearchParser,
      ODataSearchToMongoAtlasSearchOptions searchOptions,
      ApplySearchToMongoPipelineParser applySearchToMongoPipelineParser,
      NavigationPropertyLookupContext navigationPropertyLookupContext,
      AutoNavigationLookupsStageBuilderConfig autoNavigationLookupsStageBuilderConfig,
      Map<OlingoOperatorType, CustomAggregationPipelineEnrichers>
          globalCustomAggregationPipelineEnrichers,
      Map<OlingoOperatorType, CustomAggregationPipelineEnrichers>
          rootCustomAggregationPipelineEnrichers,
      Map<OlingoOperatorType, CustomAggregationPipelineEnrichers>
          expandCustomAggregationPipelineEnrichers) {
    this(
        modes,
        edmMongoContextFacade,
        countFieldName,
        filterVisitorCommonContext,
        orderByParserContext,
        selectParserContext,
        expandParserContext,
        searchParser,
        lookupSearchParser,
        searchOptions,
        applySearchToMongoPipelineParser,
        navigationPropertyLookupContext,
        autoNavigationLookupsStageBuilderConfig,
        globalCustomAggregationPipelineEnrichers,
        rootCustomAggregationPipelineEnrichers,
        expandCustomAggregationPipelineEnrichers,
        false);
  }

  /**
   * Constructs a new DefaultUrlParserContext with custom aggregation pipeline enrichers and
   * key-predicate inclusion control.
   *
   * @param modes the ordered collection of execution modes (defaults to LIST if null or empty)
   * @param edmMongoContextFacade the EDM-to-MongoDB context facade
   * @param countFieldName the count field name (defaults to "count" if null or empty)
   * @param filterVisitorCommonContext the optional common context for $filter
   * @param orderByParserContext the optional context for $orderby
   * @param selectParserContext the optional context for $select
   * @param expandParserContext the optional context for $expand
   * @param searchParser the optional primary search parser
   * @param lookupSearchParser the optional lookup search parser
   * @param searchOptions the optional Atlas Search options
   * @param applySearchToMongoPipelineParser the optional search parser for $apply search(...)
   * @param navigationPropertyLookupContext the optional navigation property lookup context
   * @param autoNavigationLookupsStageBuilderConfig the optional configuration for automatic
   *     navigation property lookup stage building (defaults to all flags false if null)
   * @param globalCustomAggregationPipelineEnrichers optional global custom enrichers map
   * @param rootCustomAggregationPipelineEnrichers optional root custom enrichers map
   * @param expandCustomAggregationPipelineEnrichers optional expand custom enrichers map
   * @param includeKeyPredicates whether to translate root entity key predicates into a $match stage
   * @throws IllegalArgumentException if modes contains a null element or any enricher map contains
   *     a null key
   */
  public DefaultUrlParserContext(
      Collection<UrlParserMode> modes,
      EdmMongoContextFacade edmMongoContextFacade,
      String countFieldName,
      MongoFilterVisitorCommonContext filterVisitorCommonContext,
      OdataOrderByToMongoSortParserContext orderByParserContext,
      OdataSelectToMongoProjectParserContext selectParserContext,
      ExpandParserContext expandParserContext,
      ODataSearchToMongoTextSearchParser<
              ODataSearchToMongoAtlasSearchOptions, ? extends SearchOperatorResult>
          searchParser,
      ODataSearchToMongoAtlasSearchLookupParser lookupSearchParser,
      ODataSearchToMongoAtlasSearchOptions searchOptions,
      ApplySearchToMongoPipelineParser applySearchToMongoPipelineParser,
      NavigationPropertyLookupContext navigationPropertyLookupContext,
      AutoNavigationLookupsStageBuilderConfig autoNavigationLookupsStageBuilderConfig,
      Map<OlingoOperatorType, CustomAggregationPipelineEnrichers>
          globalCustomAggregationPipelineEnrichers,
      Map<OlingoOperatorType, CustomAggregationPipelineEnrichers>
          rootCustomAggregationPipelineEnrichers,
      Map<OlingoOperatorType, CustomAggregationPipelineEnrichers>
          expandCustomAggregationPipelineEnrichers,
      boolean includeKeyPredicates) {
    this.modes = copyModes(modes);
    this.edmMongoContextFacade = edmMongoContextFacade;
    this.countFieldName =
        countFieldName != null && !countFieldName.isEmpty()
            ? countFieldName
            : DEFAULT_COUNT_FIELD_NAME;
    this.filterVisitorCommonContext = filterVisitorCommonContext;
    this.orderByParserContext = orderByParserContext;
    this.selectParserContext = selectParserContext;
    this.expandParserContext = expandParserContext;
    this.searchParser = searchParser;
    this.lookupSearchParser = lookupSearchParser;
    this.searchOptions = searchOptions;
    this.applySearchToMongoPipelineParser = applySearchToMongoPipelineParser;
    this.navigationPropertyLookupContext = navigationPropertyLookupContext;
    this.autoNavigationLookupsStageBuilderConfig =
        autoNavigationLookupsStageBuilderConfig != null
            ? autoNavigationLookupsStageBuilderConfig
            : DefaultAutoNavigationLookupsStageBuilderConfig.builder().build();
    this.globalCustomAggregationPipelineEnrichers =
        CustomAggregationPipelineEnrichers.copyMap(globalCustomAggregationPipelineEnrichers);
    this.rootCustomAggregationPipelineEnrichers =
        CustomAggregationPipelineEnrichers.copyMap(rootCustomAggregationPipelineEnrichers);
    this.expandCustomAggregationPipelineEnrichers =
        CustomAggregationPipelineEnrichers.copyMap(expandCustomAggregationPipelineEnrichers);
    this.includeKeyPredicates = includeKeyPredicates;
  }

  private static Set<UrlParserMode> copyModes(Collection<UrlParserMode> modes) {
    if (modes == null || modes.isEmpty()) {
      return Collections.singleton(UrlParserMode.LIST);
    }
    Set<UrlParserMode> copy = new LinkedHashSet<>();
    for (UrlParserMode mode : modes) {
      if (mode == null) {
        throw new IllegalArgumentException("UrlParserMode cannot be null");
      }
      copy.add(mode);
    }
    return Collections.unmodifiableSet(copy);
  }

  @Override
  public Set<UrlParserMode> getModes() {
    return modes;
  }

  @Override
  public EdmMongoContextFacade getEdmMongoContextFacade() {
    return edmMongoContextFacade;
  }

  @Override
  public String getCountFieldName() {
    return countFieldName;
  }

  @Override
  public MongoFilterVisitorCommonContext getFilterVisitorCommonContext() {
    return filterVisitorCommonContext;
  }

  @Override
  public OdataOrderByToMongoSortParserContext getOrderByParserContext() {
    return orderByParserContext;
  }

  @Override
  public OdataSelectToMongoProjectParserContext getSelectParserContext() {
    return selectParserContext;
  }

  @Override
  public ExpandParserContext getExpandParserContext() {
    return expandParserContext;
  }

  @Override
  public ODataSearchToMongoTextSearchParser<
          ODataSearchToMongoAtlasSearchOptions, ? extends SearchOperatorResult>
      getSearchParser() {
    return searchParser;
  }

  @Override
  public ODataSearchToMongoAtlasSearchLookupParser getLookupSearchParser() {
    return lookupSearchParser;
  }

  @Override
  public ODataSearchToMongoAtlasSearchOptions getSearchOptions() {
    return searchOptions;
  }

  @Override
  public ApplySearchToMongoPipelineParser getApplySearchToMongoPipelineParser() {
    return applySearchToMongoPipelineParser;
  }

  @Override
  public NavigationPropertyLookupContext getNavigationPropertyLookupContext() {
    return navigationPropertyLookupContext;
  }

  @Override
  public AutoNavigationLookupsStageBuilderConfig getAutoNavigationLookupsStageBuilderConfig() {
    return autoNavigationLookupsStageBuilderConfig;
  }

  @Override
  public Map<OlingoOperatorType, CustomAggregationPipelineEnrichers>
      getGlobalCustomAggregationPipelineEnrichers() {
    return globalCustomAggregationPipelineEnrichers;
  }

  @Override
  public Map<OlingoOperatorType, CustomAggregationPipelineEnrichers>
      getRootCustomAggregationPipelineEnrichers() {
    return rootCustomAggregationPipelineEnrichers;
  }

  @Override
  public Map<OlingoOperatorType, CustomAggregationPipelineEnrichers>
      getExpandCustomAggregationPipelineEnrichers() {
    return expandCustomAggregationPipelineEnrichers;
  }

  @Override
  public boolean isIncludeKeyPredicates() {
    return includeKeyPredicates;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (o == null || getClass() != o.getClass()) return false;
    DefaultUrlParserContext that = (DefaultUrlParserContext) o;
    return includeKeyPredicates == that.includeKeyPredicates
        && Objects.equals(modes, that.modes)
        && Objects.equals(edmMongoContextFacade, that.edmMongoContextFacade)
        && Objects.equals(countFieldName, that.countFieldName)
        && Objects.equals(filterVisitorCommonContext, that.filterVisitorCommonContext)
        && Objects.equals(orderByParserContext, that.orderByParserContext)
        && Objects.equals(selectParserContext, that.selectParserContext)
        && Objects.equals(expandParserContext, that.expandParserContext)
        && Objects.equals(searchParser, that.searchParser)
        && Objects.equals(lookupSearchParser, that.lookupSearchParser)
        && Objects.equals(searchOptions, that.searchOptions)
        && Objects.equals(applySearchToMongoPipelineParser, that.applySearchToMongoPipelineParser)
        && Objects.equals(navigationPropertyLookupContext, that.navigationPropertyLookupContext)
        && Objects.equals(
            autoNavigationLookupsStageBuilderConfig, that.autoNavigationLookupsStageBuilderConfig)
        && Objects.equals(
            globalCustomAggregationPipelineEnrichers, that.globalCustomAggregationPipelineEnrichers)
        && Objects.equals(
            rootCustomAggregationPipelineEnrichers, that.rootCustomAggregationPipelineEnrichers)
        && Objects.equals(
            expandCustomAggregationPipelineEnrichers,
            that.expandCustomAggregationPipelineEnrichers);
  }

  @Override
  public int hashCode() {
    return Objects.hash(
        modes,
        edmMongoContextFacade,
        countFieldName,
        filterVisitorCommonContext,
        orderByParserContext,
        selectParserContext,
        expandParserContext,
        searchParser,
        lookupSearchParser,
        searchOptions,
        applySearchToMongoPipelineParser,
        navigationPropertyLookupContext,
        autoNavigationLookupsStageBuilderConfig,
        globalCustomAggregationPipelineEnrichers,
        rootCustomAggregationPipelineEnrichers,
        expandCustomAggregationPipelineEnrichers,
        includeKeyPredicates);
  }

  @Override
  public String toString() {
    return "DefaultUrlParserContext{"
        + "modes="
        + modes
        + ", edmMongoContextFacade="
        + edmMongoContextFacade
        + ", countFieldName='"
        + countFieldName
        + '\''
        + ", filterVisitorCommonContext="
        + filterVisitorCommonContext
        + ", orderByParserContext="
        + orderByParserContext
        + ", selectParserContext="
        + selectParserContext
        + ", expandParserContext="
        + expandParserContext
        + ", searchParser="
        + searchParser
        + ", lookupSearchParser="
        + lookupSearchParser
        + ", searchOptions="
        + searchOptions
        + ", applySearchToMongoPipelineParser="
        + applySearchToMongoPipelineParser
        + ", navigationPropertyLookupContext="
        + navigationPropertyLookupContext
        + ", autoNavigationLookupsStageBuilderConfig="
        + autoNavigationLookupsStageBuilderConfig
        + ", globalCustomAggregationPipelineEnrichers="
        + globalCustomAggregationPipelineEnrichers
        + ", rootCustomAggregationPipelineEnrichers="
        + rootCustomAggregationPipelineEnrichers
        + ", expandCustomAggregationPipelineEnrichers="
        + expandCustomAggregationPipelineEnrichers
        + ", includeKeyPredicates="
        + includeKeyPredicates
        + '}';
  }

  /**
   * Creates a new Builder for DefaultUrlParserContext.
   *
   * @return a new builder instance
   */
  public static Builder builder() {
    return new Builder();
  }

  /** Builder for DefaultUrlParserContext. */
  public static class Builder {

    private final Set<UrlParserMode> modes = new LinkedHashSet<>();
    private EdmMongoContextFacade edmMongoContextFacade;
    private String countFieldName = DEFAULT_COUNT_FIELD_NAME;
    private MongoFilterVisitorCommonContext filterVisitorCommonContext;
    private OdataOrderByToMongoSortParserContext orderByParserContext;
    private OdataSelectToMongoProjectParserContext selectParserContext;
    private ExpandParserContext expandParserContext;
    private ODataSearchToMongoTextSearchParser<
            ODataSearchToMongoAtlasSearchOptions, ? extends SearchOperatorResult>
        searchParser;
    private ODataSearchToMongoAtlasSearchLookupParser lookupSearchParser;
    private ODataSearchToMongoAtlasSearchOptions searchOptions;
    private ApplySearchToMongoPipelineParser applySearchToMongoPipelineParser;
    private NavigationPropertyLookupContext navigationPropertyLookupContext;
    private AutoNavigationLookupsStageBuilderConfig autoNavigationLookupsStageBuilderConfig =
        DefaultAutoNavigationLookupsStageBuilderConfig.builder().build();
    private final Map<OlingoOperatorType, CustomAggregationPipelineEnrichers>
        globalCustomAggregationPipelineEnrichers = new LinkedHashMap<>();
    private final Map<OlingoOperatorType, CustomAggregationPipelineEnrichers>
        rootCustomAggregationPipelineEnrichers = new LinkedHashMap<>();
    private final Map<OlingoOperatorType, CustomAggregationPipelineEnrichers>
        expandCustomAggregationPipelineEnrichers = new LinkedHashMap<>();
    private boolean includeKeyPredicates;

    /** Creates a new Builder instance. */
    public Builder() {}

    /**
     * Copies all properties from an existing DefaultUrlParserContext.
     *
     * @param defaultUrlParserContext the context to copy from
     * @return this builder
     */
    public Builder withDefaultUrlParserContext(DefaultUrlParserContext defaultUrlParserContext) {
      this.modes.clear();
      this.modes.addAll(defaultUrlParserContext.modes);
      this.edmMongoContextFacade = defaultUrlParserContext.edmMongoContextFacade;
      this.countFieldName = defaultUrlParserContext.countFieldName;
      this.filterVisitorCommonContext = defaultUrlParserContext.filterVisitorCommonContext;
      this.orderByParserContext = defaultUrlParserContext.orderByParserContext;
      this.selectParserContext = defaultUrlParserContext.selectParserContext;
      this.expandParserContext = defaultUrlParserContext.expandParserContext;
      this.searchParser = defaultUrlParserContext.searchParser;
      this.lookupSearchParser = defaultUrlParserContext.lookupSearchParser;
      this.searchOptions = defaultUrlParserContext.searchOptions;
      this.applySearchToMongoPipelineParser =
          defaultUrlParserContext.applySearchToMongoPipelineParser;
      this.navigationPropertyLookupContext =
          defaultUrlParserContext.navigationPropertyLookupContext;
      this.autoNavigationLookupsStageBuilderConfig =
          defaultUrlParserContext.autoNavigationLookupsStageBuilderConfig;
      this.globalCustomAggregationPipelineEnrichers.clear();
      this.globalCustomAggregationPipelineEnrichers.putAll(
          defaultUrlParserContext.globalCustomAggregationPipelineEnrichers);
      this.rootCustomAggregationPipelineEnrichers.clear();
      this.rootCustomAggregationPipelineEnrichers.putAll(
          defaultUrlParserContext.rootCustomAggregationPipelineEnrichers);
      this.expandCustomAggregationPipelineEnrichers.clear();
      this.expandCustomAggregationPipelineEnrichers.putAll(
          defaultUrlParserContext.expandCustomAggregationPipelineEnrichers);
      this.includeKeyPredicates = defaultUrlParserContext.includeKeyPredicates;
      return this;
    }

    /**
     * Adds one or more execution modes to this context in the order provided.
     *
     * @param modes the modes to add
     * @return this builder
     * @throws IllegalArgumentException if any provided mode is null
     */
    public Builder addMode(UrlParserMode... modes) {
      if (modes != null) {
        for (UrlParserMode mode : modes) {
          if (mode == null) {
            throw new IllegalArgumentException("UrlParserMode cannot be null");
          }
          this.modes.add(mode);
        }
      }
      return this;
    }

    /**
     * Replaces the execution modes with the provided collection of modes.
     *
     * @param modes the collection of modes to set
     * @return this builder
     * @throws IllegalArgumentException if the collection contains a null element
     */
    public Builder withModes(Collection<UrlParserMode> modes) {
      this.modes.clear();
      if (modes != null) {
        for (UrlParserMode mode : modes) {
          if (mode == null) {
            throw new IllegalArgumentException("UrlParserMode cannot be null");
          }
          this.modes.add(mode);
        }
      }
      return this;
    }

    /**
     * Sets the EDM-to-MongoDB context facade.
     *
     * @param edmMongoContextFacade the EDM MongoDB context facade
     * @return this builder
     */
    public Builder withEdmMongoContextFacade(EdmMongoContextFacade edmMongoContextFacade) {
      this.edmMongoContextFacade = edmMongoContextFacade;
      return this;
    }

    /**
     * Sets the field name used in the MongoDB $count stage.
     *
     * @param countFieldName the count field name
     * @return this builder
     */
    public Builder withCountFieldName(String countFieldName) {
      this.countFieldName = countFieldName;
      return this;
    }

    /**
     * Sets the common context for the $filter visitor.
     *
     * @param filterVisitorCommonContext the filter visitor common context
     * @return this builder
     */
    public Builder withFilterVisitorCommonContext(
        MongoFilterVisitorCommonContext filterVisitorCommonContext) {
      this.filterVisitorCommonContext = filterVisitorCommonContext;
      return this;
    }

    /**
     * Sets the context for the $orderby parser.
     *
     * @param orderByParserContext the orderby parser context
     * @return this builder
     */
    public Builder withOrderByParserContext(
        OdataOrderByToMongoSortParserContext orderByParserContext) {
      this.orderByParserContext = orderByParserContext;
      return this;
    }

    /**
     * Sets the context for the $select parser.
     *
     * @param selectParserContext the select parser context
     * @return this builder
     */
    public Builder withSelectParserContext(
        OdataSelectToMongoProjectParserContext selectParserContext) {
      this.selectParserContext = selectParserContext;
      return this;
    }

    /**
     * Sets the context for the $expand parser.
     *
     * @param expandParserContext the expand parser context
     * @return this builder
     */
    public Builder withExpandParserContext(ExpandParserContext expandParserContext) {
      this.expandParserContext = expandParserContext;
      return this;
    }

    /**
     * Sets the primary text search parser.
     *
     * @param searchParser the search parser
     * @return this builder
     */
    public Builder withSearchParser(
        ODataSearchToMongoTextSearchParser<
                ODataSearchToMongoAtlasSearchOptions, ? extends SearchOperatorResult>
            searchParser) {
      this.searchParser = searchParser;
      return this;
    }

    /**
     * Sets the Atlas Search lookup parser used when $search runs after earlier pipeline stages.
     *
     * @param lookupSearchParser the lookup search parser
     * @return this builder
     */
    public Builder withLookupSearchParser(
        ODataSearchToMongoAtlasSearchLookupParser lookupSearchParser) {
      this.lookupSearchParser = lookupSearchParser;
      return this;
    }

    /**
     * Sets the Atlas Search options passed to search parsers.
     *
     * @param searchOptions the Atlas Search options
     * @return this builder
     */
    public Builder withSearchOptions(ODataSearchToMongoAtlasSearchOptions searchOptions) {
      this.searchOptions = searchOptions;
      return this;
    }

    /**
     * Sets the delegate search parser for search(...) transformations inside $apply.
     *
     * @param applySearchToMongoPipelineParser the apply search delegate parser
     * @return this builder
     */
    public Builder withApplySearchToMongoPipelineParser(
        ApplySearchToMongoPipelineParser applySearchToMongoPipelineParser) {
      this.applySearchToMongoPipelineParser = applySearchToMongoPipelineParser;
      return this;
    }

    /**
     * Sets the navigation property lookup context.
     *
     * @param navigationPropertyLookupContext the navigation property lookup context
     * @return this builder
     */
    public Builder withNavigationPropertyLookupContext(
        NavigationPropertyLookupContext navigationPropertyLookupContext) {
      this.navigationPropertyLookupContext = navigationPropertyLookupContext;
      return this;
    }

    /**
     * Sets the configuration controlling automatic navigation property lookup stage building.
     *
     * @param autoNavigationLookupsStageBuilderConfig the auto navigation lookups stage builder
     *     configuration
     * @return this builder
     */
    public Builder withAutoNavigationLookupsStageBuilderConfig(
        AutoNavigationLookupsStageBuilderConfig autoNavigationLookupsStageBuilderConfig) {
      this.autoNavigationLookupsStageBuilderConfig = autoNavigationLookupsStageBuilderConfig;
      return this;
    }

    /**
     * Replaces the global custom aggregation pipeline enrichers map.
     *
     * @param enrichers the map of operator types to enrichers (may be null to clear)
     * @return this builder
     * @throws IllegalArgumentException if the map contains a null key
     */
    public Builder withGlobalCustomAggregationPipelineEnrichers(
        Map<OlingoOperatorType, CustomAggregationPipelineEnrichers> enrichers) {
      Map<OlingoOperatorType, CustomAggregationPipelineEnrichers> validated =
          CustomAggregationPipelineEnrichers.copyMap(enrichers);
      this.globalCustomAggregationPipelineEnrichers.clear();
      this.globalCustomAggregationPipelineEnrichers.putAll(validated);
      return this;
    }

    /**
     * Replaces the root custom aggregation pipeline enrichers map.
     *
     * @param enrichers the map of operator types to enrichers (may be null to clear)
     * @return this builder
     * @throws IllegalArgumentException if the map contains a null key
     */
    public Builder withRootCustomAggregationPipelineEnrichers(
        Map<OlingoOperatorType, CustomAggregationPipelineEnrichers> enrichers) {
      Map<OlingoOperatorType, CustomAggregationPipelineEnrichers> validated =
          CustomAggregationPipelineEnrichers.copyMap(enrichers);
      this.rootCustomAggregationPipelineEnrichers.clear();
      this.rootCustomAggregationPipelineEnrichers.putAll(validated);
      return this;
    }

    /**
     * Replaces the expand custom aggregation pipeline enrichers map.
     *
     * @param enrichers the map of operator types to enrichers (may be null to clear)
     * @return this builder
     * @throws IllegalArgumentException if the map contains a null key
     */
    public Builder withExpandCustomAggregationPipelineEnrichers(
        Map<OlingoOperatorType, CustomAggregationPipelineEnrichers> enrichers) {
      Map<OlingoOperatorType, CustomAggregationPipelineEnrichers> validated =
          CustomAggregationPipelineEnrichers.copyMap(enrichers);
      this.expandCustomAggregationPipelineEnrichers.clear();
      this.expandCustomAggregationPipelineEnrichers.putAll(validated);
      return this;
    }

    /**
     * Registers a global custom aggregation pipeline enricher to execute after the specified
     * operator type.
     *
     * @param type the target operator type
     * @param enricher the custom enricher
     * @return this builder
     * @throws IllegalArgumentException if type or enricher is null
     */
    public Builder addGlobalCustomAggregationPipelineEnricher(
        OlingoOperatorType type, CustomAggregationPipelineEnricher enricher) {
      return addGlobalCustomAggregationPipelineEnricher(
          type, CustomAggregationPipelineEnricherPosition.AFTER, enricher);
    }

    /**
     * Registers a global custom aggregation pipeline enricher at the specified position for the
     * target operator type.
     *
     * @param type the target operator type
     * @param position the execution position relative to the operator
     * @param enricher the custom enricher
     * @return this builder
     * @throws IllegalArgumentException if type, position, or enricher is null
     */
    public Builder addGlobalCustomAggregationPipelineEnricher(
        OlingoOperatorType type,
        CustomAggregationPipelineEnricherPosition position,
        CustomAggregationPipelineEnricher enricher) {
      addEnricher(this.globalCustomAggregationPipelineEnrichers, type, position, enricher);
      return this;
    }

    /**
     * Registers a global custom aggregation pipeline enricher to execute before the specified
     * operator type.
     *
     * @param type the target operator type
     * @param enricher the custom enricher
     * @return this builder
     * @throws IllegalArgumentException if type or enricher is null
     */
    public Builder addGlobalCustomAggregationPipelineEnricherBefore(
        OlingoOperatorType type, CustomAggregationPipelineEnricher enricher) {
      return addGlobalCustomAggregationPipelineEnricher(
          type, CustomAggregationPipelineEnricherPosition.BEFORE, enricher);
    }

    /**
     * Registers a global custom aggregation pipeline enricher to execute after the specified
     * operator type.
     *
     * @param type the target operator type
     * @param enricher the custom enricher
     * @return this builder
     * @throws IllegalArgumentException if type or enricher is null
     */
    public Builder addGlobalCustomAggregationPipelineEnricherAfter(
        OlingoOperatorType type, CustomAggregationPipelineEnricher enricher) {
      return addGlobalCustomAggregationPipelineEnricher(
          type, CustomAggregationPipelineEnricherPosition.AFTER, enricher);
    }

    /**
     * Registers a root-scoped custom aggregation pipeline enricher to execute after the specified
     * operator type.
     *
     * @param type the target operator type
     * @param enricher the custom enricher
     * @return this builder
     * @throws IllegalArgumentException if type or enricher is null
     */
    public Builder addRootCustomAggregationPipelineEnricher(
        OlingoOperatorType type, CustomAggregationPipelineEnricher enricher) {
      return addRootCustomAggregationPipelineEnricher(
          type, CustomAggregationPipelineEnricherPosition.AFTER, enricher);
    }

    /**
     * Registers a root-scoped custom aggregation pipeline enricher at the specified position for
     * the target operator type.
     *
     * @param type the target operator type
     * @param position the execution position relative to the operator
     * @param enricher the custom enricher
     * @return this builder
     * @throws IllegalArgumentException if type, position, or enricher is null
     */
    public Builder addRootCustomAggregationPipelineEnricher(
        OlingoOperatorType type,
        CustomAggregationPipelineEnricherPosition position,
        CustomAggregationPipelineEnricher enricher) {
      addEnricher(this.rootCustomAggregationPipelineEnrichers, type, position, enricher);
      return this;
    }

    /**
     * Registers a root-scoped custom aggregation pipeline enricher to execute before the specified
     * operator type.
     *
     * @param type the target operator type
     * @param enricher the custom enricher
     * @return this builder
     * @throws IllegalArgumentException if type or enricher is null
     */
    public Builder addRootCustomAggregationPipelineEnricherBefore(
        OlingoOperatorType type, CustomAggregationPipelineEnricher enricher) {
      return addRootCustomAggregationPipelineEnricher(
          type, CustomAggregationPipelineEnricherPosition.BEFORE, enricher);
    }

    /**
     * Registers a root-scoped custom aggregation pipeline enricher to execute after the specified
     * operator type.
     *
     * @param type the target operator type
     * @param enricher the custom enricher
     * @return this builder
     * @throws IllegalArgumentException if type or enricher is null
     */
    public Builder addRootCustomAggregationPipelineEnricherAfter(
        OlingoOperatorType type, CustomAggregationPipelineEnricher enricher) {
      return addRootCustomAggregationPipelineEnricher(
          type, CustomAggregationPipelineEnricherPosition.AFTER, enricher);
    }

    /**
     * Registers an expand-scoped custom aggregation pipeline enricher to execute after the
     * specified operator type.
     *
     * @param type the target operator type
     * @param enricher the custom enricher
     * @return this builder
     * @throws IllegalArgumentException if type or enricher is null
     */
    public Builder addExpandCustomAggregationPipelineEnricher(
        OlingoOperatorType type, CustomAggregationPipelineEnricher enricher) {
      return addExpandCustomAggregationPipelineEnricher(
          type, CustomAggregationPipelineEnricherPosition.AFTER, enricher);
    }

    /**
     * Registers an expand-scoped custom aggregation pipeline enricher at the specified position for
     * the target operator type.
     *
     * @param type the target operator type
     * @param position the execution position relative to the operator
     * @param enricher the custom enricher
     * @return this builder
     * @throws IllegalArgumentException if type, position, or enricher is null
     */
    public Builder addExpandCustomAggregationPipelineEnricher(
        OlingoOperatorType type,
        CustomAggregationPipelineEnricherPosition position,
        CustomAggregationPipelineEnricher enricher) {
      addEnricher(this.expandCustomAggregationPipelineEnrichers, type, position, enricher);
      return this;
    }

    /**
     * Registers an expand-scoped custom aggregation pipeline enricher to execute before the
     * specified operator type.
     *
     * @param type the target operator type
     * @param enricher the custom enricher
     * @return this builder
     * @throws IllegalArgumentException if type or enricher is null
     */
    public Builder addExpandCustomAggregationPipelineEnricherBefore(
        OlingoOperatorType type, CustomAggregationPipelineEnricher enricher) {
      return addExpandCustomAggregationPipelineEnricher(
          type, CustomAggregationPipelineEnricherPosition.BEFORE, enricher);
    }

    /**
     * Registers an expand-scoped custom aggregation pipeline enricher to execute after the
     * specified operator type.
     *
     * @param type the target operator type
     * @param enricher the custom enricher
     * @return this builder
     * @throws IllegalArgumentException if type or enricher is null
     */
    public Builder addExpandCustomAggregationPipelineEnricherAfter(
        OlingoOperatorType type, CustomAggregationPipelineEnricher enricher) {
      return addExpandCustomAggregationPipelineEnricher(
          type, CustomAggregationPipelineEnricherPosition.AFTER, enricher);
    }

    private static void addEnricher(
        Map<OlingoOperatorType, CustomAggregationPipelineEnrichers> target,
        OlingoOperatorType type,
        CustomAggregationPipelineEnricherPosition position,
        CustomAggregationPipelineEnricher enricher) {
      if (type == null) {
        throw new IllegalArgumentException("OlingoOperatorType cannot be null");
      }
      if (position == null) {
        throw new IllegalArgumentException(
            "CustomAggregationPipelineEnricherPosition cannot be null");
      }
      if (enricher == null) {
        throw new IllegalArgumentException("CustomAggregationPipelineEnricher cannot be null");
      }
      CustomAggregationPipelineEnrichers updated =
          CustomAggregationPipelineEnrichers.builder()
              .withCustomAggregationPipelineEnrichers(target.get(type))
              .add(position, enricher)
              .build();
      target.put(type, updated);
    }

    /**
     * Configures whether entity key predicates from the root UriResourceEntitySet should be
     * translated into a $match stage and included in the generated pipeline.
     *
     * @param includeKeyPredicates true to include key predicate $match stages, false otherwise
     * @return this builder
     */
    public Builder withIncludeKeyPredicates(boolean includeKeyPredicates) {
      this.includeKeyPredicates = includeKeyPredicates;
      return this;
    }

    /**
     * Builds a new DefaultUrlParserContext instance.
     *
     * @return the created DefaultUrlParserContext
     */
    public DefaultUrlParserContext build() {
      return new DefaultUrlParserContext(
          modes,
          edmMongoContextFacade,
          countFieldName,
          filterVisitorCommonContext,
          orderByParserContext,
          selectParserContext,
          expandParserContext,
          searchParser,
          lookupSearchParser,
          searchOptions,
          applySearchToMongoPipelineParser,
          navigationPropertyLookupContext,
          autoNavigationLookupsStageBuilderConfig,
          globalCustomAggregationPipelineEnrichers,
          rootCustomAggregationPipelineEnrichers,
          expandCustomAggregationPipelineEnrichers,
          includeKeyPredicates);
    }
  }
}
