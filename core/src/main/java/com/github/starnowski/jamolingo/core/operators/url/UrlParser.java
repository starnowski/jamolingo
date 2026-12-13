package com.github.starnowski.jamolingo.core.operators.url;

import static com.github.starnowski.jamolingo.core.utils.Constants.ODATA_PATH_SEPARATOR_CHARACTER;

import com.github.starnowski.jamolingo.core.api.EdmMongoContextFacade;
import com.github.starnowski.jamolingo.core.context.DefaultEdmMongoContextFacade;
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult;
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType;
import com.github.starnowski.jamolingo.core.operators.UsedNavigationProperty;
import com.github.starnowski.jamolingo.core.operators.apply.ApplyOperatorResult;
import com.github.starnowski.jamolingo.core.operators.apply.ApplySearchToMongoPipelineParser;
import com.github.starnowski.jamolingo.core.operators.apply.ODataApplyToMongoAggregationPipelineParser;
import com.github.starnowski.jamolingo.core.operators.apply.ODataApplyToMongoAtlasSearchPipelineParser;
import com.github.starnowski.jamolingo.core.operators.count.CountOperatorResult;
import com.github.starnowski.jamolingo.core.operators.count.OdataCountToMongoCountParser;
import com.github.starnowski.jamolingo.core.operators.expand.ExpandElement;
import com.github.starnowski.jamolingo.core.operators.expand.ExpandOperatorResult;
import com.github.starnowski.jamolingo.core.operators.expand.ExpandParserContext;
import com.github.starnowski.jamolingo.core.operators.expand.ODataExpandToMongoAggregationPipelineParser;
import com.github.starnowski.jamolingo.core.operators.filter.DefaultMongoFilterVisitorCommonContext;
import com.github.starnowski.jamolingo.core.operators.filter.FilterOperatorResult;
import com.github.starnowski.jamolingo.core.operators.filter.MongoFilterVisitorCommonContext;
import com.github.starnowski.jamolingo.core.operators.filter.ODataFilterToMongoMatchParser;
import com.github.starnowski.jamolingo.core.operators.orderby.DefaultOdataOrderByToMongoSortParserContext;
import com.github.starnowski.jamolingo.core.operators.orderby.OdataOrderByToMongoSortParser;
import com.github.starnowski.jamolingo.core.operators.orderby.OdataOrderByToMongoSortParserContext;
import com.github.starnowski.jamolingo.core.operators.orderby.OrderByOperatorResult;
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchLookupParser;
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchOptions;
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchParser;
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoTextSearchParser;
import com.github.starnowski.jamolingo.core.operators.search.SearchOperatorResult;
import com.github.starnowski.jamolingo.core.operators.select.DefaultOdataSelectToMongoProjectParserContext;
import com.github.starnowski.jamolingo.core.operators.select.OdataSelectToMongoProjectParser;
import com.github.starnowski.jamolingo.core.operators.select.OdataSelectToMongoProjectParserContext;
import com.github.starnowski.jamolingo.core.operators.select.SelectOperatorResult;
import com.github.starnowski.jamolingo.core.operators.skip.OdataSkipToMongoSkipParser;
import com.github.starnowski.jamolingo.core.operators.skip.SkipOperatorResult;
import com.github.starnowski.jamolingo.core.operators.top.OdataTopToMongoLimitParser;
import com.github.starnowski.jamolingo.core.operators.top.TopOperatorResult;
import com.github.starnowski.jamolingo.core.utils.DefaultNavigationPropertyLookupContext;
import com.github.starnowski.jamolingo.core.utils.NavigationPropertyLookupContext;
import com.github.starnowski.jamolingo.core.utils.UsedNavigationPropertyLookupStagesBuilder;
import com.github.starnowski.jamolingo.core.utils.UsedNavigationPropertyUnsetStagesBuilder;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.olingo.server.api.ODataApplicationException;
import org.apache.olingo.server.api.uri.UriInfo;
import org.apache.olingo.server.api.uri.queryoption.ApplyOption;
import org.apache.olingo.server.api.uri.queryoption.CountOption;
import org.apache.olingo.server.api.uri.queryoption.ExpandOption;
import org.apache.olingo.server.api.uri.queryoption.OrderByOption;
import org.apache.olingo.server.api.uri.queryoption.SearchOption;
import org.apache.olingo.server.api.uri.queryoption.SelectItem;
import org.apache.olingo.server.api.uri.queryoption.SelectOption;
import org.apache.olingo.server.api.uri.queryoption.SystemQueryOptionKind;
import org.apache.olingo.server.api.uri.queryoption.expression.ExpressionVisitException;
import org.bson.Document;
import org.bson.conversions.Bson;

