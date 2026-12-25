package com.github.starnowski.jamolingo.core.operators.url;

import static com.github.starnowski.jamolingo.core.utils.Constants.ODATA_PATH_SEPARATOR_CHARACTER;

import com.github.starnowski.jamolingo.common.beans.KeyValue;
import com.github.starnowski.jamolingo.core.api.EdmMongoContextFacade;
import com.github.starnowski.jamolingo.core.context.DefaultEdmMongoContextFacade;
import com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnricher;
import com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnricherContext;
import com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnricherPosition;
import com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnrichers;
import com.github.starnowski.jamolingo.core.operators.DefaultCustomAggregationPipelineEnricherContext;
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
import com.github.starnowski.jamolingo.core.operators.key.KeyPredicateOperatorResult;
import com.github.starnowski.jamolingo.core.operators.key.ODataKeyPredicatesToMongoMatchParser;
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
import java.util.Objects;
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
 * $expand, and $select. When {@link UrlParserContext#isIncludeKeyPredicates()} is enabled, root
 * entity key predicates are also translated into a $match stage while preserving MongoDB's
 * $search-first rule. Custom aggregation pipeline enrichers registered on {@link UrlParserContext}
 * can inject stages before and after each operator (and mode pipeline), with root-scoped enrichers
 * overriding global enrichers at root and expand-scoped enrichers overriding global enrichers
 * inside $expand. Each enricher receives an immutable {@link
 * CustomAggregationPipelineEnricherContext} snapshot of the accumulated pipeline stages, preceding
 * operator results, target operator result (for AFTER hooks), active {@link UrlParserMode}, and
 * active {@link EdmMongoContextFacade}, and AFTER enrichers can opt in via {@link
 * OlingoOperatorResult#isReplaceTargetOperatorResult()} to replace or remove the target operator
 * result in place. Note: the $format query parameter is not supported yet and is currently ignored.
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
  private final ODataKeyPredicatesToMongoMatchParser keyPredicatesParser;
  private final UsedNavigationPropertyLookupStagesBuilder navigationLookupStagesBuilder;
  private final UsedNavigationPropertyUnsetStagesBuilder navigationUnsetStagesBuilder;

  /** Constructs a new UrlParser with default delegate operator parsers. */
  public UrlParser() {
    this(null, null, null, null, null, null, null, null);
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
    this(
        filterParser,
        countParser,
        orderByParser,
        skipParser,
        topParser,
        expandParser,
        selectParser,
        null);
  }

  /**
   * Constructs a new UrlParser with custom delegate operator parsers including key-predicate
   * translation. Any null parser argument falls back to its default implementation.
   *
   * @param filterParser the $filter parser
   * @param countParser the $count parser
   * @param orderByParser the $orderby parser
   * @param skipParser the $skip parser
   * @param topParser the $top parser
   * @param expandParser the $expand parser
   * @param selectParser the $select parser
   * @param keyPredicatesParser the entity key predicate parser
   */
  public UrlParser(
      ODataFilterToMongoMatchParser filterParser,
      OdataCountToMongoCountParser countParser,
      OdataOrderByToMongoSortParser orderByParser,
      OdataSkipToMongoSkipParser skipParser,
      OdataTopToMongoLimitParser topParser,
      ODataExpandToMongoAggregationPipelineParser expandParser,
      OdataSelectToMongoProjectParser selectParser,
      ODataKeyPredicatesToMongoMatchParser keyPredicatesParser) {
    this.filterParser = filterParser != null ? filterParser : new ODataFilterToMongoMatchParser();
    this.countParser = countParser != null ? countParser : new OdataCountToMongoCountParser();
    this.orderByParser =
        orderByParser != null ? orderByParser : new OdataOrderByToMongoSortParser();
    this.skipParser = skipParser != null ? skipParser : new OdataSkipToMongoSkipParser();
    this.topParser = topParser != null ? topParser : new OdataTopToMongoLimitParser();
    this.expandParser =
        expandParser != null ? expandParser : new ODataExpandToMongoAggregationPipelineParser();
    this.selectParser = selectParser != null ? selectParser : new OdataSelectToMongoProjectParser();
    this.keyPredicatesParser =
        keyPredicatesParser != null
            ? keyPredicatesParser
            : new ODataKeyPredicatesToMongoMatchParser();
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

    List<UrlResult> results = new ArrayList<>(modes.size());
    for (UrlParserMode mode : modes) {
      if (mode == null) {
        throw new IllegalArgumentException("UrlParserMode cannot be null");
      }
      switch (mode) {
        case LIST:
          results.add(
              parseListMode(
                  uriInfo,
                  effectiveContext,
                  edmMongoContextFacade,
                  effectiveAutoNavConfig,
                  effectiveNavLookupContext));
          break;
        case COUNT:
          results.add(
              parseCountMode(
                  uriInfo,
                  effectiveContext,
                  edmMongoContextFacade,
                  effectiveAutoNavConfig,
                  effectiveNavLookupContext));
          break;
        case LIST_COUNT:
          results.add(
              parseListCountMode(
                  uriInfo,
                  effectiveContext,
                  edmMongoContextFacade,
                  effectiveAutoNavConfig,
                  effectiveNavLookupContext));
          break;
        default:
          throw new IllegalArgumentException("Unsupported UrlParserMode: " + mode);
      }
    }

    return Collections.unmodifiableList(results);
  }

  private UrlResult parseListMode(
      UriInfo uriInfo,
      UrlParserContext context,
      EdmMongoContextFacade edmMongoContextFacade,
      AutoNavigationLookupsStageBuilderConfig autoNavConfig,
      NavigationPropertyLookupContext navLookupContext)
      throws ODataApplicationException, ExpressionVisitException {
    Set<String> lookedUpNavEdmPaths = new LinkedHashSet<>();
    Map<String, UsedNavigationProperty> temporaryLookedUpNavProps = new LinkedHashMap<>();

    List<OlingoOperatorResult> nestedResults = new ArrayList<>();
    runRootEnrichers(
        uriInfo,
        context,
        OlingoOperatorType.URL_LIST,
        CustomAggregationPipelineEnricherPosition.BEFORE,
        Collections.emptyList(),
        nestedResults,
        -1,
        UrlParserMode.LIST,
        edmMongoContextFacade);

    parsePreCountOperators(
        uriInfo,
        context,
        edmMongoContextFacade,
        autoNavConfig,
        navLookupContext,
        lookedUpNavEdmPaths,
        temporaryLookedUpNavProps,
        UrlParserMode.LIST,
        nestedResults);

    parsePostCountListOperators(
        uriInfo,
        context,
        edmMongoContextFacade,
        autoNavConfig,
        navLookupContext,
        lookedUpNavEdmPaths,
        temporaryLookedUpNavProps,
        UrlParserMode.LIST,
        Collections.emptyList(),
        nestedResults);

    DefaultUrlResult assembledResult =
        buildAssembledUrlResult(OlingoOperatorType.URL_LIST, nestedResults, Collections.emptyMap());
    return applyModeAfterEnrichers(
        uriInfo,
        context,
        UrlParserMode.LIST,
        edmMongoContextFacade,
        assembledResult,
        nestedResults,
        Collections.emptyMap());
  }

  private UrlResult parseCountMode(
      UriInfo uriInfo,
      UrlParserContext context,
      EdmMongoContextFacade edmMongoContextFacade,
      AutoNavigationLookupsStageBuilderConfig autoNavConfig,
      NavigationPropertyLookupContext navLookupContext)
      throws ODataApplicationException, ExpressionVisitException {
    Set<String> lookedUpNavEdmPaths = new LinkedHashSet<>();
    Map<String, UsedNavigationProperty> temporaryLookedUpNavProps = new LinkedHashMap<>();

    List<OlingoOperatorResult> nestedResults = new ArrayList<>();
    runRootEnrichers(
        uriInfo,
        context,
        OlingoOperatorType.URL_COUNT,
        CustomAggregationPipelineEnricherPosition.BEFORE,
        Collections.emptyList(),
        nestedResults,
        -1,
        UrlParserMode.COUNT,
        edmMongoContextFacade);

    parsePreCountOperators(
        uriInfo,
        context,
        edmMongoContextFacade,
        autoNavConfig,
        navLookupContext,
        lookedUpNavEdmPaths,
        temporaryLookedUpNavProps,
        UrlParserMode.COUNT,
        nestedResults);

    parseCountOperators(
        uriInfo,
        context,
        edmMongoContextFacade,
        UrlParserMode.COUNT,
        Collections.emptyList(),
        nestedResults);

    DefaultUrlResult assembledResult =
        buildAssembledUrlResult(
            OlingoOperatorType.URL_COUNT, nestedResults, Collections.emptyMap());
    return applyModeAfterEnrichers(
        uriInfo,
        context,
        UrlParserMode.COUNT,
        edmMongoContextFacade,
        assembledResult,
        nestedResults,
        Collections.emptyMap());
  }

  private UrlResult parseListCountMode(
      UriInfo uriInfo,
      UrlParserContext context,
      EdmMongoContextFacade edmMongoContextFacade,
      AutoNavigationLookupsStageBuilderConfig autoNavConfig,
      NavigationPropertyLookupContext navLookupContext)
      throws ODataApplicationException, ExpressionVisitException {
    Set<String> lookedUpNavEdmPaths = new LinkedHashSet<>();
    Map<String, UsedNavigationProperty> temporaryLookedUpNavProps = new LinkedHashMap<>();

    List<OlingoOperatorResult> preFacetResults = new ArrayList<>();
    runRootEnrichers(
        uriInfo,
        context,
        OlingoOperatorType.URL_LIST_COUNT,
        CustomAggregationPipelineEnricherPosition.BEFORE,
        Collections.emptyList(),
        preFacetResults,
        -1,
        UrlParserMode.LIST_COUNT,
        edmMongoContextFacade);

    parsePreCountOperators(
        uriInfo,
        context,
        edmMongoContextFacade,
        autoNavConfig,
        navLookupContext,
        lookedUpNavEdmPaths,
        temporaryLookedUpNavProps,
        UrlParserMode.LIST_COUNT,
        preFacetResults);

    List<OlingoOperatorResult> countBranchResults = new ArrayList<>();
    parseCountOperators(
        uriInfo,
        context,
        edmMongoContextFacade,
        UrlParserMode.LIST_COUNT,
        preFacetResults,
        countBranchResults);

    List<OlingoOperatorResult> listBranchResults = new ArrayList<>();
    parsePostCountListOperators(
        uriInfo,
        context,
        edmMongoContextFacade,
        autoNavConfig,
        navLookupContext,
        lookedUpNavEdmPaths,
        temporaryLookedUpNavProps,
        UrlParserMode.LIST_COUNT,
        preFacetResults,
        listBranchResults);

    List<OlingoOperatorResult> immutableCountBranch =
        Collections.unmodifiableList(new ArrayList<>(countBranchResults));
    List<OlingoOperatorResult> immutableListBranch =
        Collections.unmodifiableList(new ArrayList<>(listBranchResults));

    List<Bson> countBranchStages = collectStages(immutableCountBranch);
    List<Bson> listBranchStages = collectStages(immutableListBranch);

    Document facetDoc =
        new Document(UrlResult.FACET_COUNT_KEY, countBranchStages)
            .append(UrlResult.FACET_LIST_KEY, listBranchStages);
    Document facetStage = new Document("$facet", facetDoc);

    Map<String, List<OlingoOperatorResult>> facetOperatorResults = new LinkedHashMap<>();
    facetOperatorResults.put(UrlResult.FACET_COUNT_KEY, immutableCountBranch);
    facetOperatorResults.put(UrlResult.FACET_LIST_KEY, immutableListBranch);

    List<OlingoOperatorResult> allBranchResults =
        new ArrayList<>(immutableCountBranch.size() + immutableListBranch.size());
    allBranchResults.addAll(immutableCountBranch);
    allBranchResults.addAll(immutableListBranch);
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

    List<OlingoOperatorResult> nestedResults = new ArrayList<>(preFacetResults.size() + 1);
    nestedResults.addAll(preFacetResults);
    nestedResults.add(facetStageResult);

    DefaultUrlResult assembledResult =
        buildAssembledUrlResult(
            OlingoOperatorType.URL_LIST_COUNT, nestedResults, facetOperatorResults);
    return applyModeAfterEnrichers(
        uriInfo,
        context,
        UrlParserMode.LIST_COUNT,
        edmMongoContextFacade,
        assembledResult,
        nestedResults,
        facetOperatorResults);
  }

  private void parsePreCountOperators(
      UriInfo uriInfo,
      UrlParserContext context,
      EdmMongoContextFacade edmMongoContextFacade,
      AutoNavigationLookupsStageBuilderConfig autoNavConfig,
      NavigationPropertyLookupContext navLookupContext,
      Set<String> lookedUpNavEdmPaths,
      Map<String, UsedNavigationProperty> temporaryLookedUpNavProps,
      UrlParserMode mode,
      List<OlingoOperatorResult> results)
      throws ODataApplicationException, ExpressionVisitException {
    MongoFilterVisitorCommonContext effectiveFilterContext =
        context.getFilterVisitorCommonContext() != null
            ? context.getFilterVisitorCommonContext()
            : DefaultMongoFilterVisitorCommonContext.builder().build();

    ApplyOption applyOption = uriInfo.getApplyOption();
    boolean hasApplyOption =
        applyOption != null
            && applyOption.getApplyItems() != null
            && !applyOption.getApplyItems().isEmpty();
    SearchOption searchOption = uriInfo.getSearchOption();

    KeyPredicateOperatorResult keyPredicateResult = null;
    boolean deferKeyPredicatesAfterSearch = false;
    if (context.isIncludeKeyPredicates()) {
      keyPredicateResult =
          keyPredicatesParser.parse(uriInfo, edmMongoContextFacade, effectiveFilterContext);
      // Preserve MongoDB's $search-first rule when $search uses a primary search parser at stage 0
      deferKeyPredicatesAfterSearch =
          searchOption != null
              && !hasApplyOption
              && !hasAnyStages(results)
              && context.getSearchParser() != null
              && !(context.getSearchParser() instanceof ODataSearchToMongoAtlasSearchLookupParser);
      if (!deferKeyPredicatesAfterSearch) {
        appendKeyPredicateStages(
            uriInfo, context, keyPredicateResult, mode, edmMongoContextFacade, results);
      }
    }

    // 1. $apply (including compute(...))
    ApplyOperatorResult applyResult = null;
    if (hasApplyOption) {
      ApplySearchToMongoPipelineParser applySearchParser = resolveApplySearchParser(context);
      ODataApplyToMongoAggregationPipelineParser applyParser =
          new ODataApplyToMongoAggregationPipelineParser(applySearchParser, expandParser);
      applyResult = applyParser.parse(applyOption, edmMongoContextFacade);
    }
    runRootEnrichers(
        uriInfo,
        context,
        OlingoOperatorType.APPLY,
        CustomAggregationPipelineEnricherPosition.BEFORE,
        Collections.emptyList(),
        results,
        -1,
        mode,
        edmMongoContextFacade);
    int applyTargetIndex = -1;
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
      applyTargetIndex = results.size() - 1;
    }
    runRootEnrichers(
        uriInfo,
        context,
        OlingoOperatorType.APPLY,
        CustomAggregationPipelineEnricherPosition.AFTER,
        Collections.emptyList(),
        results,
        applyTargetIndex,
        mode,
        edmMongoContextFacade);

    // 2. $search (must be first stage if no earlier stages; otherwise uses Atlas lookup parser)
    runRootEnrichers(
        uriInfo,
        context,
        OlingoOperatorType.SEARCH,
        CustomAggregationPipelineEnricherPosition.BEFORE,
        Collections.emptyList(),
        results,
        -1,
        mode,
        edmMongoContextFacade);
    int searchTargetIndex = -1;
    if (searchOption != null) {
      boolean hasEarlierStages = hasAnyStages(results);
      SearchOperatorResult searchResult =
          parseSearchOperator(searchOption, context, hasEarlierStages);
      if (hasStages(searchResult)) {
        results.add(searchResult);
        searchTargetIndex = results.size() - 1;
      }
    }
    runRootEnrichers(
        uriInfo,
        context,
        OlingoOperatorType.SEARCH,
        CustomAggregationPipelineEnricherPosition.AFTER,
        Collections.emptyList(),
        results,
        searchTargetIndex,
        mode,
        edmMongoContextFacade);

    if (deferKeyPredicatesAfterSearch) {
      appendKeyPredicateStages(
          uriInfo, context, keyPredicateResult, mode, edmMongoContextFacade, results);
    }

    // 3. $filter
    FilterOperatorResult filterResult = null;
    if (uriInfo.getFilterOption() != null) {
      filterResult =
          filterParser.parse(
              uriInfo.getFilterOption(), edmMongoContextFacade, effectiveFilterContext);
    }
    runRootEnrichers(
        uriInfo,
        context,
        OlingoOperatorType.FILTER,
        CustomAggregationPipelineEnricherPosition.BEFORE,
        Collections.emptyList(),
        results,
        -1,
        mode,
        edmMongoContextFacade);
    int filterTargetIndex = -1;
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
      filterTargetIndex = results.size() - 1;
    }
    runRootEnrichers(
        uriInfo,
        context,
        OlingoOperatorType.FILTER,
        CustomAggregationPipelineEnricherPosition.AFTER,
        Collections.emptyList(),
        results,
        filterTargetIndex,
        mode,
        edmMongoContextFacade);
  }

  private static void appendKeyPredicateStages(
      UriInfo uriInfo,
      UrlParserContext context,
      KeyPredicateOperatorResult keyPredicateResult,
      UrlParserMode mode,
      EdmMongoContextFacade edmMongoContextFacade,
      List<OlingoOperatorResult> targetResults) {
    runRootEnrichers(
        uriInfo,
        context,
        OlingoOperatorType.KEY_PREDICATE,
        CustomAggregationPipelineEnricherPosition.BEFORE,
        Collections.emptyList(),
        targetResults,
        -1,
        mode,
        edmMongoContextFacade);
    int keyPredicateTargetIndex = -1;
    if (hasStages(keyPredicateResult)) {
      targetResults.add(keyPredicateResult);
      keyPredicateTargetIndex = targetResults.size() - 1;
    }
    runRootEnrichers(
        uriInfo,
        context,
        OlingoOperatorType.KEY_PREDICATE,
        CustomAggregationPipelineEnricherPosition.AFTER,
        Collections.emptyList(),
        targetResults,
        keyPredicateTargetIndex,
        mode,
        edmMongoContextFacade);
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

  private void parseCountOperators(
      UriInfo uriInfo,
      UrlParserContext context,
      EdmMongoContextFacade edmMongoContextFacade,
      UrlParserMode mode,
      List<OlingoOperatorResult> prefixResults,
      List<OlingoOperatorResult> results) {
    CountOption effectiveCountOption =
        uriInfo.getCountOption() != null ? uriInfo.getCountOption() : ENABLED_COUNT_OPTION;
    String countFieldName =
        context.getCountFieldName() != null && !context.getCountFieldName().isEmpty()
            ? context.getCountFieldName()
            : UrlParserContext.DEFAULT_COUNT_FIELD_NAME;
    CountOperatorResult countResult = countParser.parse(effectiveCountOption, countFieldName);

    runRootEnrichers(
        uriInfo,
        context,
        OlingoOperatorType.COUNT,
        CustomAggregationPipelineEnricherPosition.BEFORE,
        prefixResults,
        results,
        -1,
        mode,
        edmMongoContextFacade);
    int countTargetIndex = -1;
    if (hasStages(countResult)) {
      results.add(countResult);
      countTargetIndex = results.size() - 1;
    }
    runRootEnrichers(
        uriInfo,
        context,
        OlingoOperatorType.COUNT,
        CustomAggregationPipelineEnricherPosition.AFTER,
        prefixResults,
        results,
        countTargetIndex,
        mode,
        edmMongoContextFacade);
  }

  private void parsePostCountListOperators(
      UriInfo uriInfo,
      UrlParserContext context,
      EdmMongoContextFacade edmMongoContextFacade,
      AutoNavigationLookupsStageBuilderConfig autoNavConfig,
      NavigationPropertyLookupContext navLookupContext,
      Set<String> lookedUpNavEdmPaths,
      Map<String, UsedNavigationProperty> temporaryLookedUpNavProps,
      UrlParserMode mode,
      List<OlingoOperatorResult> prefixResults,
      List<OlingoOperatorResult> results)
      throws ODataApplicationException, ExpressionVisitException {
    // 5. $orderby
    OrderByOperatorResult orderByResult = null;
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
      orderByResult =
          orderByParser.parse(orderByOption, edmMongoContextFacade, effectiveOrderByContext);
    }
    runRootEnrichers(
        uriInfo,
        context,
        OlingoOperatorType.ORDERBY,
        CustomAggregationPipelineEnricherPosition.BEFORE,
        prefixResults,
        results,
        -1,
        mode,
        edmMongoContextFacade);
    int orderByTargetIndex = -1;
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
      orderByTargetIndex = results.size() - 1;
    }
    runRootEnrichers(
        uriInfo,
        context,
        OlingoOperatorType.ORDERBY,
        CustomAggregationPipelineEnricherPosition.AFTER,
        prefixResults,
        results,
        orderByTargetIndex,
        mode,
        edmMongoContextFacade);

    // 6. $skip
    SkipOperatorResult skipResult =
        uriInfo.getSkipOption() != null ? skipParser.parse(uriInfo.getSkipOption()) : null;
    runRootEnrichers(
        uriInfo,
        context,
        OlingoOperatorType.SKIP,
        CustomAggregationPipelineEnricherPosition.BEFORE,
        prefixResults,
        results,
        -1,
        mode,
        edmMongoContextFacade);
    int skipTargetIndex = -1;
    if (hasStages(skipResult)) {
      results.add(skipResult);
      skipTargetIndex = results.size() - 1;
    }
    runRootEnrichers(
        uriInfo,
        context,
        OlingoOperatorType.SKIP,
        CustomAggregationPipelineEnricherPosition.AFTER,
        prefixResults,
        results,
        skipTargetIndex,
        mode,
        edmMongoContextFacade);

    // 7. $top
    TopOperatorResult topResult =
        uriInfo.getTopOption() != null ? topParser.parse(uriInfo.getTopOption()) : null;
    runRootEnrichers(
        uriInfo,
        context,
        OlingoOperatorType.TOP,
        CustomAggregationPipelineEnricherPosition.BEFORE,
        prefixResults,
        results,
        -1,
        mode,
        edmMongoContextFacade);
    int topTargetIndex = -1;
    if (hasStages(topResult)) {
      results.add(topResult);
      topTargetIndex = results.size() - 1;
    }
    runRootEnrichers(
        uriInfo,
        context,
        OlingoOperatorType.TOP,
        CustomAggregationPipelineEnricherPosition.AFTER,
        prefixResults,
        results,
        topTargetIndex,
        mode,
        edmMongoContextFacade);

    // 8. $expand
    Set<String> expandedRootMongoPaths = new LinkedHashSet<>();
    Set<String> expandedEdmPaths = new LinkedHashSet<>();
    ExpandOperatorResult expandResult = null;
    ExpandOption expandOption = uriInfo.getExpandOption();
    if (expandOption != null
        && expandOption.getExpandItems() != null
        && !expandOption.getExpandItems().isEmpty()) {
      ExpandParserContext expandContext =
          buildEffectiveExpandContext(context, edmMongoContextFacade);
      expandResult = expandParser.parse(uriInfo, expandOption, expandContext, mode);
      if (expandResult != null && expandResult.getExpandElements() != null) {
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
    runRootEnrichers(
        uriInfo,
        context,
        OlingoOperatorType.EXPAND,
        CustomAggregationPipelineEnricherPosition.BEFORE,
        prefixResults,
        results,
        -1,
        mode,
        edmMongoContextFacade);
    int expandTargetIndex = -1;
    if (hasStages(expandResult)) {
      results.add(expandResult);
      expandTargetIndex = results.size() - 1;
    }
    runRootEnrichers(
        uriInfo,
        context,
        OlingoOperatorType.EXPAND,
        CustomAggregationPipelineEnricherPosition.AFTER,
        prefixResults,
        results,
        expandTargetIndex,
        mode,
        edmMongoContextFacade);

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

    runRootEnrichers(
        uriInfo,
        context,
        OlingoOperatorType.SELECT,
        CustomAggregationPipelineEnricherPosition.BEFORE,
        prefixResults,
        results,
        -1,
        mode,
        edmMongoContextFacade);
    int selectTargetIndex = -1;
    if (hasStages(selectResult)) {
      results.add(selectResult);
      selectTargetIndex = results.size() - 1;
    }
    runRootEnrichers(
        uriInfo,
        context,
        OlingoOperatorType.SELECT,
        CustomAggregationPipelineEnricherPosition.AFTER,
        prefixResults,
        results,
        selectTargetIndex,
        mode,
        edmMongoContextFacade);

    // Note: $format is not supported yet and is currently ignored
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

  private static DefaultUrlResult buildAssembledUrlResult(
      OlingoOperatorType modeOperatorType,
      List<OlingoOperatorResult> nestedResults,
      Map<String, List<OlingoOperatorResult>> facetOperatorResults) {
    List<Bson> stages = collectStages(nestedResults);
    AggregatedMetadata metadata = aggregateMetadata(nestedResults);
    boolean documentShapeRedefined =
        modeOperatorType == OlingoOperatorType.URL_LIST_COUNT || metadata.documentShapeRedefined;

    return DefaultUrlResult.builder()
        .withOperatorType(modeOperatorType)
        .withStageObjects(stages)
        .withUsedMongoDocumentProperties(metadata.usedProperties)
        .withWrittenMongoDocumentProperties(metadata.writtenProperties)
        .withAddedMongoDocumentProperties(metadata.addedProperties)
        .withRemovedMongoDocumentProperties(metadata.removedProperties)
        .withDocumentShapeRedefined(documentShapeRedefined)
        .withUsedNavigationProperties(metadata.usedNavigationProperties)
        .withNestedOperatorResults(nestedResults)
        .withFacetOperatorResults(facetOperatorResults)
        .build();
  }

  private static UrlResult applyModeAfterEnrichers(
      UriInfo uriInfo,
      UrlParserContext context,
      UrlParserMode mode,
      EdmMongoContextFacade edmMongoContextFacade,
      DefaultUrlResult initialResult,
      List<OlingoOperatorResult> initialNestedResults,
      Map<String, List<OlingoOperatorResult>> initialFacetResults) {
    OlingoOperatorType modeOperatorType = mode.getOperatorType();
    List<CustomAggregationPipelineEnricher> enrichers =
        resolveRootEnrichers(
            context, modeOperatorType, CustomAggregationPipelineEnricherPosition.AFTER);
    if (enrichers.isEmpty()) {
      return initialResult;
    }

    DefaultUrlResult currentModeResult = initialResult;
    List<OlingoOperatorResult> currentNestedResults = new ArrayList<>(initialNestedResults);
    Map<String, List<OlingoOperatorResult>> currentFacetResults = initialFacetResults;
    boolean modeReplaced = false;

    for (CustomAggregationPipelineEnricher enricher : enrichers) {
      if (enricher == null) {
        continue;
      }
      List<OlingoOperatorResult> precedingSnapshot =
          !currentNestedResults.isEmpty()
              ? new ArrayList<>(currentNestedResults)
              : (hasStages(currentModeResult)
                  ? Collections.singletonList(currentModeResult)
                  : Collections.emptyList());
      CustomAggregationPipelineEnricherContext enricherContext =
          DefaultCustomAggregationPipelineEnricherContext.builder()
              .withOperatorType(modeOperatorType)
              .withPosition(CustomAggregationPipelineEnricherPosition.AFTER)
              .withCurrentStages(currentModeResult.getStageObjects())
              .withPrecedingOperatorResults(precedingSnapshot)
              .withCurrentOperatorResult(currentModeResult)
              .withUrlParserMode(mode)
              .withEdmMongoContextFacade(edmMongoContextFacade)
              .build();
      OlingoOperatorResult enricherResult = enricher.handle(uriInfo, enricherContext);
      if (enricherResult == null) {
        continue;
      }
      if (enricherResult.isReplaceTargetOperatorResult()) {
        modeReplaced = true;
        currentNestedResults =
            enricherResult.getNestedOperatorResults() != null
                ? new ArrayList<>(enricherResult.getNestedOperatorResults())
                : new ArrayList<>();
        currentFacetResults =
            enricherResult.getFacetOperatorResults() != null
                ? enricherResult.getFacetOperatorResults()
                : Collections.emptyMap();
        currentModeResult =
            DefaultUrlResult.builder()
                .withOperatorType(modeOperatorType)
                .withStageObjects(enricherResult.getStageObjects())
                .withUsedMongoDocumentProperties(enricherResult.getUsedMongoDocumentProperties())
                .withWrittenMongoDocumentProperties(
                    enricherResult.getWrittenMongoDocumentProperties())
                .withAddedMongoDocumentProperties(enricherResult.getAddedMongoDocumentProperties())
                .withRemovedMongoDocumentProperties(
                    enricherResult.getRemovedMongoDocumentProperties())
                .withDocumentShapeRedefined(enricherResult.isDocumentShapeRedefined())
                .withUsedNavigationProperties(enricherResult.getUsedNavigationProperties())
                .withNestedOperatorResults(currentNestedResults)
                .withFacetOperatorResults(currentFacetResults)
                .build();
      } else if (hasStages(enricherResult)) {
        currentNestedResults.add(enricherResult);
        if (!modeReplaced) {
          currentModeResult =
              buildAssembledUrlResult(modeOperatorType, currentNestedResults, currentFacetResults);
        } else {
          List<Bson> combinedStages =
              new ArrayList<>(
                  currentModeResult.getStageObjects().size()
                      + enricherResult.getStageObjects().size());
          combinedStages.addAll(currentModeResult.getStageObjects());
          combinedStages.addAll(enricherResult.getStageObjects());
          AggregatedMetadata combinedMetadata =
              aggregateMetadata(List.of(currentModeResult, enricherResult));
          currentModeResult =
              DefaultUrlResult.builder()
                  .withOperatorType(modeOperatorType)
                  .withStageObjects(combinedStages)
                  .withUsedMongoDocumentProperties(combinedMetadata.usedProperties)
                  .withWrittenMongoDocumentProperties(combinedMetadata.writtenProperties)
                  .withAddedMongoDocumentProperties(combinedMetadata.addedProperties)
                  .withRemovedMongoDocumentProperties(combinedMetadata.removedProperties)
                  .withDocumentShapeRedefined(combinedMetadata.documentShapeRedefined)
                  .withUsedNavigationProperties(combinedMetadata.usedNavigationProperties)
                  .withNestedOperatorResults(currentNestedResults)
                  .withFacetOperatorResults(currentFacetResults)
                  .build();
        }
      }
    }

    return currentModeResult;
  }

  private static boolean hasAnyEnrichers(
      Map<OlingoOperatorType, CustomAggregationPipelineEnrichers> enrichersMap) {
    if (enrichersMap == null || enrichersMap.isEmpty()) {
      return false;
    }
    for (CustomAggregationPipelineEnrichers enrichers : enrichersMap.values()) {
      if (enrichers != null && !enrichers.isEmpty()) {
        return true;
      }
    }
    return false;
  }

  private static List<CustomAggregationPipelineEnricher> resolveRootEnrichers(
      UrlParserContext context,
      OlingoOperatorType operatorType,
      CustomAggregationPipelineEnricherPosition position) {
    if (context == null) {
      return Collections.emptyList();
    }
    List<CustomAggregationPipelineEnricher> rootEnrichers =
        getEnrichersForSlot(
            context.getRootCustomAggregationPipelineEnrichers(), operatorType, position);
    if (!rootEnrichers.isEmpty()) {
      return rootEnrichers;
    }
    return getEnrichersForSlot(
        context.getGlobalCustomAggregationPipelineEnrichers(), operatorType, position);
  }

  private static List<CustomAggregationPipelineEnricher> getEnrichersForSlot(
      Map<OlingoOperatorType, CustomAggregationPipelineEnrichers> enrichersMap,
      OlingoOperatorType operatorType,
      CustomAggregationPipelineEnricherPosition position) {
    if (enrichersMap == null || enrichersMap.isEmpty()) {
      return Collections.emptyList();
    }
    CustomAggregationPipelineEnrichers enrichers = enrichersMap.get(operatorType);
    if (enrichers == null || enrichers.isEmpty()) {
      return Collections.emptyList();
    }
    return enrichers.getByPosition(position);
  }

  private static List<OlingoOperatorResult> combineResults(
      List<OlingoOperatorResult> prefixResults, List<OlingoOperatorResult> targetResults) {
    if (prefixResults == null || prefixResults.isEmpty()) {
      return new ArrayList<>(targetResults);
    }
    List<OlingoOperatorResult> combined =
        new ArrayList<>(prefixResults.size() + targetResults.size());
    combined.addAll(prefixResults);
    combined.addAll(targetResults);
    return combined;
  }

  private static void runRootEnrichers(
      UriInfo uriInfo,
      UrlParserContext context,
      OlingoOperatorType operatorType,
      CustomAggregationPipelineEnricherPosition position,
      List<OlingoOperatorResult> prefixResults,
      List<OlingoOperatorResult> targetResults,
      int targetIndex,
      UrlParserMode mode,
      EdmMongoContextFacade edmMongoContextFacade) {
    List<CustomAggregationPipelineEnricher> enrichers =
        resolveRootEnrichers(context, operatorType, position);
    if (enrichers.isEmpty()) {
      return;
    }
    int activeTargetIndex =
        position == CustomAggregationPipelineEnricherPosition.AFTER ? targetIndex : -1;
    for (CustomAggregationPipelineEnricher enricher : enrichers) {
      if (enricher == null) {
        continue;
      }
      List<OlingoOperatorResult> precedingSnapshot = combineResults(prefixResults, targetResults);
      List<Bson> currentStagesSnapshot = collectStages(precedingSnapshot);
      OlingoOperatorResult currentOperatorResult =
          activeTargetIndex >= 0 && activeTargetIndex < targetResults.size()
              ? targetResults.get(activeTargetIndex)
              : null;
      CustomAggregationPipelineEnricherContext enricherContext =
          DefaultCustomAggregationPipelineEnricherContext.builder()
              .withOperatorType(operatorType)
              .withPosition(position)
              .withCurrentStages(currentStagesSnapshot)
              .withPrecedingOperatorResults(precedingSnapshot)
              .withCurrentOperatorResult(currentOperatorResult)
              .withUrlParserMode(mode)
              .withEdmMongoContextFacade(edmMongoContextFacade)
              .build();
      OlingoOperatorResult enricherResult = enricher.handle(uriInfo, enricherContext);
      if (enricherResult == null) {
        continue;
      }
      if (position == CustomAggregationPipelineEnricherPosition.AFTER
          && enricherResult.isReplaceTargetOperatorResult()) {
        if (activeTargetIndex >= 0 && activeTargetIndex < targetResults.size()) {
          if (hasStages(enricherResult)) {
            targetResults.set(activeTargetIndex, enricherResult);
          } else {
            targetResults.remove(activeTargetIndex);
            activeTargetIndex = -1;
          }
        } else if (hasStages(enricherResult)) {
          targetResults.add(enricherResult);
          activeTargetIndex = targetResults.size() - 1;
        }
      } else if (hasStages(enricherResult)) {
        targetResults.add(enricherResult);
      }
    }
  }

  private static ExpandParserContext buildEffectiveExpandContext(
      UrlParserContext context, EdmMongoContextFacade edmMongoContextFacade) {
    Map<OlingoOperatorType, CustomAggregationPipelineEnrichers> urlGlobalEnrichers =
        context.getGlobalCustomAggregationPipelineEnrichers();
    Map<OlingoOperatorType, CustomAggregationPipelineEnrichers> urlExpandEnrichers =
        context.getExpandCustomAggregationPipelineEnrichers();
    boolean hasUrlExpandScopeEnrichers =
        hasAnyEnrichers(urlGlobalEnrichers) || hasAnyEnrichers(urlExpandEnrichers);

    ExpandParserContext configuredExpandContext = context.getExpandParserContext();
    if (configuredExpandContext == null) {
      ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.Builder builder =
          ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
              .withRootEdmMongoContextFacade(edmMongoContextFacade);
      if (hasUrlExpandScopeEnrichers) {
        builder
            .withGlobalCustomAggregationPipelineEnrichers(urlGlobalEnrichers)
            .withExpandCustomAggregationPipelineEnrichers(urlExpandEnrichers);
      }
      return builder.build();
    }
    if (!hasUrlExpandScopeEnrichers) {
      return configuredExpandContext;
    }
    return new EnricherMergingExpandParserContext(
        configuredExpandContext, urlGlobalEnrichers, urlExpandEnrichers);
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

  private static final class EnricherMergingExpandParserContext implements ExpandParserContext {

    private final ExpandParserContext delegate;
    private final Map<OlingoOperatorType, CustomAggregationPipelineEnrichers>
        globalCustomAggregationPipelineEnrichers;
    private final Map<OlingoOperatorType, CustomAggregationPipelineEnrichers>
        expandCustomAggregationPipelineEnrichers;

    private EnricherMergingExpandParserContext(
        ExpandParserContext delegate,
        Map<OlingoOperatorType, CustomAggregationPipelineEnrichers> urlGlobalEnrichers,
        Map<OlingoOperatorType, CustomAggregationPipelineEnrichers> urlExpandEnrichers) {
      this.delegate = delegate;
      this.globalCustomAggregationPipelineEnrichers =
          CustomAggregationPipelineEnrichers.mergeMaps(
              urlGlobalEnrichers, delegate.getGlobalCustomAggregationPipelineEnrichers());
      this.expandCustomAggregationPipelineEnrichers =
          CustomAggregationPipelineEnrichers.mergeMaps(
              urlExpandEnrichers, delegate.getExpandCustomAggregationPipelineEnrichers());
    }

    @Override
    public Map<String, EdmMongoContextFacade> getEDMTypeMapping() {
      return delegate.getEDMTypeMapping();
    }

    @Override
    public Map<KeyValue<String, String>, String> getEDMTablesToMongoDBCollections() {
      return delegate.getEDMTablesToMongoDBCollections();
    }

    @Override
    public Integer getMaxLevel() {
      return delegate.getMaxLevel();
    }

    @Override
    public boolean isUseLookupForLevelGreaterThanOne() {
      return delegate.isUseLookupForLevelGreaterThanOne();
    }

    @Override
    public boolean propagateGraphLookUpJoinKeys() {
      return delegate.propagateGraphLookUpJoinKeys();
    }

    @Override
    public boolean isThrowExceptionOnExpandLevelsExceeded() {
      return delegate.isThrowExceptionOnExpandLevelsExceeded();
    }

    @Override
    public Integer getMaxAllowedNestedExpandLevel() {
      return delegate.getMaxAllowedNestedExpandLevel();
    }

    @Override
    public String getRootEdmEntityTypeName() {
      return delegate.getRootEdmEntityTypeName();
    }

    @Override
    public EdmMongoContextFacade getRootEdmMongoContextFacade() {
      return delegate.getRootEdmMongoContextFacade();
    }

    @Override
    public boolean isIgnoreGloballyMissingNavigationProperty() {
      return delegate.isIgnoreGloballyMissingNavigationProperty();
    }

    @Override
    public Set<String> getIgnoreForSpecificExpandElementMissingNavigationProperty() {
      return delegate.getIgnoreForSpecificExpandElementMissingNavigationProperty();
    }

    @Override
    public boolean isIgnoreGloballyMissingProperty() {
      return delegate.isIgnoreGloballyMissingProperty();
    }

    @Override
    public Set<String> getIgnoreForSpecificExpandElementMissingProperty() {
      return delegate.getIgnoreForSpecificExpandElementMissingProperty();
    }

    @Override
    public ODataSearchToMongoAtlasSearchParser getGlobalSearchParser() {
      return delegate.getGlobalSearchParser();
    }

    @Override
    public Map<String, ODataSearchToMongoAtlasSearchParser> getNavigationPropertySearchParsers() {
      return delegate.getNavigationPropertySearchParsers();
    }

    @Override
    public Map<KeyValue<String, String>, ODataSearchToMongoAtlasSearchParser>
        getEdmTablesToSearchParsers() {
      return delegate.getEdmTablesToSearchParsers();
    }

    @Override
    public ApplySearchToMongoPipelineParser getGlobalApplySearchParser() {
      return delegate.getGlobalApplySearchParser();
    }

    @Override
    public Map<String, ApplySearchToMongoPipelineParser> getNavigationPropertyApplySearchParsers() {
      return delegate.getNavigationPropertyApplySearchParsers();
    }

    @Override
    public Map<KeyValue<String, String>, ApplySearchToMongoPipelineParser>
        getEdmTablesToApplySearchParsers() {
      return delegate.getEdmTablesToApplySearchParsers();
    }

    @Override
    public ODataSearchToMongoAtlasSearchLookupParser getGlobalLookupSearchParser() {
      return delegate.getGlobalLookupSearchParser();
    }

    @Override
    public Map<String, ODataSearchToMongoAtlasSearchLookupParser>
        getNavigationPropertyLookupSearchParsers() {
      return delegate.getNavigationPropertyLookupSearchParsers();
    }

    @Override
    public Map<KeyValue<String, String>, ODataSearchToMongoAtlasSearchLookupParser>
        getEdmTablesToLookupSearchParsers() {
      return delegate.getEdmTablesToLookupSearchParsers();
    }

    @Override
    public Map<OlingoOperatorType, CustomAggregationPipelineEnrichers>
        getGlobalCustomAggregationPipelineEnrichers() {
      return globalCustomAggregationPipelineEnrichers;
    }

    @Override
    public Map<OlingoOperatorType, CustomAggregationPipelineEnrichers>
        getExpandCustomAggregationPipelineEnrichers() {
      return expandCustomAggregationPipelineEnrichers;
    }

    @Override
    public boolean equals(Object o) {
      if (this == o) return true;
      if (o == null || getClass() != o.getClass()) return false;
      EnricherMergingExpandParserContext that = (EnricherMergingExpandParserContext) o;
      return Objects.equals(delegate, that.delegate)
          && Objects.equals(
              globalCustomAggregationPipelineEnrichers,
              that.globalCustomAggregationPipelineEnrichers)
          && Objects.equals(
              expandCustomAggregationPipelineEnrichers,
              that.expandCustomAggregationPipelineEnrichers);
    }

    @Override
    public int hashCode() {
      return Objects.hash(
          delegate,
          globalCustomAggregationPipelineEnrichers,
          expandCustomAggregationPipelineEnrichers);
    }

    @Override
    public String toString() {
      return "EnricherMergingExpandParserContext{"
          + "delegate="
          + delegate
          + ", globalCustomAggregationPipelineEnrichers="
          + globalCustomAggregationPipelineEnrichers
          + ", expandCustomAggregationPipelineEnrichers="
          + expandCustomAggregationPipelineEnrichers
          + '}';
    }
  }
}