/**
 * Default parser that processes supported OData system query parameters from a {@link UriInfo} in
 * the logical evaluation order defined by the OData v4.01 Protocol and OData Extension for Data
 * Aggregation v4.0: $apply (including compute), $search, $filter, $count, $orderby, $skip, $top,
 * $expand, and $select. Note: the $format query parameter is not supported yet and is currently
 * ignored.
 */
public class UrlParser {

  private static final CountOption ENABLED_COUNT_OPTION =
      new CountOption() {
        @Override
        public boolean getValue() {
          return true;
        }

        @Override
        public SystemQueryOptionKind getKind() {
          return SystemQueryOptionKind.COUNT;
        }

        @Override
        public String getName() {
          return SystemQueryOptionKind.COUNT.toString();
        }

        @Override
        public String getText() {
          return "true";
        }
      };

  private final ODataFilterToMongoMatchParser filterParser;
  private final OdataCountToMongoCountParser countParser;
  private final OdataOrderByToMongoSortParser orderByParser;
  private final OdataSkipToMongoSkipParser skipParser;
  private final OdataTopToMongoLimitParser topParser;
  private final ODataExpandToMongoAggregationPipelineParser expandParser;
  private final OdataSelectToMongoProjectParser selectParser;
  private final UsedNavigationPropertyLookupStagesBuilder navigationLookupStagesBuilder;
  private final UsedNavigationPropertyUnsetStagesBuilder navigationUnsetStagesBuilder;

  /** Constructs a new UrlParser with default delegate operator parsers. */
  public UrlParser() {
    this(null, null, null, null, null, null, null);
  }

  /**
   * Constructs a new UrlParser with custom delegate operator parsers. Any null parser argument
   * falls back to its default implementation.
   *
   * @param filterParser the $filter parser
   * @param countParser the $count parser
   * @param orderByParser the $orderby parser
   * @param skipParser the $skip parser
   * @param topParser the $top parser
   * @param expandParser the $expand parser
   * @param selectParser the $select parser
   */
  public UrlParser(
      ODataFilterToMongoMatchParser filterParser,
      OdataCountToMongoCountParser countParser,
      OdataOrderByToMongoSortParser orderByParser,
      OdataSkipToMongoSkipParser skipParser,
      OdataTopToMongoLimitParser topParser,
      ODataExpandToMongoAggregationPipelineParser expandParser,
      OdataSelectToMongoProjectParser selectParser) {
    this.filterParser = filterParser != null ? filterParser : new ODataFilterToMongoMatchParser();
    this.countParser = countParser != null ? countParser : new OdataCountToMongoCountParser();
    this.orderByParser =
        orderByParser != null ? orderByParser : new OdataOrderByToMongoSortParser();
    this.skipParser = skipParser != null ? skipParser : new OdataSkipToMongoSkipParser();
    this.topParser = topParser != null ? topParser : new OdataTopToMongoLimitParser();
    this.expandParser =
        expandParser != null ? expandParser : new ODataExpandToMongoAggregationPipelineParser();
    this.selectParser = selectParser != null ? selectParser : new OdataSelectToMongoProjectParser();
    this.navigationLookupStagesBuilder = new UsedNavigationPropertyLookupStagesBuilder();
    this.navigationUnsetStagesBuilder = new UsedNavigationPropertyUnsetStagesBuilder();
  }

  /**
   * Parses the given {@link UriInfo} using default context in {@link UrlParserMode#LIST} mode.
   *
   * @param uriInfo the parsed OData URI information
   * @return the UrlResult for LIST mode
   * @throws ODataApplicationException if an error occurs during OData operator parsing
   * @throws ExpressionVisitException if an error occurs while visiting an OData expression
   */
  public UrlResult parse(UriInfo uriInfo)
      throws ODataApplicationException, ExpressionVisitException {
    return parse(uriInfo, UrlParserMode.LIST);
  }

  /**
   * Parses the given {@link UriInfo} using default context in the specified {@link UrlParserMode}.
   *
   * @param uriInfo the parsed OData URI information
   * @param mode the execution mode
   * @return the UrlResult for the specified mode
   * @throws ODataApplicationException if an error occurs during OData operator parsing
   * @throws ExpressionVisitException if an error occurs while visiting an OData expression
   * @throws IllegalArgumentException if uriInfo or mode is null
   */
  public UrlResult parse(UriInfo uriInfo, UrlParserMode mode)
      throws ODataApplicationException, ExpressionVisitException {
    if (mode == null) {
      throw new IllegalArgumentException("UrlParserMode cannot be null");
    }
    return parse(uriInfo, DefaultUrlParserContext.builder().addMode(mode).build()).get(0);
  }

  /**
   * Parses the given {@link UriInfo} using the provided {@link UrlParserContext}, returning one
   * {@link UrlResult} per mode configured in {@link UrlParserContext#getModes()} in mode order.
   *
   * @param uriInfo the parsed OData URI information
   * @param context the parser context (defaults to {@link DefaultUrlParserContext} in LIST mode if
   *     null)
   * @return unmodifiable list of UrlResult instances matching the requested modes
   * @throws ODataApplicationException if an error occurs during OData operator parsing
   * @throws ExpressionVisitException if an error occurs while visiting an OData expression
   * @throws IllegalArgumentException if uriInfo is null or search configuration is invalid
   */
  public List<UrlResult> parse(UriInfo uriInfo, UrlParserContext context)
      throws ODataApplicationException, ExpressionVisitException {
    if (uriInfo == null) {
      throw new IllegalArgumentException("UriInfo cannot be null");
    }

    UrlParserContext effectiveContext =
        context != null ? context : DefaultUrlParserContext.builder().build();
    Set<UrlParserMode> modes = effectiveContext.getModes();
    if (modes == null || modes.isEmpty()) {
      modes = Collections.singleton(UrlParserMode.LIST);
    }

    EdmMongoContextFacade edmMongoContextFacade =
        effectiveContext.getEdmMongoContextFacade() != null
            ? effectiveContext.getEdmMongoContextFacade()
            : DefaultEdmMongoContextFacade.builder().build();

    AutoNavigationLookupsStageBuilderConfig effectiveAutoNavConfig =
        effectiveContext.getAutoNavigationLookupsStageBuilderConfig() != null
            ? effectiveContext.getAutoNavigationLookupsStageBuilderConfig()
            : DefaultAutoNavigationLookupsStageBuilderConfig.builder().build();

    NavigationPropertyLookupContext effectiveNavLookupContext =
        effectiveContext.getNavigationPropertyLookupContext() != null
            ? effectiveContext.getNavigationPropertyLookupContext()
            : DefaultNavigationPropertyLookupContext.builder()
                .withRootEdmMongoContextFacade(edmMongoContextFacade)
                .build();

    boolean needsList =
        modes.contains(UrlParserMode.LIST) || modes.contains(UrlParserMode.LIST_COUNT);
    boolean needsCount =
        modes.contains(UrlParserMode.COUNT) || modes.contains(UrlParserMode.LIST_COUNT);

    Set<String> lookedUpNavEdmPaths = new LinkedHashSet<>();
    Map<String, UsedNavigationProperty> temporaryLookedUpNavProps = new LinkedHashMap<>();

    List<OlingoOperatorResult> preCountResults =
        parsePreCountOperators(
            uriInfo,
            effectiveContext,
            edmMongoContextFacade,
            effectiveAutoNavConfig,
            effectiveNavLookupContext,
            lookedUpNavEdmPaths,
            temporaryLookedUpNavProps);

    CountOperatorResult countResult =
        needsCount ? parseCountOperator(uriInfo, effectiveContext) : null;

    List<OlingoOperatorResult> postCountListResults =
        needsList
            ? parsePostCountListOperators(
                uriInfo,
                effectiveContext,
                edmMongoContextFacade,
                effectiveAutoNavConfig,
                effectiveNavLookupContext,
                lookedUpNavEdmPaths,
                temporaryLookedUpNavProps)
            : Collections.emptyList();

    List<UrlResult> results = new ArrayList<>(modes.size());
    for (UrlParserMode mode : modes) {
      if (mode == null) {
        throw new IllegalArgumentException("UrlParserMode cannot be null");
      }
      switch (mode) {
        case LIST:
          results.add(buildListResult(preCountResults, postCountListResults));
          break;
        case COUNT:
          results.add(buildCountResult(preCountResults, countResult));
          break;
        case LIST_COUNT:
          results.add(buildListCountResult(preCountResults, countResult, postCountListResults));
          break;
        default:
          throw new IllegalArgumentException("Unsupported UrlParserMode: " + mode);
      }
    }

    return Collections.unmodifiableList(results);
  }

  private List<OlingoOperatorResult> parsePreCountOperators(
      UriInfo uriInfo,
      UrlParserContext context,
      EdmMongoContextFacade edmMongoContextFacade,
      AutoNavigationLookupsStageBuilderConfig autoNavConfig,
      NavigationPropertyLookupContext navLookupContext,
      Set<String> lookedUpNavEdmPaths,
      Map<String, UsedNavigationProperty> temporaryLookedUpNavProps)
      throws ODataApplicationException, ExpressionVisitException {
    List<OlingoOperatorResult> results = new ArrayList<>();

    // 1. $apply (including compute(...))
    ApplyOption applyOption = uriInfo.getApplyOption();
    if (applyOption != null
        && applyOption.getApplyItems() != null
        && !applyOption.getApplyItems().isEmpty()) {
      ApplySearchToMongoPipelineParser applySearchParser = resolveApplySearchParser(context);
      ODataApplyToMongoAggregationPipelineParser applyParser =
          new ODataApplyToMongoAggregationPipelineParser(applySearchParser, expandParser);
      ApplyOperatorResult applyResult = applyParser.parse(applyOption, edmMongoContextFacade);
      if (hasStages(applyResult)) {
        if (autoNavConfig.isApply()) {
          addNavigationLookupsIfNeeded(
              results,
              applyResult.getUsedNavigationProperties(),
              navLookupContext,
              lookedUpNavEdmPaths,
              temporaryLookedUpNavProps);
        }
        results.add(applyResult);
      }
    }

    // 2. $search (must be first stage if no earlier stages; otherwise uses Atlas lookup parser)
    SearchOption searchOption = uriInfo.getSearchOption();
    if (searchOption != null) {
      boolean hasEarlierStages = hasAnyStages(results);
      SearchOperatorResult searchResult =
          parseSearchOperator(searchOption, context, hasEarlierStages);
      if (hasStages(searchResult)) {
        results.add(searchResult);
      }
    }

    // 3. $filter
    if (uriInfo.getFilterOption() != null) {
      MongoFilterVisitorCommonContext filterContext =
          context.getFilterVisitorCommonContext() != null
              ? context.getFilterVisitorCommonContext()
              : DefaultMongoFilterVisitorCommonContext.builder().build();
      FilterOperatorResult filterResult =
          filterParser.parse(uriInfo.getFilterOption(), edmMongoContextFacade, filterContext);
      if (hasStages(filterResult)) {
        if (autoNavConfig.isFilter()) {
          addNavigationLookupsIfNeeded(
              results,
              filterResult.getUsedNavigationProperties(),
              navLookupContext,
              lookedUpNavEdmPaths,
              temporaryLookedUpNavProps);
        }
        results.add(filterResult);
      }
    }

    return results;
  }

  private ApplySearchToMongoPipelineParser resolveApplySearchParser(UrlParserContext context) {
    if (context.getApplySearchToMongoPipelineParser() != null) {
      return context.getApplySearchToMongoPipelineParser();
    }
    ODataSearchToMongoAtlasSearchParser atlasSearchParser =
        context.getSearchParser() instanceof ODataSearchToMongoAtlasSearchParser
            ? (ODataSearchToMongoAtlasSearchParser) context.getSearchParser()
            : null;
    ODataSearchToMongoAtlasSearchLookupParser lookupSearchParser = context.getLookupSearchParser();
    if (atlasSearchParser != null || lookupSearchParser != null) {
      return new ODataApplyToMongoAtlasSearchPipelineParser(
          atlasSearchParser, lookupSearchParser, context.getSearchOptions());
    }
    return null;
  }

  private SearchOperatorResult parseSearchOperator(
      SearchOption searchOption, UrlParserContext context, boolean hasEarlierStages) {
    ODataSearchToMongoTextSearchParser<
            ODataSearchToMongoAtlasSearchOptions, ? extends SearchOperatorResult>
        parserToUse;
    if (!hasEarlierStages) {
      parserToUse = context.getSearchParser();
      if (parserToUse == null) {
        throw new IllegalArgumentException(
            "Search parser must be configured in UrlParserContext when $search is present.");
      }
    } else {
      if (context.getLookupSearchParser() != null) {
        parserToUse = context.getLookupSearchParser();
      } else if (context.getSearchParser() instanceof ODataSearchToMongoAtlasSearchLookupParser) {
        parserToUse = context.getSearchParser();
      } else {
        throw new IllegalArgumentException(
            "Atlas $search cannot run after earlier stages without configuring a"
                + " lookupSearchParser (ODataSearchToMongoAtlasSearchLookupParser) in"
                + " UrlParserContext.");
      }
    }

    ODataSearchToMongoAtlasSearchOptions options = context.getSearchOptions();
    return options != null
        ? parserToUse.parse(searchOption, options)
        : parserToUse.parse(searchOption);
  }

  private CountOperatorResult parseCountOperator(UriInfo uriInfo, UrlParserContext context) {
    CountOption effectiveCountOption =
        uriInfo.getCountOption() != null ? uriInfo.getCountOption() : ENABLED_COUNT_OPTION;
    String countFieldName =
        context.getCountFieldName() != null && !context.getCountFieldName().isEmpty()
            ? context.getCountFieldName()
            : UrlParserContext.DEFAULT_COUNT_FIELD_NAME;
    return countParser.parse(effectiveCountOption, countFieldName);
  }

  private List<OlingoOperatorResult> parsePostCountListOperators(
      UriInfo uriInfo,
      UrlParserContext context,
      EdmMongoContextFacade edmMongoContextFacade,
      AutoNavigationLookupsStageBuilderConfig autoNavConfig,
      NavigationPropertyLookupContext navLookupContext,
      Set<String> lookedUpNavEdmPaths,
      Map<String, UsedNavigationProperty> temporaryLookedUpNavProps)
      throws ODataApplicationException, ExpressionVisitException {
    List<OlingoOperatorResult> results = new ArrayList<>();

    // 5. $orderby
    OrderByOption orderByOption = uriInfo.getOrderByOption();
    OdataOrderByToMongoSortParserContext orderByContext = context.getOrderByParserContext();
    boolean hasPrependedSort =
        orderByContext != null
            && orderByContext.getPrependedSortProperties() != null
            && !orderByContext.getPrependedSortProperties().isEmpty();
    if (orderByOption != null || hasPrependedSort) {
      OdataOrderByToMongoSortParserContext effectiveOrderByContext =
          orderByContext != null
              ? orderByContext
              : DefaultOdataOrderByToMongoSortParserContext.builder().build();
      OrderByOperatorResult orderByResult =
          orderByParser.parse(orderByOption, edmMongoContextFacade, effectiveOrderByContext);
      if (hasStages(orderByResult)) {
        if (autoNavConfig.isOrder()) {
          addNavigationLookupsIfNeeded(
              results,
              orderByResult.getUsedNavigationProperties(),
              navLookupContext,
              lookedUpNavEdmPaths,
              temporaryLookedUpNavProps);
        }
        results.add(orderByResult);
      }
    }

    // 6. $skip
    if (uriInfo.getSkipOption() != null) {
      SkipOperatorResult skipResult = skipParser.parse(uriInfo.getSkipOption());
      if (hasStages(skipResult)) {
        results.add(skipResult);
      }
    }

    // 7. $top
    if (uriInfo.getTopOption() != null) {
      TopOperatorResult topResult = topParser.parse(uriInfo.getTopOption());
      if (hasStages(topResult)) {
        results.add(topResult);
      }
    }

    // 8. $expand
    Set<String> expandedRootMongoPaths = new LinkedHashSet<>();
    Set<String> expandedEdmPaths = new LinkedHashSet<>();
    ExpandOption expandOption = uriInfo.getExpandOption();
    if (expandOption != null
        && expandOption.getExpandItems() != null
        && !expandOption.getExpandItems().isEmpty()) {
      ExpandParserContext expandContext =
          context.getExpandParserContext() != null
              ? context.getExpandParserContext()
              : ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                  .withRootEdmMongoContextFacade(edmMongoContextFacade)
                  .build();
      ExpandOperatorResult expandResult = expandParser.parse(expandOption, expandContext);
      if (hasStages(expandResult)) {
        results.add(expandResult);
      }
      if (expandResult.getExpandElements() != null) {
        for (Map.Entry<String, ExpandElement> entry : expandResult.getExpandElements().entrySet()) {
          ExpandElement element = entry.getValue();
          if (element != null
              && element.getMongoPath() != null
              && !element.getMongoPath().isEmpty()) {
            expandedRootMongoPaths.add(element.getMongoPath());
          } else if (entry.getKey() != null && !entry.getKey().isEmpty()) {
            expandedRootMongoPaths.add(entry.getKey());
          }
          if (element != null && element.getEdmPath() != null && !element.getEdmPath().isEmpty()) {
            expandedEdmPaths.add(normalizeEdmPath(element.getEdmPath()));
          } else if (entry.getKey() != null && !entry.getKey().isEmpty()) {
            expandedEdmPaths.add(normalizeEdmPath(entry.getKey()));
          }
        }
        lookedUpNavEdmPaths.addAll(expandedEdmPaths);
      }
    }

    // 9. $select (only invoked when SelectOption is explicitly present)
    SelectOption selectOption = uriInfo.getSelectOption();
    SelectOperatorResult selectResult = null;
    Set<String> selectedNavEdmPaths = new LinkedHashSet<>();
    if (selectOption != null) {
      OdataSelectToMongoProjectParserContext effectiveSelectContext =
          buildEffectiveSelectContext(
              selectOption, context.getSelectParserContext(), expandedRootMongoPaths);
      selectResult =
          selectParser.parse(selectOption, edmMongoContextFacade, effectiveSelectContext);
      if (selectResult.getUsedNavigationProperties() != null) {
        for (UsedNavigationProperty navProp : selectResult.getUsedNavigationProperties()) {
          String normalized = extractNormalizedEdmPath(navProp);
          if (normalized != null) {
            selectedNavEdmPaths.add(normalized);
          }
        }
      }
      if (hasStages(selectResult) && autoNavConfig.isSelect()) {
        addNavigationLookupsIfNeeded(
            results,
            selectResult.getUsedNavigationProperties(),
            navLookupContext,
            lookedUpNavEdmPaths,
            temporaryLookedUpNavProps);
      }
    }

    // Unset temporary looked-up navigation properties that were not requested via $expand/$select
    if (navLookupContext != null && !temporaryLookedUpNavProps.isEmpty()) {
      List<UsedNavigationProperty> propsToUnset = new ArrayList<>();
      for (Map.Entry<String, UsedNavigationProperty> entry : temporaryLookedUpNavProps.entrySet()) {
        String edmPath = entry.getKey();
        if (!isPathCoveredBySet(edmPath, expandedEdmPaths)
            && !isPathCoveredBySet(edmPath, selectedNavEdmPaths)) {
          propsToUnset.add(entry.getValue());
        }
      }
      if (!propsToUnset.isEmpty()) {
        List<Bson> unsetStages = navigationUnsetStagesBuilder.build(propsToUnset, navLookupContext);
        if (!unsetStages.isEmpty()) {
          results.add(
              DefaultUrlResult.builder()
                  // TODO Add new OlingoOperatorType like navigation_property_unset
                  .withOperatorType(OlingoOperatorType.URL_LIST)
                  .withStageObjects(unsetStages)
                  .build());
        }
      }
    }

    if (selectResult != null && hasStages(selectResult)) {
      results.add(selectResult);
    }

    // Note: $format is not supported yet and is currently ignored
    return results;
  }

  private OdataSelectToMongoProjectParserContext buildEffectiveSelectContext(
      SelectOption selectOption,
      OdataSelectToMongoProjectParserContext configuredContext,
      Set<String> expandedRootMongoPaths) {
    boolean hasStar =
        selectOption.getSelectItems() == null
            || selectOption.getSelectItems().isEmpty()
            || selectOption.getSelectItems().stream().anyMatch(SelectItem::isStar);

    if (hasStar || expandedRootMongoPaths.isEmpty()) {
      return configuredContext != null
          ? configuredContext
          : DefaultOdataSelectToMongoProjectParserContext.builder().build();
    }

    DefaultOdataSelectToMongoProjectParserContext.Builder builder =
        DefaultOdataSelectToMongoProjectParserContext.builder();
    if (configuredContext != null && configuredContext.getAdditionalFields() != null) {
      builder.appendAdditionalFields(configuredContext.getAdditionalFields());
    }
    builder.appendAdditionalFields(expandedRootMongoPaths);
    return builder.build();
  }

  private void addNavigationLookupsIfNeeded(
      List<OlingoOperatorResult> targetResults,
      List<UsedNavigationProperty> usedNavigationProperties,
      NavigationPropertyLookupContext navLookupContext,
      Set<String> lookedUpNavEdmPaths,
      Map<String, UsedNavigationProperty> temporaryLookedUpNavProps) {
    if (navLookupContext == null
        || usedNavigationProperties == null
        || usedNavigationProperties.isEmpty()) {
      return;
    }
    List<UsedNavigationProperty> newProps = new ArrayList<>();
    for (UsedNavigationProperty prop : usedNavigationProperties) {
      String normalizedEdmPath = extractNormalizedEdmPath(prop);
      if (normalizedEdmPath != null && lookedUpNavEdmPaths.add(normalizedEdmPath)) {
        newProps.add(prop);
        temporaryLookedUpNavProps.putIfAbsent(normalizedEdmPath, prop);
      }
    }
    if (!newProps.isEmpty()) {
      List<Bson> lookupStages = navigationLookupStagesBuilder.build(newProps, navLookupContext);
      if (!lookupStages.isEmpty()) {
        targetResults.add(
            DefaultUrlResult.builder()
                // TODO Add new OlingoOperatorType like navigation_property_lookup
                .withOperatorType(OlingoOperatorType.URL_LIST)
                .withStageObjects(lookupStages)
                .withUsedNavigationProperties(newProps)
                .build());
      }
    }
  }

  private UrlResult buildListResult(
      List<OlingoOperatorResult> preCountResults, List<OlingoOperatorResult> postCountListResults) {
    List<OlingoOperatorResult> nestedResults =
        new ArrayList<>(preCountResults.size() + postCountListResults.size());
    nestedResults.addAll(preCountResults);
    nestedResults.addAll(postCountListResults);

    List<Bson> stages = collectStages(nestedResults);
    AggregatedMetadata metadata = aggregateMetadata(nestedResults);

    return DefaultUrlResult.builder()
        .withOperatorType(OlingoOperatorType.URL_LIST)
        .withStageObjects(stages)
        .withUsedMongoDocumentProperties(metadata.usedProperties)
        .withWrittenMongoDocumentProperties(metadata.writtenProperties)
        .withAddedMongoDocumentProperties(metadata.addedProperties)
        .withRemovedMongoDocumentProperties(metadata.removedProperties)
        .withDocumentShapeRedefined(metadata.documentShapeRedefined)
        .withUsedNavigationProperties(metadata.usedNavigationProperties)
        .withNestedOperatorResults(nestedResults)
        .build();
  }

  private UrlResult buildCountResult(
      List<OlingoOperatorResult> preCountResults, CountOperatorResult countResult) {
    List<OlingoOperatorResult> nestedResults = new ArrayList<>(preCountResults.size() + 1);
    nestedResults.addAll(preCountResults);
    if (hasStages(countResult)) {
      nestedResults.add(countResult);
    }

    List<Bson> stages = collectStages(nestedResults);
    AggregatedMetadata metadata = aggregateMetadata(nestedResults);

    return DefaultUrlResult.builder()
        .withOperatorType(OlingoOperatorType.URL_COUNT)
        .withStageObjects(stages)
        .withUsedMongoDocumentProperties(metadata.usedProperties)
        .withWrittenMongoDocumentProperties(metadata.writtenProperties)
        .withAddedMongoDocumentProperties(metadata.addedProperties)
        .withRemovedMongoDocumentProperties(metadata.removedProperties)
        .withDocumentShapeRedefined(metadata.documentShapeRedefined)
        .withUsedNavigationProperties(metadata.usedNavigationProperties)
        .withNestedOperatorResults(nestedResults)
        .build();
  }

  private UrlResult buildListCountResult(
      List<OlingoOperatorResult> preCountResults,
      CountOperatorResult countResult,
      List<OlingoOperatorResult> postCountListResults) {
    List<OlingoOperatorResult> countBranchResults =
        hasStages(countResult) ? Collections.singletonList(countResult) : Collections.emptyList();
    List<OlingoOperatorResult> listBranchResults =
        Collections.unmodifiableList(new ArrayList<>(postCountListResults));

    List<Bson> countBranchStages = collectStages(countBranchResults);
    List<Bson> listBranchStages = collectStages(listBranchResults);

    Document facetDoc =
        new Document(UrlResult.FACET_COUNT_KEY, countBranchStages)
            .append(UrlResult.FACET_LIST_KEY, listBranchStages);
    Document facetStage = new Document("$facet", facetDoc);

    Map<String, List<OlingoOperatorResult>> facetOperatorResults = new LinkedHashMap<>();
    facetOperatorResults.put(UrlResult.FACET_COUNT_KEY, countBranchResults);
    facetOperatorResults.put(UrlResult.FACET_LIST_KEY, listBranchResults);

    List<OlingoOperatorResult> allBranchResults =
        new ArrayList<>(countBranchResults.size() + listBranchResults.size());
    allBranchResults.addAll(countBranchResults);
    allBranchResults.addAll(listBranchResults);
    AggregatedMetadata facetMetadata = aggregateMetadata(allBranchResults);

    DefaultUrlResult facetStageResult =
        DefaultUrlResult.builder()
            .withOperatorType(OlingoOperatorType.URL_LIST_COUNT)
            .withStageObjects(Collections.singletonList(facetStage))
            .withUsedMongoDocumentProperties(facetMetadata.usedProperties)
            .withWrittenMongoDocumentProperties(facetMetadata.writtenProperties)
            .withAddedMongoDocumentProperties(facetMetadata.addedProperties)
            .withRemovedMongoDocumentProperties(facetMetadata.removedProperties)
            .withDocumentShapeRedefined(true)
            .withUsedNavigationProperties(facetMetadata.usedNavigationProperties)
            .withFacetOperatorResults(facetOperatorResults)
            .build();

    List<OlingoOperatorResult> nestedResults = new ArrayList<>(preCountResults.size() + 1);
    nestedResults.addAll(preCountResults);
    nestedResults.add(facetStageResult);

    List<Bson> stages = new ArrayList<>(collectStages(preCountResults));
    stages.add(facetStage);

    List<OlingoOperatorResult> allMetadataSources =
        new ArrayList<>(preCountResults.size() + allBranchResults.size());
    allMetadataSources.addAll(preCountResults);
    allMetadataSources.addAll(allBranchResults);
    AggregatedMetadata totalMetadata = aggregateMetadata(allMetadataSources);

    return DefaultUrlResult.builder()
        .withOperatorType(OlingoOperatorType.URL_LIST_COUNT)
        .withStageObjects(stages)
        .withUsedMongoDocumentProperties(totalMetadata.usedProperties)
        .withWrittenMongoDocumentProperties(totalMetadata.writtenProperties)
        .withAddedMongoDocumentProperties(totalMetadata.addedProperties)
        .withRemovedMongoDocumentProperties(totalMetadata.removedProperties)
        .withDocumentShapeRedefined(true)
        .withUsedNavigationProperties(totalMetadata.usedNavigationProperties)
        .withNestedOperatorResults(nestedResults)
        .withFacetOperatorResults(facetOperatorResults)
        .build();
  }

  private static boolean hasStages(OlingoOperatorResult result) {
    return result != null
        && result.getStageObjects() != null
        && !result.getStageObjects().isEmpty();
  }

  private static boolean hasAnyStages(Collection<OlingoOperatorResult> results) {
    for (OlingoOperatorResult result : results) {
      if (hasStages(result)) {
        return true;
      }
    }
    return false;
  }

  private static List<Bson> collectStages(Collection<OlingoOperatorResult> results) {
    List<Bson> stages = new ArrayList<>();
    for (OlingoOperatorResult result : results) {
      if (hasStages(result)) {
        stages.addAll(result.getStageObjects());
      }
    }
    return stages;
  }

  private static String normalizeEdmPath(String path) {
    return path.replace(".", ODATA_PATH_SEPARATOR_CHARACTER);
  }

  private static String extractNormalizedEdmPath(UsedNavigationProperty prop) {
    if (prop == null) {
      return null;
    }
    if (prop.getEdmPath() != null && !prop.getEdmPath().isEmpty()) {
      return normalizeEdmPath(prop.getEdmPath());
    }
    if (prop.getMongoPath() != null && !prop.getMongoPath().isEmpty()) {
      return normalizeEdmPath(prop.getMongoPath());
    }
    return null;
  }

  private static boolean isPathCoveredBySet(String edmPath, Set<String> coveredPaths) {
    if (coveredPaths.isEmpty()) {
      return false;
    }
    if (coveredPaths.contains(edmPath)) {
      return true;
    }
    for (String covered : coveredPaths) {
      if (edmPath.startsWith(covered + ODATA_PATH_SEPARATOR_CHARACTER)
          || covered.startsWith(edmPath + ODATA_PATH_SEPARATOR_CHARACTER)) {
        return true;
      }
    }
    return false;
  }

  private static AggregatedMetadata aggregateMetadata(Collection<OlingoOperatorResult> results) {
    Set<String> usedProperties = new LinkedHashSet<>();
    Set<String> writtenProperties = new LinkedHashSet<>();
    Set<String> addedProperties = new LinkedHashSet<>();
    Set<String> removedProperties = new LinkedHashSet<>();
    Set<UsedNavigationProperty> usedNavigationProperties = new LinkedHashSet<>();
    boolean documentShapeRedefined = false;

    for (OlingoOperatorResult result : results) {
      if (result == null) {
        continue;
      }
      // TODO Check if this is correct strategy, specially with the $apply,
      // TODO Check tests case for removed and added properties, specially if custom handler are
      // going to be added
      if (result.getUsedMongoDocumentProperties() != null) {
        usedProperties.addAll(result.getUsedMongoDocumentProperties());
      }
      if (result.getWrittenMongoDocumentProperties() != null) {
        writtenProperties.addAll(result.getWrittenMongoDocumentProperties());
      }
      if (result.getAddedMongoDocumentProperties() != null) {
        addedProperties.addAll(result.getAddedMongoDocumentProperties());
      }
      if (result.getRemovedMongoDocumentProperties() != null) {
        removedProperties.addAll(result.getRemovedMongoDocumentProperties());
      }
      if (result.getUsedNavigationProperties() != null) {
        usedNavigationProperties.addAll(result.getUsedNavigationProperties());
      }
      documentShapeRedefined = documentShapeRedefined || result.isDocumentShapeRedefined();
    }

    return new AggregatedMetadata(
        new ArrayList<>(usedProperties),
        new ArrayList<>(writtenProperties),
        new ArrayList<>(addedProperties),
        new ArrayList<>(removedProperties),
        new ArrayList<>(usedNavigationProperties),
        documentShapeRedefined);
  }

  private static class AggregatedMetadata {
    private final List<String> usedProperties;
    private final List<String> writtenProperties;
    private final List<String> addedProperties;
    private final List<String> removedProperties;
    private final List<UsedNavigationProperty> usedNavigationProperties;
    private final boolean documentShapeRedefined;

    private AggregatedMetadata(
        List<String> usedProperties,
        List<String> writtenProperties,
        List<String> addedProperties,
        List<String> removedProperties,
        List<UsedNavigationProperty> usedNavigationProperties,
        boolean documentShapeRedefined) {
      this.usedProperties = usedProperties;
      this.writtenProperties = writtenProperties;
      this.addedProperties = addedProperties;
      this.removedProperties = removedProperties;
      this.usedNavigationProperties = usedNavigationProperties;
      this.documentShapeRedefined = documentShapeRedefined;
    }
  }
}
