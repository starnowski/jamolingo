package com.github.starnowski.jamolingo.core.operators.expand;

import com.github.starnowski.jamolingo.common.beans.KeyValue;
import com.github.starnowski.jamolingo.core.api.EdmMongoContextFacade;
import com.github.starnowski.jamolingo.core.context.DefaultEdmMongoContextFacade;
import com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnricher;
import com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnricherContext;
import com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnricherPosition;
import com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnrichers;
import com.github.starnowski.jamolingo.core.operators.DefaultCustomAggregationPipelineEnricherContext;
import com.github.starnowski.jamolingo.core.operators.DefaultCustomOperatorResult;
import com.github.starnowski.jamolingo.core.operators.NavigationPropertyExtractor;
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult;
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType;
import com.github.starnowski.jamolingo.core.operators.UsedNavigationProperty;
import com.github.starnowski.jamolingo.core.operators.apply.ApplySearchToMongoPipelineParser;
import com.github.starnowski.jamolingo.core.operators.apply.ODataApplyToMongoAggregationPipelineParser;
import com.github.starnowski.jamolingo.core.operators.apply.ODataApplyToMongoAtlasSearchPipelineParser;
import com.github.starnowski.jamolingo.core.operators.filter.FilterOperatorResult;
import com.github.starnowski.jamolingo.core.operators.filter.ODataFilterToMongoMatchParser;
import com.github.starnowski.jamolingo.core.operators.orderby.DefaultOdataOrderByToMongoSortParserContext;
import com.github.starnowski.jamolingo.core.operators.orderby.OdataOrderByToMongoSortParser;
import com.github.starnowski.jamolingo.core.operators.orderby.OrderByOperatorResult;
import com.github.starnowski.jamolingo.core.operators.orderby.SortProperty;
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchLookupParser;
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchParser;
import com.github.starnowski.jamolingo.core.operators.search.SearchOperatorResult;
import com.github.starnowski.jamolingo.core.operators.select.*;
import com.github.starnowski.jamolingo.core.operators.skip.OdataSkipToMongoSkipParser;
import com.github.starnowski.jamolingo.core.operators.skip.SkipOperatorResult;
import com.github.starnowski.jamolingo.core.operators.top.OdataTopToMongoLimitParser;
import com.github.starnowski.jamolingo.core.operators.top.TopOperatorResult;
import com.github.starnowski.jamolingo.core.operators.url.UrlParserMode;
import java.util.*;
import org.apache.olingo.commons.api.edm.EdmEntityType;
import org.apache.olingo.commons.api.edm.EdmNavigationProperty;
import org.apache.olingo.commons.api.edm.EdmReferentialConstraint;
import org.apache.olingo.server.api.ODataApplicationException;
import org.apache.olingo.server.api.uri.UriInfo;
import org.apache.olingo.server.api.uri.UriResource;
import org.apache.olingo.server.api.uri.UriResourceNavigation;
import org.apache.olingo.server.api.uri.queryoption.ExpandItem;
import org.apache.olingo.server.api.uri.queryoption.ExpandOption;
import org.apache.olingo.server.api.uri.queryoption.expression.ExpressionVisitException;
import org.bson.Document;
import org.bson.conversions.Bson;

/**
 * Parser for OData $expand system query option to MongoDB aggregation pipeline stages.
 *
 * <p>This parser translates expansion requests into $lookup or $graphLookup stages depending on the
 * levels option. Custom aggregation pipeline enrichers registered on {@link ExpandParserContext}
 * (in the expand or global scope) execute within $lookup inner pipelines, with expand-scoped
 * enrichers taking priority over global enrichers per operator type and position. Each enricher
 * receives an immutable {@link CustomAggregationPipelineEnricherContext} snapshot scoped to the
 * current $lookup sub-pipeline (its accumulated stages and operator results, the target entity's
 * {@link EdmMongoContextFacade}, the target operator result in AFTER hooks, and any propagated
 * {@link UrlParserMode}), and AFTER enrichers can opt in via {@link
 * OlingoOperatorResult#isReplaceTargetOperatorResult()} to replace or remove the target operator
 * result in place. Because $graphLookup stages do not have an inner document-level aggregation
 * pipeline, configuring expand-applicable custom enrichers when an expand item is handled by
 * $graphLookup throws {@link CannotHandleExpandWithCustomEnrichersByGraphLookupException}. Callers
 * requiring enrichers on multi-level expands should enable {@link
 * DefaultExpandParserContext.Builder#withUseLookupForLevelGreaterThanOne(boolean)}.
 */
public class ODataExpandToMongoAggregationPipelineParser {

  private static final Set<OlingoOperatorType> EXPAND_SUPPORTED_ENRICHER_OPERATOR_TYPES =
      Collections.unmodifiableSet(
          EnumSet.of(
              OlingoOperatorType.APPLY,
              OlingoOperatorType.SEARCH,
              OlingoOperatorType.FILTER,
              OlingoOperatorType.ORDERBY,
              OlingoOperatorType.SKIP,
              OlingoOperatorType.TOP,
              OlingoOperatorType.EXPAND,
              OlingoOperatorType.SELECT));

  /** Suffix for $graphLookup depth variable. */
  public static final String ODATA_GRAPHLOOKUP_STAGE_DEPTH_VARIABLE_SUFFIX =
      "_odata_graphlookup_depth_variable";

  // TODO Try to remove a need of this temporary array
  /** Suffix for temporary array used in $graphLookup processing. */
  public static final String ODATA_GRAPHLOOKUP_STAGE_TMP_ARRAY_SUFFIX =
      "_odata_graphlookup_tmp_array";

  public static final String ODATA_MERGING_STAGE_TMP_ARRAY_SUFFIX = "_odata_merge_tmp_array";
  public static final String ODATA_MERGING_STAGE_TMP_ROOT_DATA_PROPERTY_SUFFIX =
      "_odata_merge_tmp_rootdata";

  /**
   * Parses the given OData expand option into an expansion operator result using default context.
   * The returned result also exposes ordered nested operator results via {@link
   * ExpandOperatorResult#getNestedOperatorResults()}.
   *
   * @param expandOption the expand option to parse
   * @return the expansion operator result containing generated stages and nested operator results
   * @throws ExpressionVisitException if an error occurs during expression visiting
   * @throws ODataApplicationException if an error occurs during parsing
   * @throws CannotHandleExpandWithApplyByGraphLookupException if an expand item contains an inner
   *     $apply option and is configured to be handled by the $graphLookup stage
   */
  public ExpandOperatorResult parse(ExpandOption expandOption)
      throws ExpressionVisitException, ODataApplicationException {
    return parse(expandOption, DefaultExpandParserContext.builder().build());
  }

  /**
   * Parses the given OData expand option into an expansion operator result using provided context.
   * This parser supports translating nested system query options such as $filter, $orderby, $top,
   * $skip, $select, $search, and $apply inside the $expand operator into appropriate MongoDB
   * aggregation pipeline stages. The returned result populates {@link
   * ExpandOperatorResult#getNestedOperatorResults()} with the ordered nested operator results
   * corresponding to the generated pipeline stages.
   *
   * <p>Custom aggregation pipeline enrichers registered on {@code expandParserContext} execute
   * inside $lookup pipelines with a null {@link UriInfo}. When expand-applicable custom enrichers
   * are configured and an expand item is handled by $graphLookup, {@link
   * CannotHandleExpandWithCustomEnrichersByGraphLookupException} is thrown; enable {@code
   * useLookupForLevelGreaterThanOne} on the context when multi-level expands require enrichers.
   *
   * @param expandOption the expand option to parse
   * @param expandParserContext the expand parser context
   * @return the expansion operator result containing generated stages and nested operator results
   * @throws ExpressionVisitException if an error occurs during expression visiting
   * @throws ODataApplicationException if an error occurs during parsing
   * @throws CannotHandleExpandWithApplyByGraphLookupException if an expand item contains an inner
   *     $apply option and is configured to be handled by the $graphLookup stage
   * @throws CannotHandleExpandWithCustomEnrichersByGraphLookupException if expand-applicable custom
   *     aggregation pipeline enrichers are configured and an expand item is handled by the
   *     $graphLookup stage
   */
  public ExpandOperatorResult parse(
      ExpandOption expandOption, ExpandParserContext expandParserContext)
      throws ExpressionVisitException, ODataApplicationException {
    return parse(null, expandOption, expandParserContext);
  }

  /**
   * Parses the given OData expand option into an expansion operator result using the provided URI
   * info and context. This parser supports translating nested system query options such as $filter,
   * $orderby, $top, $skip, $select, $search, and $apply inside the $expand operator into
   * appropriate MongoDB aggregation pipeline stages, and invokes any matching custom aggregation
   * pipeline enrichers registered on {@code expandParserContext}.
   *
   * <p>Custom aggregation pipeline enrichers execute within $lookup inner pipelines with
   * expand-scoped enrichers overriding global enrichers per operator type and position. Because
   * $graphLookup stages do not support an inner document-level aggregation pipeline, configuring
   * expand-applicable enrichers when an expand item is handled by $graphLookup throws {@link
   * CannotHandleExpandWithCustomEnrichersByGraphLookupException}; callers requiring enrichers on
   * multi-level expands should enable {@code useLookupForLevelGreaterThanOne} on the context.
   *
   * @param uriInfo the parsed OData URI information passed to custom enrichers (may be null)
   * @param expandOption the expand option to parse
   * @param expandParserContext the expand parser context
   * @return the expansion operator result containing generated stages and nested operator results
   * @throws ExpressionVisitException if an error occurs during expression visiting
   * @throws ODataApplicationException if an error occurs during parsing
   * @throws CannotHandleExpandWithApplyByGraphLookupException if an expand item contains an inner
   *     $apply option and is configured to be handled by the $graphLookup stage
   * @throws CannotHandleExpandWithCustomEnrichersByGraphLookupException if expand-applicable custom
   *     aggregation pipeline enrichers are configured and an expand item is handled by the
   *     $graphLookup stage
   */
  public ExpandOperatorResult parse(
      UriInfo uriInfo, ExpandOption expandOption, ExpandParserContext expandParserContext)
      throws ExpressionVisitException, ODataApplicationException {
    return parse(uriInfo, expandOption, expandParserContext, (UrlParserMode) null);
  }

  /**
   * Parses the given OData expand option into an expansion operator result using the provided URI
   * info, context, and optional active {@link UrlParserMode} propagated to custom aggregation
   * pipeline enrichers.
   *
   * @param uriInfo the parsed OData URI information passed to custom enrichers (may be null)
   * @param expandOption the expand option to parse
   * @param expandParserContext the expand parser context
   * @param urlParserMode the active URL parser mode when invoked from UrlParser (may be null)
   * @return the expansion operator result containing generated stages and nested operator results
   * @throws ExpressionVisitException if an error occurs during expression visiting
   * @throws ODataApplicationException if an error occurs during parsing
   * @throws CannotHandleExpandWithApplyByGraphLookupException if an expand item contains an inner
   *     $apply option and is configured to be handled by the $graphLookup stage
   * @throws CannotHandleExpandWithCustomEnrichersByGraphLookupException if expand-applicable custom
   *     aggregation pipeline enrichers are configured and an expand item is handled by the
   *     $graphLookup stage
   */
  public ExpandOperatorResult parse(
      UriInfo uriInfo,
      ExpandOption expandOption,
      ExpandParserContext expandParserContext,
      UrlParserMode urlParserMode)
      throws ExpressionVisitException, ODataApplicationException {
    List<Bson> stageObjects = new ArrayList<>();
    Map<String, ExpandElement> expandElements = new HashMap<>();
    Set<UsedNavigationProperty> usedNavigationProperties = new LinkedHashSet<>();
    List<OlingoOperatorResult> nestedOperatorResults = new ArrayList<>();
    for (ExpandItem eOption : expandOption.getExpandItems()) {
      List<OlingoOperatorResult> itemResults =
          prepareOperatorResultsForExpandItem(
              uriInfo,
              eOption,
              expandParserContext,
              urlParserMode,
              expandElements,
              usedNavigationProperties);
      nestedOperatorResults.addAll(itemResults);
      for (OlingoOperatorResult itemResult : itemResults) {
        stageObjects.addAll(itemResult.getStageObjects());
      }
    }
    return new DefaultExpandOperatorResult(
        stageObjects,
        expandElements,
        new ArrayList<>(usedNavigationProperties),
        nestedOperatorResults);
  }

  private ExpandOperatorResult parse(
      UriInfo uriInfo,
      ExpandOption expandOption,
      ExpandParserContext expandParserContext,
      ParserExpandItemContext parserExpandItemContext)
      throws ExpressionVisitException, ODataApplicationException {
    List<Bson> stageObjects = new ArrayList<>();
    Map<String, ExpandElement> expandElements = new HashMap<>();
    Set<UsedNavigationProperty> usedNavigationProperties = new LinkedHashSet<>();
    List<OlingoOperatorResult> nestedOperatorResults = new ArrayList<>();
    for (ExpandItem eOption : expandOption.getExpandItems()) {
      if (parserExpandItemContext.getParentApplyOperatorResult() != null
          && parserExpandItemContext.getParentApplyOperatorResult().isDocumentShapeRedefined()) {
        String navPropName =
            ((UriResourceNavigation)
                    eOption
                        .getResourcePath()
                        .getUriResourceParts()
                        .get(eOption.getResourcePath().getUriResourceParts().size() - 1))
                .getProperty()
                .getName();

        String currentSourceFullTypeName =
            getCurrentSourceFullTypeName(eOption, parserExpandItemContext);
        EdmMongoContextFacade sourceResolver =
            expandParserContext.getEDMTypeMapping() != null && currentSourceFullTypeName != null
                ? expandParserContext.getEDMTypeMapping().get(currentSourceFullTypeName)
                : null;
        if (sourceResolver == null
            && (currentSourceFullTypeName == null
                || currentSourceFullTypeName.equals(
                    expandParserContext.getRootEdmEntityTypeName()))) {
          sourceResolver = expandParserContext.getRootEdmMongoContextFacade();
        }
        String mongoProperty = navPropName;
        if (sourceResolver != null) {
          mongoProperty = sourceResolver.resolveMongoPathForEDMPath(navPropName).getMongoPath();
        }
        if (!parserExpandItemContext
            .getParentApplyOperatorResult()
            .getWrittenMongoDocumentProperties()
            .contains(mongoProperty)) {
          String currentPath =
              parserExpandItemContext.getCurrentEdmPath() == null
                  ? navPropName
                  : parserExpandItemContext.getCurrentEdmPath() + "." + navPropName;
          if (expandParserContext.isIgnoreGloballyMissingNavigationProperty()
              || expandParserContext
                  .getIgnoreForSpecificExpandElementMissingNavigationProperty()
                  .contains(currentPath)) {
            continue;
          }
          throw new MissingNavigationPropertyExpandException(
              currentPath,
              navPropName,
              "the " + mongoProperty + " property does not exist in the reshaped result");
        }
      }
      List<OlingoOperatorResult> itemResults =
          prepareOperatorResultsForExpandItem(
              uriInfo,
              eOption,
              expandParserContext,
              parserExpandItemContext,
              expandElements,
              usedNavigationProperties);
      nestedOperatorResults.addAll(itemResults);
      for (OlingoOperatorResult itemResult : itemResults) {
        stageObjects.addAll(itemResult.getStageObjects());
      }
    }
    return new DefaultExpandOperatorResult(
        stageObjects,
        expandElements,
        new ArrayList<>(usedNavigationProperties),
        nestedOperatorResults);
  }

  private List<OlingoOperatorResult> prepareOperatorResultsForExpandItem(
      UriInfo uriInfo,
      ExpandItem eOption,
      ExpandParserContext expandParserContext,
      UrlParserMode urlParserMode,
      Map<String, ExpandElement> expandElements,
      Set<UsedNavigationProperty> usedNavigationProperties)
      throws ExpressionVisitException, ODataApplicationException {
    return prepareOperatorResultsForExpandItem(
        uriInfo,
        eOption,
        expandParserContext,
        new ParserExpandItemContext(
            null,
            null,
            false,
            Collections.emptyMap(),
            1,
            null,
            expandParserContext.getRootEdmEntityTypeName(),
            null,
            urlParserMode),
        expandElements,
        usedNavigationProperties);
  }

  private List<OlingoOperatorResult> prepareOperatorResultsForExpandItem(
      UriInfo uriInfo,
      ExpandItem eOption,
      ExpandParserContext expandParserContext,
      ParserExpandItemContext parserExpandItemContext,
      Map<String, ExpandElement> expandElements,
      Set<UsedNavigationProperty> usedNavigationProperties)
      throws ExpressionVisitException, ODataApplicationException {
    UriResource lastResource =
        eOption
            .getResourcePath()
            .getUriResourceParts()
            .get(eOption.getResourcePath().getUriResourceParts().size() - 1);
    if (!(lastResource instanceof UriResourceNavigation)) {
      return List.of();
    }
    EdmNavigationProperty navProp = ((UriResourceNavigation) lastResource).getProperty();

    int currentLevel = parserExpandItemContext.getCurrentNestedLevel();
    String currentPath =
        parserExpandItemContext.getCurrentEdmPath() == null
            ? navProp.getName()
            : parserExpandItemContext.getCurrentEdmPath() + "." + navProp.getName();

    Integer maxAllowed = expandParserContext.getMaxAllowedNestedExpandLevel();
    if (maxAllowed != null && currentLevel > maxAllowed) {
      throw new NestedExpandLevelExceededException(currentPath, currentLevel, maxAllowed);
    }

    int currentLevelsOptionValue = 1;
    if (eOption.getLevelsOption() != null && !eOption.getLevelsOption().isMax()) {
      currentLevelsOptionValue = eOption.getLevelsOption().getValue();
    } else if (eOption.getLevelsOption() != null && eOption.getLevelsOption().isMax()) {
      currentLevelsOptionValue = expandParserContext.getMaxLevel();
    }

    int accumulatedLevel =
        parserExpandItemContext.getAccumulatedLevels().getOrDefault(navProp.getName(), 0);
    int totalLevel = accumulatedLevel + currentLevelsOptionValue;

    if (totalLevel > expandParserContext.getMaxLevel()) {
      if (expandParserContext.isThrowExceptionOnExpandLevelsExceeded()) {
        throw new ExpandLevelExceededException(
            navProp.getName(), totalLevel, expandParserContext.getMaxLevel());
      }
    }

    Map<String, Integer> newAccumulatedLevels =
        new HashMap<>(parserExpandItemContext.getAccumulatedLevels());
    newAccumulatedLevels.put(navProp.getName(), totalLevel);

    EdmEntityType targetEntityType = (EdmEntityType) navProp.getType();
    String targetFullTypeName = targetEntityType.getNamespace() + "." + targetEntityType.getName();

    EdmMongoContextFacade targetResolver =
        expandParserContext.getEDMTypeMapping() != null
            ? expandParserContext.getEDMTypeMapping().get(targetFullTypeName)
            : null;

    String edmStartWith = null;
    String edmConnectFrom = null;
    String edmConnectTo = null;

    List<EdmReferentialConstraint> referentialConstraints = navProp.getReferentialConstraints();
    if (referentialConstraints.isEmpty() && navProp.getPartner() != null) {
      referentialConstraints = navProp.getPartner().getReferentialConstraints();
      if (!referentialConstraints.isEmpty()) {
        EdmReferentialConstraint constraint = referentialConstraints.get(0);
        edmStartWith = constraint.getReferencedPropertyName();
        edmConnectFrom = constraint.getReferencedPropertyName();
        edmConnectTo = constraint.getPropertyName();
      }
    } else if (!referentialConstraints.isEmpty()) {
      EdmReferentialConstraint constraint = referentialConstraints.get(0);
      edmStartWith = constraint.getPropertyName();
      edmConnectFrom = constraint.getPropertyName();
      edmConnectTo = constraint.getReferencedPropertyName();
    }

    if (edmConnectFrom != null && edmConnectTo != null) {
      String currentSourceFullTypeName =
          getCurrentSourceFullTypeName(eOption, parserExpandItemContext);

      EdmMongoContextFacade sourceResolver =
          expandParserContext.getEDMTypeMapping() != null && currentSourceFullTypeName != null
              ? expandParserContext.getEDMTypeMapping().get(currentSourceFullTypeName)
              : null;
      if (sourceResolver == null
          && (currentSourceFullTypeName == null
              || currentSourceFullTypeName.equals(
                  expandParserContext.getRootEdmEntityTypeName()))) {
        sourceResolver = expandParserContext.getRootEdmMongoContextFacade();
      }

      String mongoStartWith = edmStartWith;
      String mongoConnectFrom = edmConnectFrom;
      String mongoConnectTo = edmConnectTo;

      if (sourceResolver != null) {
        mongoStartWith = sourceResolver.resolveMongoPathForEDMPath(edmStartWith).getMongoPath();
        mongoConnectFrom = sourceResolver.resolveMongoPathForEDMPath(edmConnectFrom).getMongoPath();
      }

      if (targetResolver != null) {
        mongoConnectTo = targetResolver.resolveMongoPathForEDMPath(edmConnectTo).getMongoPath();
      }

      String mongoCollectionName =
          expandParserContext
              .getEDMTablesToMongoDBCollections()
              .get(new KeyValue<>(targetEntityType.getNamespace(), targetEntityType.getName()));

      String targetCollection =
          mongoCollectionName == null
              ? targetEntityType.getFullQualifiedName().getFullQualifiedNameAsString()
              : mongoCollectionName;

      boolean isGraphLookupStage =
          eOption.getLevelsOption() != null
              && (eOption.getLevelsOption().isMax() || eOption.getLevelsOption().getValue() > 1)
              && !expandParserContext.isUseLookupForLevelGreaterThanOne();
      if (isGraphLookupStage && eOption.getApplyOption() != null) {
        throw new CannotHandleExpandWithApplyByGraphLookupException(currentPath);
      }

      com.github.starnowski.jamolingo.core.operators.apply.ApplyOperatorResult applyOperatorResult =
          null;
      if (eOption.getApplyOption() != null) {
        ApplySearchToMongoPipelineParser resolvedApplySearchParser =
            resolveApplySearchParser(expandParserContext, currentPath, targetEntityType);
        ApplySearchToMongoPipelineParser applySearchParser =
            context -> {
              if (resolvedApplySearchParser != null) {
                try {
                  return resolvedApplySearchParser.parse(context);
                } catch (IllegalArgumentException ex) {
                  if (!context.isFirstApplyItem()) {
                    ODataSearchToMongoAtlasSearchLookupParser lookupSearchParser =
                        resolveLookupSearchParser(
                            expandParserContext, currentPath, targetEntityType);
                    if (lookupSearchParser != null) {
                      return new ODataApplyToMongoAtlasSearchPipelineParser(
                              null, lookupSearchParser)
                          .parse(context);
                    }
                  }
                  throw new SearchNotEnabledForNavigationPathExpandException(currentPath);
                }
              }
              if (context.isFirstApplyItem()) {
                ODataSearchToMongoAtlasSearchParser searchParser =
                    resolveSearchParser(expandParserContext, currentPath, targetEntityType);
                if (searchParser == null) {
                  throw new SearchNotEnabledForNavigationPathExpandException(currentPath);
                }
                return new ODataApplyToMongoAtlasSearchPipelineParser(searchParser).parse(context);
              } else {
                ODataSearchToMongoAtlasSearchLookupParser lookupSearchParser =
                    resolveLookupSearchParser(expandParserContext, currentPath, targetEntityType);
                if (lookupSearchParser == null) {
                  throw new SearchNotEnabledForNavigationPathExpandException(currentPath);
                }
                return new ODataApplyToMongoAtlasSearchPipelineParser(null, lookupSearchParser)
                    .parse(context);
              }
            };
        ODataApplyToMongoAggregationPipelineParser applyParser =
            new ODataApplyToMongoAggregationPipelineParser(applySearchParser);
        EdmMongoContextFacade facade =
            targetResolver == null
                ? DefaultEdmMongoContextFacade.builder()
                    .withEntityPropertiesMongoPathContext(null)
                    .build()
                : targetResolver;
        applyOperatorResult = applyParser.parse(eOption.getApplyOption(), facade);

        if (applyOperatorResult != null && applyOperatorResult.isDocumentShapeRedefined()) {
          if (!expandParserContext.isIgnoreGloballyMissingProperty()
              && !expandParserContext
                  .getIgnoreForSpecificExpandElementMissingProperty()
                  .contains(currentPath)) {

            List<String> writtenProps = applyOperatorResult.getWrittenMongoDocumentProperties();

            if (eOption.getFilterOption() != null) {
              ODataFilterToMongoMatchParser p = new ODataFilterToMongoMatchParser();
              com.github.starnowski.jamolingo.core.operators.filter.FilterOperatorResult r =
                  p.parse(eOption.getFilterOption(), facade);
              for (String prop : r.getUsedMongoDocumentProperties()) {
                if (!writtenProps.contains(prop)) {
                  throw new MissingPropertyExpandException(
                      currentPath,
                      prop,
                      "the " + prop + " property does not exist in the reshaped result");
                }
              }
            }

            if (eOption.getOrderByOption() != null) {
              OdataOrderByToMongoSortParser p = new OdataOrderByToMongoSortParser();
              OrderByOperatorResult r = p.parse(eOption.getOrderByOption(), facade);
              for (String prop : r.getUsedMongoDocumentProperties()) {
                if (!writtenProps.contains(prop)) {
                  throw new MissingPropertyExpandException(
                      currentPath,
                      prop,
                      "the " + prop + " property does not exist in the reshaped result");
                }
              }
            }

            if (eOption.getSelectOption() != null) {
              OdataSelectToMongoProjectParser p = new OdataSelectToMongoProjectParser();
              SelectOperatorOptionsForMapOperator r =
                  p.computeValueForMapOperator(
                      eOption.getSelectOption(),
                      facade,
                      DefaultOdataSelectToMongoProjectParserContext.builder().build());
              if (!r.isWildCard()) {
                for (String prop : r.getRequestedFields()) {
                  if (!writtenProps.contains(prop)) {
                    throw new MissingPropertyExpandException(
                        currentPath,
                        prop,
                        "the " + prop + " property does not exist in the reshaped result");
                  }
                }
              }
            }
          }
        }
      }

      List<OlingoOperatorResult> operatorResults = new ArrayList<>();

      String relativeEdmPath =
          NavigationPropertyExtractor.extractPath(eOption.getResourcePath(), "/");
      if (relativeEdmPath.isEmpty()) {
        relativeEdmPath = navProp.getName();
      }
      String currentEdmPathSlash =
          parserExpandItemContext.getCurrentEdmPath() == null
              ? relativeEdmPath
              : parserExpandItemContext.getCurrentEdmPath().replace(".", "/")
                  + "/"
                  + relativeEdmPath;
      String currentMongoPathDot = currentEdmPathSlash.replace("/", ".");

      usedNavigationProperties.add(
          UsedNavigationProperty.builder()
              .withEdmPath(currentEdmPathSlash)
              .withMongoPath(currentMongoPathDot)
              .withEdmPropertyName(navProp.getName())
              .withEdmEntityFullName(targetFullTypeName)
              .withCollection(navProp.isCollection())
              .withLocalKeyProperty(mongoStartWith)
              .withForeignKeyProperty(mongoConnectTo)
              .build());

      EdmMongoContextFacade targetFacade =
          targetResolver == null
              ? DefaultEdmMongoContextFacade.builder()
                  .withEntityPropertiesMongoPathContext(null)
                  .build()
              : targetResolver;

      if (applyOperatorResult != null
          && applyOperatorResult.getUsedNavigationProperties() != null) {
        usedNavigationProperties.addAll(
            prefixUsedNavigationProperties(
                applyOperatorResult.getUsedNavigationProperties(),
                currentEdmPathSlash,
                currentMongoPathDot));
      }
      if (eOption.getFilterOption() != null) {
        ODataFilterToMongoMatchParser filterParserForNav = new ODataFilterToMongoMatchParser();
        usedNavigationProperties.addAll(
            prefixUsedNavigationProperties(
                filterParserForNav
                    .parse(eOption.getFilterOption(), targetFacade)
                    .getUsedNavigationProperties(),
                currentEdmPathSlash,
                currentMongoPathDot));
      }
      if (eOption.getOrderByOption() != null) {
        OdataOrderByToMongoSortParser orderByParserForNav = new OdataOrderByToMongoSortParser();
        usedNavigationProperties.addAll(
            prefixUsedNavigationProperties(
                orderByParserForNav
                    .parse(eOption.getOrderByOption(), targetFacade)
                    .getUsedNavigationProperties(),
                currentEdmPathSlash,
                currentMongoPathDot));
      }
      if (eOption.getSelectOption() != null) {
        OdataSelectToMongoProjectParser selectParserForNav = new OdataSelectToMongoProjectParser();
        usedNavigationProperties.addAll(
            prefixUsedNavigationProperties(
                selectParserForNav
                    .parse(eOption.getSelectOption(), targetFacade)
                    .getUsedNavigationProperties(),
                currentEdmPathSlash,
                currentMongoPathDot));
      }

      String navPropertyWithRootPrefix =
          parserExpandItemContext.getRoot() == null
              ? navProp.getName()
              : parserExpandItemContext.getRoot() + "." + navProp.getName();
      String lookupMongoStartWith =
          parserExpandItemContext.getRoot() == null
              ? mongoStartWith
              : parserExpandItemContext.getRoot() + "." + mongoStartWith;
      if (eOption.getLevelsOption() != null
          && (eOption.getLevelsOption().isMax() || eOption.getLevelsOption().getValue() > 1)
          && !expandParserContext.isUseLookupForLevelGreaterThanOne()) {
        if (eOption.getSearchOption() != null) {
          throw new SearchNotEnabledForNavigationPathExpandException(currentPath);
        }
        if (eOption.getApplyOption() != null) {
          throw new CannotHandleExpandWithApplyByGraphLookupException(currentPath);
        }
        if (hasCustomEnrichers(expandParserContext)) {
          throw new CannotHandleExpandWithCustomEnrichersByGraphLookupException(currentPath);
        }
        // TODO Add default behaviour when $level value is larger than max then thrown an exception
        // TODO Add custom behaviour when $level value is larger than max then set the $level value
        // with the max value, required setting in the ExpandParserContext option
        // Adding $graphLookup
        Document graphLookup = new Document();
        Document graphLookupInnerObject =
            new Document()
                .append("from", targetCollection)
                .append("startWith", "$" + lookupMongoStartWith)
                .append("connectFromField", mongoConnectFrom)
                .append("connectToField", mongoConnectTo)
                .append(
                    "maxDepth",
                    translateODataExpandLevelsToGraphLookupMaxDepth(
                        eOption, expandParserContext, navPropertyWithRootPrefix))
                .append("as", navPropertyWithRootPrefix);
        String depthVariable = navProp.getName() + ODATA_GRAPHLOOKUP_STAGE_DEPTH_VARIABLE_SUFFIX;
        EdmMongoContextFacade facade =
            targetResolver == null
                ? DefaultEdmMongoContextFacade.builder()
                    .withEntityPropertiesMongoPathContext(null)
                    .build()
                : targetResolver;
        if (eOption.getFilterOption() != null) {
          ODataFilterToMongoMatchParser oDataFilterToMongoMatchParser =
              new ODataFilterToMongoMatchParser();
          graphLookupInnerObject.append(
              "restrictSearchWithMatch",
              oDataFilterToMongoMatchParser
                  .parseQueryObject(eOption.getFilterOption(), facade)
                  .getQueryObject());
        }
        graphLookupInnerObject.append("depthField", depthVariable);
        graphLookup.append("$graphLookup", graphLookupInnerObject);
        operatorResults.add(expandNestedStage(graphLookup));
        boolean removeDepthProperty = !expandParserContext.propagateGraphLookUpJoinKeys();
        if (eOption.getFilterOption() != null) {
          operatorResults.add(
              expandNestedStage(
                  prepareReduceStageThatRemovesOrphansFromGraphLookupStage(
                      navPropertyWithRootPrefix, depthVariable, mongoConnectTo, mongoConnectFrom)));
        }

        Document sortDocument = null;
        if (eOption.getOrderByOption() != null) {
          OdataOrderByToMongoSortParser odataOrderByToMongoSortParser =
              new OdataOrderByToMongoSortParser();

          OrderByOperatorResult orderByResult =
              odataOrderByToMongoSortParser.parse(
                  eOption.getOrderByOption(),
                  facade,
                  DefaultOdataOrderByToMongoSortParserContext.builder()
                      .withPrependedSortProperties(
                          Arrays.asList(new SortProperty(depthVariable, false)))
                      .build());
          // TODO Add the first sort property as "navPropertyWithRootPrefix + "." + depthVariable"
          // with asc
          sortDocument =
              (Document) ((Document) orderByResult.getStageObjects().get(0)).get("$sort");
          Document sortArrayStage =
              new Document(
                  "$set",
                  new Document(
                      navPropertyWithRootPrefix,
                      new Document(
                          "$sortArray",
                          new Document("input", "$" + navPropertyWithRootPrefix)
                              .append("sortBy", sortDocument))));
          operatorResults.add(
              expandNestedStage(sortArrayStage, Collections.singletonList(orderByResult)));
        }
        if (eOption.getTopOption() != null || eOption.getSkipOption() != null) {
          operatorResults.add(
              expandNestedStage(
                  prepareArrayWithChildrenArrayGroupByParentAndLevel(
                      navPropertyWithRootPrefix,
                      navProp.getName(),
                      depthVariable,
                      mongoConnectTo,
                      mongoConnectFrom)));
          if (eOption.getOrderByOption() != null) {
            operatorResults.add(
                expandNestedStage(
                    prepareArrayWithSortedChildrenArray(
                        navPropertyWithRootPrefix, navProp.getName(), sortDocument)));
          }
          operatorResults.add(
              expandNestedStage(
                  prepareArrayWithSkippedAndLimitedChildrenArray(
                      navPropertyWithRootPrefix,
                      navProp.getName(),
                      eOption.getSkipOption() == null ? null : eOption.getSkipOption().getValue(),
                      eOption.getTopOption() == null ? null : eOption.getTopOption().getValue())));
          operatorResults.add(
              expandNestedStage(
                  prepareFlatterArrayBasedOnChildrenArray(
                      navPropertyWithRootPrefix, navProp.getName())));
          operatorResults.add(
              expandNestedStage(
                  new Document(
                      "$set",
                      new Document(
                          navPropertyWithRootPrefix,
                          "$"
                              + navPropertyWithRootPrefix
                              + ODATA_GRAPHLOOKUP_STAGE_TMP_ARRAY_SUFFIX))));
          operatorResults.add(
              expandNestedStage(
                  prepareReduceStageThatRemovesOrphansFromGraphLookupStage(
                      navPropertyWithRootPrefix, depthVariable, mongoConnectTo, mongoConnectFrom)));

          operatorResults.add(
              expandNestedStage(
                  new Document(
                      "$unset",
                      navPropertyWithRootPrefix + ODATA_GRAPHLOOKUP_STAGE_TMP_ARRAY_SUFFIX)));
        }
        SelectOperatorOptionsForMapOperator selectResult = null;
        if (eOption.getSelectOption() != null) {
          // TODO check if element does not have nested $expand, if yes then check if potential
          // excluded property would not be
          // TODO a foreign key for external collection
          // TODO In such case we would have to add the foreign property to include and after
          // processing the nested $expand
          // TODO remove it
          OdataSelectToMongoProjectParser odataSelectToMongoProjectParser =
              new OdataSelectToMongoProjectParser();
          DefaultOdataSelectToMongoProjectParserContext.Builder
              odataSelectToMongoProjectParserContextBuilder =
                  DefaultOdataSelectToMongoProjectParserContext.builder();
          if (expandParserContext.propagateGraphLookUpJoinKeys()) {
            odataSelectToMongoProjectParserContextBuilder.appendAdditionalFields(
                Set.of(mongoConnectFrom, mongoConnectTo));
          }
          selectResult =
              odataSelectToMongoProjectParser.computeValueForMapOperator(
                  eOption.getSelectOption(),
                  facade,
                  odataSelectToMongoProjectParserContextBuilder.build());
          // TODO create object that returns select properties for graphLookup
          // TODO It should return the SelectOperatorResult operator that should be applied instead
          // of just the fields names
          // TODO Create helper component that combine selected fields from the SelectOperatorResult
          // collection

          operatorResults.add(
              expandNestedStage(
                  prepareArrayWithSelectedProperties(navPropertyWithRootPrefix, selectResult)));
        }
        if (removeDepthProperty) {
          // Removing the "depthVariable" property from results
          operatorResults.add(
              expandNestedStage(
                  new Document("$unset", navPropertyWithRootPrefix + "." + depthVariable)));
        }
        Map<String, ExpandElement> nestedElements = null;
        if (eOption.getExpandOption() != null) {
          operatorResults.add(
              expandNestedStage(
                  new Document(
                      "$unwind",
                      new Document("path", "$" + navPropertyWithRootPrefix)
                          .append("preserveNullAndEmptyArrays", true))));
          Set<String> newIdProperties = new HashSet<>(parserExpandItemContext.getIdProperties());
          newIdProperties.add(lookupMongoStartWith);
          ExpandOperatorResult nestedExpandResult = null;
          try {
            nestedExpandResult =
                parse(
                    uriInfo,
                    eOption.getExpandOption(),
                    expandParserContext,
                    new ParserExpandItemContext(
                        navPropertyWithRootPrefix,
                        newIdProperties,
                        true,
                        newAccumulatedLevels,
                        currentLevel + 1,
                        currentPath,
                        targetFullTypeName,
                        applyOperatorResult,
                        parserExpandItemContext.getUrlParserMode()));
          } catch (ExpandLevelExceededException e) {
            String path = e.getEdmPath();
            if (!navProp.getName().equals(path)) {
              path = navProp.getName() + "." + path;
            }
            throw new ExpandLevelExceededException(path, e.getRequestedLevel(), e.getMaxLevel());
          }
          nestedElements = nestedExpandResult.getExpandElements();
          if (nestedExpandResult.getUsedNavigationProperties() != null) {
            usedNavigationProperties.addAll(nestedExpandResult.getUsedNavigationProperties());
          }
          if (!nestedExpandResult.getStageObjects().isEmpty()) {
            operatorResults.add(nestedExpandResult);
          }
          operatorResults.add(
              expandNestedStage(
                  prepareCleanUpStageForSingleObjectProperty(navPropertyWithRootPrefix)));
          for (Bson mergeStage :
              prepareMergingDocumentStages(navPropertyWithRootPrefix, newIdProperties)) {
            operatorResults.add(expandNestedStage(mergeStage));
          }
          // TODO group if nav is collection

          // TODO Remove properties that were foreign keys

        }

        int levelValue = 1;
        boolean maxLevelRequest = false;
        if (eOption.getLevelsOption() != null) {
          maxLevelRequest = eOption.getLevelsOption().isMax();
          levelValue =
              maxLevelRequest
                  ? expandParserContext.getMaxLevel()
                  : eOption.getLevelsOption().getValue();
        }
        // TODO add clean-up property
        GraphLookUpCleanUpInfo graphLookUpCleanUpInfo = null;
        if (selectResult != null) {
          // TODO
          graphLookUpCleanUpInfo =
              GraphLookUpCleanUpInfo.builder()
                  .withRemoveLocalKeyProperty(
                      !(selectResult.isWildCard()
                          || selectResult.getRequestedFields().contains(mongoStartWith)))
                  .withRemoveForeignKeyProperty(
                      !(selectResult.isWildCard()
                          || selectResult.getRequestedFields().contains(mongoConnectTo)))
                  .build();
        }
        expandElements.put(
            navProp.getName(),
            ExpandElement.builder()
                .withEdmPath(navProp.getName())
                .withMongoPath(navProp.getName())
                .withFetchType(FetchType.GRAPHLOOKUP)
                .withLevel(levelValue)
                .withMaxLevelRequest(maxLevelRequest)
                .withLocalKeyProperty(mongoStartWith)
                .withForeignKeyProperty(mongoConnectTo)
                .withForeignCollection(targetCollection)
                .withEdmEntityFullName(targetFullTypeName)
                .withCollection(navProp.isCollection())
                .withDepthVariableName(depthVariable)
                .withExpandElements(nestedElements)
                .withGraphLookUpCleanUpInfo(graphLookUpCleanUpInfo)
                .build());
        return operatorResults;
      } else {
        Map<String, ExpandElement> nestedElements = null;
        ExpandOperatorResult nestedExpandResult = null;
        if (eOption.getExpandOption() != null) {
          try {
            nestedExpandResult =
                parse(
                    uriInfo,
                    eOption.getExpandOption(),
                    expandParserContext,
                    new ParserExpandItemContext(
                        null,
                        null,
                        false,
                        newAccumulatedLevels,
                        currentLevel + 1,
                        currentPath,
                        targetFullTypeName,
                        applyOperatorResult,
                        parserExpandItemContext.getUrlParserMode()));
          } catch (ExpandLevelExceededException e) {
            String path = e.getEdmPath();
            if (!navProp.getName().equals(path)) {
              path = navProp.getName() + "." + path;
            }
            throw new ExpandLevelExceededException(path, e.getRequestedLevel(), e.getMaxLevel());
          }
          nestedElements = nestedExpandResult.getExpandElements();
          if (nestedExpandResult.getUsedNavigationProperties() != null) {
            usedNavigationProperties.addAll(nestedExpandResult.getUsedNavigationProperties());
          }
        }

        if (eOption.getLevelsOption() != null
            && (eOption.getLevelsOption().isMax() || eOption.getLevelsOption().getValue() > 1)) {
          int maxDepth =
              translateODataExpandLevelsToGraphLookupMaxDepth(
                  eOption, expandParserContext, navPropertyWithRootPrefix);
          operatorResults.addAll(
              prepareLookUpStage(
                  uriInfo,
                  targetCollection,
                  lookupMongoStartWith,
                  mongoConnectTo,
                  eOption,
                  expandParserContext,
                  parserExpandItemContext,
                  navPropertyWithRootPrefix,
                  navProp,
                  1,
                  maxDepth + 1,
                  nestedExpandResult,
                  targetResolver,
                  applyOperatorResult));
        } else {
          operatorResults.addAll(
              prepareLookUpStage(
                  uriInfo,
                  targetCollection,
                  lookupMongoStartWith,
                  mongoConnectTo,
                  eOption,
                  expandParserContext,
                  parserExpandItemContext,
                  navPropertyWithRootPrefix,
                  navProp,
                  1,
                  1,
                  nestedExpandResult,
                  targetResolver,
                  applyOperatorResult));
        }

        int levelValue = 1;
        boolean maxLevelRequest = false;
        if (eOption.getLevelsOption() != null) {
          maxLevelRequest = eOption.getLevelsOption().isMax();
          levelValue =
              maxLevelRequest
                  ? expandParserContext.getMaxLevel()
                  : eOption.getLevelsOption().getValue();
        }
        expandElements.put(
            navProp.getName(),
            ExpandElement.builder()
                .withEdmPath(navProp.getName())
                .withMongoPath(navProp.getName())
                .withFetchType(FetchType.LOOKUP)
                .withLevel(levelValue)
                .withMaxLevelRequest(maxLevelRequest)
                .withLocalKeyProperty(mongoStartWith)
                .withForeignKeyProperty(mongoConnectTo)
                .withForeignCollection(targetCollection)
                .withEdmEntityFullName(targetFullTypeName)
                .withCollection(navProp.isCollection())
                .withDepthVariableName(null)
                .withExpandElements(nestedElements)
                .build());

        return operatorResults;
      }
    }
    return List.of();
  }

  private static List<UsedNavigationProperty> prefixUsedNavigationProperties(
      List<UsedNavigationProperty> properties, String edmPrefix, String mongoPrefix) {
    if (properties == null || properties.isEmpty()) {
      return Collections.emptyList();
    }
    List<UsedNavigationProperty> prefixed = new ArrayList<>(properties.size());
    for (UsedNavigationProperty prop : properties) {
      prefixed.add(
          UsedNavigationProperty.builder()
              .withUsedNavigationProperty(prop)
              .withEdmPath(
                  edmPrefix == null || edmPrefix.isEmpty()
                      ? prop.getEdmPath()
                      : edmPrefix + "/" + prop.getEdmPath())
              .withMongoPath(
                  mongoPrefix == null || mongoPrefix.isEmpty()
                      ? prop.getMongoPath()
                      : mongoPrefix + "." + prop.getMongoPath())
              .build());
    }
    return prefixed;
  }

  private static String getCurrentSourceFullTypeName(
      ExpandItem eOption, ParserExpandItemContext parserExpandItemContext) {
    String currentSourceFullTypeName;
    int resourcePartsSize = eOption.getResourcePath().getUriResourceParts().size();
    if (resourcePartsSize > 1) {
      UriResource previousResource =
          eOption.getResourcePath().getUriResourceParts().get(resourcePartsSize - 2);
      if (previousResource instanceof org.apache.olingo.server.api.uri.UriResourcePartTyped) {
        org.apache.olingo.commons.api.edm.EdmType previousType =
            ((org.apache.olingo.server.api.uri.UriResourcePartTyped) previousResource).getType();
        currentSourceFullTypeName = previousType.getNamespace() + "." + previousType.getName();
      } else {
        currentSourceFullTypeName = parserExpandItemContext.getSourceFullTypeName();
      }
    } else {
      currentSourceFullTypeName = parserExpandItemContext.getSourceFullTypeName();
    }
    return currentSourceFullTypeName;
  }

  private ODataSearchToMongoAtlasSearchParser resolveSearchParser(
      ExpandParserContext expandParserContext, String currentPath, EdmEntityType targetEntityType) {
    if (expandParserContext.getNavigationPropertySearchParsers() != null
        && expandParserContext.getNavigationPropertySearchParsers().containsKey(currentPath)) {
      return expandParserContext.getNavigationPropertySearchParsers().get(currentPath);
    }
    if (expandParserContext.getEdmTablesToSearchParsers() != null && targetEntityType != null) {
      KeyValue<String, String> typeKey =
          new KeyValue<>(targetEntityType.getNamespace(), targetEntityType.getName());
      if (expandParserContext.getEdmTablesToSearchParsers().containsKey(typeKey)) {
        return expandParserContext.getEdmTablesToSearchParsers().get(typeKey);
      }
    }
    return expandParserContext.getGlobalSearchParser();
  }

  private ApplySearchToMongoPipelineParser resolveApplySearchParser(
      ExpandParserContext expandParserContext, String currentPath, EdmEntityType targetEntityType) {
    if (expandParserContext.getNavigationPropertyApplySearchParsers() != null
        && expandParserContext.getNavigationPropertyApplySearchParsers().containsKey(currentPath)) {
      return expandParserContext.getNavigationPropertyApplySearchParsers().get(currentPath);
    }
    if (expandParserContext.getEdmTablesToApplySearchParsers() != null
        && targetEntityType != null) {
      KeyValue<String, String> typeKey =
          new KeyValue<>(targetEntityType.getNamespace(), targetEntityType.getName());
      if (expandParserContext.getEdmTablesToApplySearchParsers().containsKey(typeKey)) {
        return expandParserContext.getEdmTablesToApplySearchParsers().get(typeKey);
      }
    }
    return expandParserContext.getGlobalApplySearchParser();
  }

  private ODataSearchToMongoAtlasSearchLookupParser resolveLookupSearchParser(
      ExpandParserContext expandParserContext, String currentPath, EdmEntityType targetEntityType) {
    if (expandParserContext.getNavigationPropertyLookupSearchParsers() != null
        && expandParserContext
            .getNavigationPropertyLookupSearchParsers()
            .containsKey(currentPath)) {
      return expandParserContext.getNavigationPropertyLookupSearchParsers().get(currentPath);
    }
    if (expandParserContext.getEdmTablesToLookupSearchParsers() != null
        && targetEntityType != null) {
      KeyValue<String, String> typeKey =
          new KeyValue<>(targetEntityType.getNamespace(), targetEntityType.getName());
      if (expandParserContext.getEdmTablesToLookupSearchParsers().containsKey(typeKey)) {
        return expandParserContext.getEdmTablesToLookupSearchParsers().get(typeKey);
      }
    }
    return expandParserContext.getGlobalLookupSearchParser();
  }

  private static DefaultExpandNestedStageResult expandNestedStage(Bson stage) {
    return DefaultExpandNestedStageResult.builder()
        .withStageObjects(Collections.singletonList(stage))
        .build();
  }

  private static DefaultExpandNestedStageResult expandNestedStage(
      Bson stage, List<OlingoOperatorResult> nestedOperatorResults) {
    return DefaultExpandNestedStageResult.builder()
        .withStageObjects(Collections.singletonList(stage))
        .withNestedOperatorResults(nestedOperatorResults)
        .build();
  }

  private static boolean hasCustomEnrichers(ExpandParserContext expandParserContext) {
    if (expandParserContext == null) {
      return false;
    }
    return hasAnyEnrichers(expandParserContext.getExpandCustomAggregationPipelineEnrichers())
        || hasAnyEnrichers(expandParserContext.getGlobalCustomAggregationPipelineEnrichers());
  }

  private static boolean hasAnyEnrichers(
      Map<OlingoOperatorType, CustomAggregationPipelineEnrichers> enrichersMap) {
    if (enrichersMap == null || enrichersMap.isEmpty()) {
      return false;
    }
    for (Map.Entry<OlingoOperatorType, CustomAggregationPipelineEnrichers> entry :
        enrichersMap.entrySet()) {
      if (EXPAND_SUPPORTED_ENRICHER_OPERATOR_TYPES.contains(entry.getKey())
          && entry.getValue() != null
          && !entry.getValue().isEmpty()) {
        return true;
      }
    }
    return false;
  }

  private static List<CustomAggregationPipelineEnricher> resolveExpandEnrichers(
      ExpandParserContext expandParserContext,
      OlingoOperatorType operatorType,
      CustomAggregationPipelineEnricherPosition position) {
    if (expandParserContext == null) {
      return Collections.emptyList();
    }
    List<CustomAggregationPipelineEnricher> expandEnrichers =
        getEnrichersForSlot(
            expandParserContext.getExpandCustomAggregationPipelineEnrichers(),
            operatorType,
            position);
    if (!expandEnrichers.isEmpty()) {
      return expandEnrichers;
    }
    return getEnrichersForSlot(
        expandParserContext.getGlobalCustomAggregationPipelineEnrichers(), operatorType, position);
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

  private static OlingoOperatorResult resolveTargetOperatorResult(
      OlingoOperatorType operatorType,
      List<OlingoOperatorResult> lookupInnerOperatorResults,
      int activeTargetStart,
      int activeTargetCount) {
    if (activeTargetStart < 0
        || activeTargetCount <= 0
        || activeTargetStart + activeTargetCount > lookupInnerOperatorResults.size()) {
      return null;
    }
    if (activeTargetCount == 1) {
      return lookupInnerOperatorResults.get(activeTargetStart);
    }
    List<OlingoOperatorResult> slice =
        new ArrayList<>(
            lookupInnerOperatorResults.subList(
                activeTargetStart, activeTargetStart + activeTargetCount));
    List<Bson> sliceStages = collectStages(slice);
    Set<String> usedProps = new LinkedHashSet<>();
    Set<String> writtenProps = new LinkedHashSet<>();
    Set<String> addedProps = new LinkedHashSet<>();
    Set<String> removedProps = new LinkedHashSet<>();
    Set<UsedNavigationProperty> usedNavProps = new LinkedHashSet<>();
    boolean documentShapeRedefined = false;
    for (OlingoOperatorResult result : slice) {
      if (result == null) {
        continue;
      }
      if (result.getUsedMongoDocumentProperties() != null) {
        usedProps.addAll(result.getUsedMongoDocumentProperties());
      }
      if (result.getWrittenMongoDocumentProperties() != null) {
        writtenProps.addAll(result.getWrittenMongoDocumentProperties());
      }
      if (result.getAddedMongoDocumentProperties() != null) {
        addedProps.addAll(result.getAddedMongoDocumentProperties());
      }
      if (result.getRemovedMongoDocumentProperties() != null) {
        removedProps.addAll(result.getRemovedMongoDocumentProperties());
      }
      if (result.getUsedNavigationProperties() != null) {
        usedNavProps.addAll(result.getUsedNavigationProperties());
      }
      documentShapeRedefined = documentShapeRedefined || result.isDocumentShapeRedefined();
    }
    return DefaultCustomOperatorResult.builder()
        .withOperatorType(operatorType)
        .withStageObjects(sliceStages)
        .withUsedMongoDocumentProperties(new ArrayList<>(usedProps))
        .withWrittenMongoDocumentProperties(new ArrayList<>(writtenProps))
        .withAddedMongoDocumentProperties(new ArrayList<>(addedProps))
        .withRemovedMongoDocumentProperties(new ArrayList<>(removedProps))
        .withDocumentShapeRedefined(documentShapeRedefined)
        .withUsedNavigationProperties(new ArrayList<>(usedNavProps))
        .withNestedOperatorResults(slice)
        .build();
  }

  private static void runExpandEnrichers(
      UriInfo uriInfo,
      ExpandParserContext expandParserContext,
      OlingoOperatorType operatorType,
      CustomAggregationPipelineEnricherPosition position,
      List<OlingoOperatorResult> lookupInnerOperatorResults,
      int targetStartIndex,
      int targetCount,
      UrlParserMode urlParserMode,
      EdmMongoContextFacade targetFacade) {
    List<CustomAggregationPipelineEnricher> enrichers =
        resolveExpandEnrichers(expandParserContext, operatorType, position);
    if (enrichers.isEmpty()) {
      return;
    }
    int activeTargetStart =
        position == CustomAggregationPipelineEnricherPosition.AFTER && targetCount > 0
            ? targetStartIndex
            : -1;
    int activeTargetCount =
        position == CustomAggregationPipelineEnricherPosition.AFTER && targetStartIndex >= 0
            ? targetCount
            : 0;
    for (CustomAggregationPipelineEnricher enricher : enrichers) {
      if (enricher == null) {
        continue;
      }
      List<OlingoOperatorResult> precedingSnapshot = new ArrayList<>(lookupInnerOperatorResults);
      List<Bson> currentStagesSnapshot = collectStages(precedingSnapshot);
      OlingoOperatorResult currentOperatorResult =
          resolveTargetOperatorResult(
              operatorType, lookupInnerOperatorResults, activeTargetStart, activeTargetCount);
      CustomAggregationPipelineEnricherContext enricherContext =
          DefaultCustomAggregationPipelineEnricherContext.builder()
              .withOperatorType(operatorType)
              .withPosition(position)
              .withCurrentStages(currentStagesSnapshot)
              .withPrecedingOperatorResults(precedingSnapshot)
              .withCurrentOperatorResult(currentOperatorResult)
              .withUrlParserMode(urlParserMode)
              .withEdmMongoContextFacade(targetFacade)
              .build();
      OlingoOperatorResult enricherResult = enricher.handle(uriInfo, enricherContext);
      if (enricherResult == null) {
        continue;
      }
      if (position == CustomAggregationPipelineEnricherPosition.AFTER
          && enricherResult.isReplaceTargetOperatorResult()) {
        if (activeTargetStart >= 0
            && activeTargetCount > 0
            && activeTargetStart + activeTargetCount <= lookupInnerOperatorResults.size()) {
          if (hasStages(enricherResult)) {
            lookupInnerOperatorResults.set(activeTargetStart, enricherResult);
            for (int i = activeTargetCount - 1; i >= 1; i--) {
              lookupInnerOperatorResults.remove(activeTargetStart + i);
            }
            activeTargetCount = 1;
          } else {
            for (int i = activeTargetCount - 1; i >= 0; i--) {
              lookupInnerOperatorResults.remove(activeTargetStart + i);
            }
            activeTargetStart = -1;
            activeTargetCount = 0;
          }
        } else if (hasStages(enricherResult)) {
          lookupInnerOperatorResults.add(enricherResult);
          activeTargetStart = lookupInnerOperatorResults.size() - 1;
          activeTargetCount = 1;
        }
      } else if (hasStages(enricherResult)) {
        lookupInnerOperatorResults.add(enricherResult);
      }
    }
  }

  private List<OlingoOperatorResult> prepareLookUpStage(
      UriInfo uriInfo,
      String targetCollection,
      String lookupMongoStartWith,
      String mongoConnectTo,
      ExpandItem eOption,
      ExpandParserContext expandParserContext,
      ParserExpandItemContext parserExpandItemContext,
      String navPropertyWithRootPrefix,
      EdmNavigationProperty navProp,
      int currentLevel,
      int maxLevel,
      ExpandOperatorResult nestedExpandResult,
      EdmMongoContextFacade targetResolver,
      com.github.starnowski.jamolingo.core.operators.apply.ApplyOperatorResult applyOperatorResult)
      throws ExpressionVisitException, ODataApplicationException {
    // Adding $lookup
    List<OlingoOperatorResult> operatorResults = new ArrayList<>();
    List<OlingoOperatorResult> lookupInnerOperatorResults = new ArrayList<>();
    Document lookup = new Document();
    Document lookupInnerObject =
        new Document()
            .append("from", targetCollection)
            .append("localField", lookupMongoStartWith)
            .append("foreignField", mongoConnectTo);

    String currentPath =
        parserExpandItemContext.getCurrentEdmPath() == null
            ? navProp.getName()
            : parserExpandItemContext.getCurrentEdmPath() + "." + navProp.getName();
    UrlParserMode urlParserMode = parserExpandItemContext.getUrlParserMode();

    if (eOption.getFilterOption() != null
        || eOption.getOrderByOption() != null
        || eOption.getTopOption() != null
        || eOption.getSkipOption() != null
        || eOption.getSelectOption() != null
        || eOption.getSearchOption() != null
        || applyOperatorResult != null
        || currentLevel != maxLevel
        || eOption.getExpandOption() != null
        || hasCustomEnrichers(expandParserContext)) {
      ODataFilterToMongoMatchParser oDataFilterToMongoMatchParser =
          new ODataFilterToMongoMatchParser();
      OdataOrderByToMongoSortParser odataOrderByToMongoSortParser =
          new OdataOrderByToMongoSortParser();
      OdataTopToMongoLimitParser odataTopToMongoLimitParser = new OdataTopToMongoLimitParser();
      OdataSkipToMongoSkipParser odataSkipToMongoSkipParser = new OdataSkipToMongoSkipParser();
      OdataSelectToMongoProjectParser odataSelectToMongoProjectParser =
          new OdataSelectToMongoProjectParser();
      EdmMongoContextFacade facade =
          targetResolver == null
              ? DefaultEdmMongoContextFacade.builder()
                  .withEntityPropertiesMongoPathContext(null)
                  .build()
              : targetResolver;

      // 1. APPLY: BEFORE -> applyOperatorResult -> AFTER
      runExpandEnrichers(
          uriInfo,
          expandParserContext,
          OlingoOperatorType.APPLY,
          CustomAggregationPipelineEnricherPosition.BEFORE,
          lookupInnerOperatorResults,
          -1,
          0,
          urlParserMode,
          facade);
      int applyTargetIndex = -1;
      if (hasStages(applyOperatorResult)) {
        lookupInnerOperatorResults.add(applyOperatorResult);
        applyTargetIndex = lookupInnerOperatorResults.size() - 1;
      }
      runExpandEnrichers(
          uriInfo,
          expandParserContext,
          OlingoOperatorType.APPLY,
          CustomAggregationPipelineEnricherPosition.AFTER,
          lookupInnerOperatorResults,
          applyTargetIndex,
          applyTargetIndex >= 0 ? 1 : 0,
          urlParserMode,
          facade);

      // 2. SEARCH: BEFORE -> $search -> AFTER
      runExpandEnrichers(
          uriInfo,
          expandParserContext,
          OlingoOperatorType.SEARCH,
          CustomAggregationPipelineEnricherPosition.BEFORE,
          lookupInnerOperatorResults,
          -1,
          0,
          urlParserMode,
          facade);
      int searchTargetIndex = -1;
      if (eOption.getSearchOption() != null) {
        ODataSearchToMongoAtlasSearchParser searchParser =
            !hasAnyStages(lookupInnerOperatorResults)
                ? resolveSearchParser(
                    expandParserContext, currentPath, (EdmEntityType) navProp.getType())
                : resolveLookupSearchParser(
                    expandParserContext, currentPath, (EdmEntityType) navProp.getType());
        if (searchParser == null) {
          throw new SearchNotEnabledForNavigationPathExpandException(currentPath);
        }
        SearchOperatorResult searchResult = searchParser.parse(eOption.getSearchOption());
        if (hasStages(searchResult)) {
          lookupInnerOperatorResults.add(searchResult);
          searchTargetIndex = lookupInnerOperatorResults.size() - 1;
        }
      }
      runExpandEnrichers(
          uriInfo,
          expandParserContext,
          OlingoOperatorType.SEARCH,
          CustomAggregationPipelineEnricherPosition.AFTER,
          lookupInnerOperatorResults,
          searchTargetIndex,
          searchTargetIndex >= 0 ? 1 : 0,
          urlParserMode,
          facade);

      // 3. FILTER: calculate -> BEFORE -> filterResult -> AFTER
      FilterOperatorResult filterResult =
          eOption.getFilterOption() != null
              ? oDataFilterToMongoMatchParser.parse(eOption.getFilterOption(), facade)
              : null;
      runExpandEnrichers(
          uriInfo,
          expandParserContext,
          OlingoOperatorType.FILTER,
          CustomAggregationPipelineEnricherPosition.BEFORE,
          lookupInnerOperatorResults,
          -1,
          0,
          urlParserMode,
          facade);
      int filterTargetIndex = -1;
      if (hasStages(filterResult)) {
        lookupInnerOperatorResults.add(filterResult);
        filterTargetIndex = lookupInnerOperatorResults.size() - 1;
      }
      runExpandEnrichers(
          uriInfo,
          expandParserContext,
          OlingoOperatorType.FILTER,
          CustomAggregationPipelineEnricherPosition.AFTER,
          lookupInnerOperatorResults,
          filterTargetIndex,
          filterTargetIndex >= 0 ? 1 : 0,
          urlParserMode,
          facade);

      // 4. ORDERBY: calculate -> BEFORE -> orderByResult -> AFTER
      OrderByOperatorResult orderByResult =
          eOption.getOrderByOption() != null
              ? odataOrderByToMongoSortParser.parse(eOption.getOrderByOption(), facade)
              : null;
      runExpandEnrichers(
          uriInfo,
          expandParserContext,
          OlingoOperatorType.ORDERBY,
          CustomAggregationPipelineEnricherPosition.BEFORE,
          lookupInnerOperatorResults,
          -1,
          0,
          urlParserMode,
          facade);
      int orderByTargetIndex = -1;
      if (hasStages(orderByResult)) {
        lookupInnerOperatorResults.add(orderByResult);
        orderByTargetIndex = lookupInnerOperatorResults.size() - 1;
      }
      runExpandEnrichers(
          uriInfo,
          expandParserContext,
          OlingoOperatorType.ORDERBY,
          CustomAggregationPipelineEnricherPosition.AFTER,
          lookupInnerOperatorResults,
          orderByTargetIndex,
          orderByTargetIndex >= 0 ? 1 : 0,
          urlParserMode,
          facade);

      // 5. SKIP: calculate -> BEFORE -> skipResult -> AFTER
      SkipOperatorResult skipResult =
          eOption.getSkipOption() != null
              ? odataSkipToMongoSkipParser.parse(eOption.getSkipOption())
              : null;
      runExpandEnrichers(
          uriInfo,
          expandParserContext,
          OlingoOperatorType.SKIP,
          CustomAggregationPipelineEnricherPosition.BEFORE,
          lookupInnerOperatorResults,
          -1,
          0,
          urlParserMode,
          facade);
      int skipTargetIndex = -1;
      if (hasStages(skipResult)) {
        lookupInnerOperatorResults.add(skipResult);
        skipTargetIndex = lookupInnerOperatorResults.size() - 1;
      }
      runExpandEnrichers(
          uriInfo,
          expandParserContext,
          OlingoOperatorType.SKIP,
          CustomAggregationPipelineEnricherPosition.AFTER,
          lookupInnerOperatorResults,
          skipTargetIndex,
          skipTargetIndex >= 0 ? 1 : 0,
          urlParserMode,
          facade);

      // 6. TOP: calculate -> BEFORE -> topResult -> AFTER
      TopOperatorResult topResult =
          eOption.getTopOption() != null
              ? odataTopToMongoLimitParser.parse(eOption.getTopOption())
              : null;
      runExpandEnrichers(
          uriInfo,
          expandParserContext,
          OlingoOperatorType.TOP,
          CustomAggregationPipelineEnricherPosition.BEFORE,
          lookupInnerOperatorResults,
          -1,
          0,
          urlParserMode,
          facade);
      int topTargetIndex = -1;
      if (hasStages(topResult)) {
        lookupInnerOperatorResults.add(topResult);
        topTargetIndex = lookupInnerOperatorResults.size() - 1;
      }
      runExpandEnrichers(
          uriInfo,
          expandParserContext,
          OlingoOperatorType.TOP,
          CustomAggregationPipelineEnricherPosition.AFTER,
          lookupInnerOperatorResults,
          topTargetIndex,
          topTargetIndex >= 0 ? 1 : 0,
          urlParserMode,
          facade);

      // 7. EXPAND: BEFORE -> nextLevelResults & nestedExpandResult -> AFTER
      boolean isNotLastLevelLookUp = currentLevel != maxLevel;
      boolean skipNextLevel = false;
      if (applyOperatorResult != null && applyOperatorResult.isDocumentShapeRedefined()) {
        String mongoProperty = lookupMongoStartWith;
        // In the context of nested lookup, if the local property used to connect
        // is removed by $apply, we cannot perform the next level of $lookup.
        if (!applyOperatorResult.getWrittenMongoDocumentProperties().contains(mongoProperty)) {
          skipNextLevel = true;
        }
      }
      runExpandEnrichers(
          uriInfo,
          expandParserContext,
          OlingoOperatorType.EXPAND,
          CustomAggregationPipelineEnricherPosition.BEFORE,
          lookupInnerOperatorResults,
          -1,
          0,
          urlParserMode,
          facade);
      int expandTargetStartIndex = lookupInnerOperatorResults.size();
      if (currentLevel != maxLevel && !skipNextLevel) {
        List<OlingoOperatorResult> nextLevelResults =
            prepareLookUpStage(
                uriInfo,
                targetCollection,
                lookupMongoStartWith,
                mongoConnectTo,
                eOption,
                expandParserContext,
                parserExpandItemContext,
                navPropertyWithRootPrefix,
                navProp,
                currentLevel + 1,
                maxLevel,
                nestedExpandResult,
                targetResolver,
                applyOperatorResult);
        lookupInnerOperatorResults.addAll(nextLevelResults);
      }
      if (nestedExpandResult != null && hasStages(nestedExpandResult)) {
        lookupInnerOperatorResults.add(nestedExpandResult);
      }
      int expandTargetCount = lookupInnerOperatorResults.size() - expandTargetStartIndex;
      if (expandTargetCount == 0) {
        expandTargetStartIndex = -1;
      }
      runExpandEnrichers(
          uriInfo,
          expandParserContext,
          OlingoOperatorType.EXPAND,
          CustomAggregationPipelineEnricherPosition.AFTER,
          lookupInnerOperatorResults,
          expandTargetStartIndex,
          expandTargetCount,
          urlParserMode,
          facade);

      // 8. SELECT: calculate -> BEFORE -> selectOperatorResult (and temporary $unset) -> AFTER
      SelectOperatorResult selectOperatorResult = null;
      // TODO check if _id or collection can be lost
      if (eOption.getSelectOption() != null) {
        DefaultOdataSelectToMongoProjectParserContext.Builder
            odataSelectToMongoProjectParserContextBuilder =
                DefaultOdataSelectToMongoProjectParserContext.builder();
        odataSelectToMongoProjectParserContextBuilder.appendAdditionalFields(
            Set.of(navPropertyWithRootPrefix));
        if (isNotLastLevelLookUp) {
          odataSelectToMongoProjectParserContextBuilder.appendAdditionalFields(
              Set.of(lookupMongoStartWith));
        }
        if (nestedExpandResult != null) {
          odataSelectToMongoProjectParserContextBuilder.appendAdditionalFields(
              nestedExpandResult.getExpandElements().keySet());
        }
        selectOperatorResult =
            odataSelectToMongoProjectParser.parse(
                eOption.getSelectOption(),
                facade,
                odataSelectToMongoProjectParserContextBuilder.build());
      }
      runExpandEnrichers(
          uriInfo,
          expandParserContext,
          OlingoOperatorType.SELECT,
          CustomAggregationPipelineEnricherPosition.BEFORE,
          lookupInnerOperatorResults,
          -1,
          0,
          urlParserMode,
          facade);
      int selectTargetIndex = -1;
      if (hasStages(selectOperatorResult)) {
        lookupInnerOperatorResults.add(selectOperatorResult);
        selectTargetIndex = lookupInnerOperatorResults.size() - 1;
      }
      if (selectOperatorResult != null
          && !selectOperatorResult.getRequestedFields().contains(lookupMongoStartWith)) {
        // Remove lookupMongoStartWith as not selected field
        Document unsetStage = new Document("$unset", lookupMongoStartWith);
        lookupInnerOperatorResults.add(
            DefaultExpandNestedStageResult.builder()
                .withStageObjects(Collections.singletonList(unsetStage))
                .withRemovedMongoDocumentProperties(Collections.singletonList(lookupMongoStartWith))
                .build());
      }
      runExpandEnrichers(
          uriInfo,
          expandParserContext,
          OlingoOperatorType.SELECT,
          CustomAggregationPipelineEnricherPosition.AFTER,
          lookupInnerOperatorResults,
          selectTargetIndex,
          selectTargetIndex >= 0 ? 1 : 0,
          urlParserMode,
          facade);

      List<Bson> lookupPipeline = collectStages(lookupInnerOperatorResults);
      if (!lookupPipeline.isEmpty()) {
        lookupInnerObject.append("pipeline", lookupPipeline);
      }
    }
    lookupInnerObject.append("as", navPropertyWithRootPrefix);
    lookup.append("$lookup", lookupInnerObject);
    operatorResults.add(expandNestedStage(lookup, lookupInnerOperatorResults));
    if (!navProp.isCollection()) {
      // For single-valued navigation properties (one-to-one or many-to-one),
      // unwind the lookup result array to render a single object.
      // preserveNullAndEmptyArrays is set to true to ensure the parent document
      // is not dropped if the related resource is missing (OData $expand behavior).
      operatorResults.add(
          expandNestedStage(
              new Document(
                  "$unwind",
                  new Document("path", "$" + navPropertyWithRootPrefix)
                      .append("preserveNullAndEmptyArrays", true))));
    }
    if (eOption.getExpandOption() != null) {
      //      if (navProp.isCollection()) {
      //        pipeline.add(
      //            new Document(
      //                "$unwind",
      //                new Document("path", "$" + navPropertyWithRootPrefix)
      //                    .append("preserveNullAndEmptyArrays", true)));
      //      }
      //      Set<String> newIdProperties = new
      // HashSet<>(parserExpandItemContext.getIdProperties());
      //      newIdProperties.add(lookupMongoStartWith);
      //      ExpandOperatorResult nestedExpandResult =
      //          parse(
      //              eOption.getExpandOption(),
      //              expandParserContext,
      //              new ParserExpandItemContext(navPropertyWithRootPrefix, newIdProperties,
      // true));
      //      pipeline.addAll(nestedExpandResult.getStageObjects());
      //      if (navProp.isCollection()) {
      //        pipeline.add(prepareCleanUpStageForSingleObjectProperty(navPropertyWithRootPrefix));
      //        pipeline.addAll(prepareMergingDocumentStages(navPropertyWithRootPrefix,
      // newIdProperties));
      //      } else {
      //        if (parserExpandItemContext.isAddCleanUpEmptyPropertiesStage()) {
      //
      // pipeline.add(prepareCleanUpStageForSingleObjectProperty(navPropertyWithRootPrefix));
      //        }
      //      }
      // TODO group if nav is collection

      // TODO Remove properties that were foreign keys

    } else {
      if (parserExpandItemContext.isAddCleanUpEmptyPropertiesStage()) {
        if (navProp.isCollection()) {
          operatorResults.add(
              expandNestedStage(prepareCleanUpStageForArrayProperty(navPropertyWithRootPrefix)));
        } else {
          operatorResults.add(
              expandNestedStage(
                  prepareCleanUpStageForSingleObjectProperty(navPropertyWithRootPrefix)));
        }
      }
    }

    return operatorResults;
  }

  private Bson prepareCleanUpStageForSingleObjectProperty(String navProperty) {
    return Document.parse(
        """
                    {
                                              $addFields: {
                                                "%1$s": {
                                                  $cond: {
                                                    if: {
                                                      $eq: [
                                                        { $size: { $objectToArray: { $ifNull: ["$%1$s", {}] } } },
                                                        0
                                                      ]
                                                    },
                                                    then: "$$REMOVE",
                                                    else: "$%1$s"
                                                  }
                                                }
                                              }
                                            }
            """
            .formatted(navProperty));
  }

  private Bson prepareCleanUpStageForArrayProperty(String navProperty) {
    return Document.parse(
        """
                    {
                                            "$addFields": {
                                              "%1$s": {
                                                "$cond": {
                                                  "if": {
                                                    "$eq": [{ "$size": "$%1$s" }, 0]
                                                  },
                                                  "then": "$$REMOVE",
                                                  "else": "$%1$s"
                                                }
                                              }
                                            }
                                         }
                    """
            .formatted(navProperty));
  }

  private static final class ParserExpandItemContext {
    private final String root;
    private final Set<String> idProperties;
    private final boolean addCleanUpEmptyPropertiesStage;
    private final Map<String, Integer> accumulatedLevels;
    private final int currentNestedLevel;
    private final String currentEdmPath;
    private final String sourceFullTypeName;

    public boolean isAddCleanUpEmptyPropertiesStage() {
      return addCleanUpEmptyPropertiesStage;
    }

    public ParserExpandItemContext(
        String root, Set<String> idProperties, boolean addCleanUpEmptyPropertiesStage) {
      this(
          root,
          idProperties,
          addCleanUpEmptyPropertiesStage,
          Collections.emptyMap(),
          1,
          null,
          null);
    }

    private final com.github.starnowski.jamolingo.core.operators.apply.ApplyOperatorResult
        parentApplyOperatorResult;
    private final UrlParserMode urlParserMode;

    public ParserExpandItemContext(
        String root,
        Set<String> idProperties,
        boolean addCleanUpEmptyPropertiesStage,
        String sourceFullTypeName) {
      this(
          root,
          idProperties,
          addCleanUpEmptyPropertiesStage,
          Collections.emptyMap(),
          1,
          null,
          sourceFullTypeName,
          null,
          null);
    }

    public ParserExpandItemContext(
        String root,
        Set<String> idProperties,
        boolean addCleanUpEmptyPropertiesStage,
        Map<String, Integer> accumulatedLevels) {
      this(
          root,
          idProperties,
          addCleanUpEmptyPropertiesStage,
          accumulatedLevels,
          1,
          null,
          null,
          null,
          null);
    }

    public ParserExpandItemContext(
        String root,
        Set<String> idProperties,
        boolean addCleanUpEmptyPropertiesStage,
        Map<String, Integer> accumulatedLevels,
        int currentNestedLevel,
        String currentEdmPath,
        String sourceFullTypeName) {
      this(
          root,
          idProperties,
          addCleanUpEmptyPropertiesStage,
          accumulatedLevels,
          currentNestedLevel,
          currentEdmPath,
          sourceFullTypeName,
          null,
          null);
    }

    public ParserExpandItemContext(
        String root,
        Set<String> idProperties,
        boolean addCleanUpEmptyPropertiesStage,
        Map<String, Integer> accumulatedLevels,
        int currentNestedLevel,
        String currentEdmPath,
        String sourceFullTypeName,
        com.github.starnowski.jamolingo.core.operators.apply.ApplyOperatorResult
            parentApplyOperatorResult) {
      this(
          root,
          idProperties,
          addCleanUpEmptyPropertiesStage,
          accumulatedLevels,
          currentNestedLevel,
          currentEdmPath,
          sourceFullTypeName,
          parentApplyOperatorResult,
          null);
    }

    public ParserExpandItemContext(
        String root,
        Set<String> idProperties,
        boolean addCleanUpEmptyPropertiesStage,
        Map<String, Integer> accumulatedLevels,
        int currentNestedLevel,
        String currentEdmPath,
        String sourceFullTypeName,
        com.github.starnowski.jamolingo.core.operators.apply.ApplyOperatorResult
            parentApplyOperatorResult,
        UrlParserMode urlParserMode) {
      this.root = root;
      this.idProperties =
          Collections.unmodifiableSet(idProperties == null ? Collections.emptySet() : idProperties);
      this.addCleanUpEmptyPropertiesStage = addCleanUpEmptyPropertiesStage;
      this.accumulatedLevels =
          Collections.unmodifiableMap(
              accumulatedLevels == null
                  ? Collections.emptyMap()
                  : new HashMap<>(accumulatedLevels));
      this.currentNestedLevel = currentNestedLevel;
      this.currentEdmPath = currentEdmPath;
      this.sourceFullTypeName = sourceFullTypeName;
      this.parentApplyOperatorResult = parentApplyOperatorResult;
      this.urlParserMode = urlParserMode;
    }

    public UrlParserMode getUrlParserMode() {
      return urlParserMode;
    }

    public com.github.starnowski.jamolingo.core.operators.apply.ApplyOperatorResult
        getParentApplyOperatorResult() {
      return parentApplyOperatorResult;
    }

    public String getSourceFullTypeName() {
      return sourceFullTypeName;
    }

    public Map<String, Integer> getAccumulatedLevels() {
      return accumulatedLevels;
    }

    public String getRoot() {
      return root;
    }

    public Set<String> getIdProperties() {
      return idProperties;
    }

    public int getCurrentNestedLevel() {
      return currentNestedLevel;
    }

    public String getCurrentEdmPath() {
      return currentEdmPath;
    }
  }

  private Collection<? extends Bson> prepareMergingDocumentStages(
      String navPropertyWithRootPrefix, Set<String> idFields) {
    List<Bson> results = new ArrayList<>();
    // TODO setting _id strategy
    Document idObject = new Document();
    int i = 0;
    for (String idField : idFields) {
      idObject.append("id_" + (i++), "$" + idField);
    }
    results.add(
        Document.parse(
            """
                    {
                             $group: {
                               _id: %1$s,
                               "tmp_array": { $push: "$%2$s" },
                               "tmp_root": { $first: "$$ROOT" }
                             }
                           }
                 """
                .formatted(idObject.toJson(), navPropertyWithRootPrefix)));
    results.add(
        Document.parse(
            """
                            {
                                     $set: {
                                       "tmp_root.%1$s": "$tmp_array"
                                     }
                                   }
                         """
                .formatted(navPropertyWithRootPrefix)));
    results.add(
        Document.parse(
            """
              {
                $replaceRoot: {
                  newRoot: "$tmp_root"
                }
              }
              """));
    return results;
  }

  private static Bson prepareArrayWithSelectedProperties(
      String navPropertyWithRootPrefix, SelectOperatorOptionsForMapOperator selectResult) {
    SelectOperatorResultToBsonDocumentConverter selectOptionToMapConverter =
        new SelectOperatorResultToBsonDocumentConverter();
    Document mapObject =
        selectOptionToMapConverter.convert(
            selectResult.getSelectedFields(), "item", selectResult.getArrayFields());
    return Document.parse(
        """
                {
                    $set: {
                      %1$s: {
                        $map: {
                          input: { $ifNull: ["$%1$s", []] },
                          as: "item",
                          in: %2$s
                        }
                      }
                    }
                  }
                """
            .formatted(navPropertyWithRootPrefix, mapObject.toJson()));
  }

  /**
   * Prepares a $set stage with a $reduce operator to filter out "orphan" documents from the result
   * of a $graphLookup stage.
   *
   * <p>When $graphLookup is used with a $filter (via restrictSearchWithMatch), it might include
   * documents that match the filter but are disconnected from the root because one of their
   * ancestors was filtered out. This method generates a MongoDB aggregation stage that traverses
   * the flat array of results and only keeps documents that have a valid path back to the root
   * (depth 0).
   *
   * @param navPropertyWithRootPrefix the navigation property being expanded
   * @param depthVariable the name of the field storing the recursion depth
   * @param mongoConnectTo the field name used for the "connectToField" in $graphLookup
   * @param mongoConnectFrom the field name used for the "connectFromField" in $graphLookup
   * @return a BSON Document representing the $set stage
   */
  private static Document prepareReduceStageThatRemovesOrphansFromGraphLookupStage(
      String navPropertyWithRootPrefix,
      String depthVariable,
      String mongoConnectTo,
      String mongoConnectFrom) {
    return new Document(
        "$set",
        new Document(
            navPropertyWithRootPrefix,
            new Document(
                "$reduce",
                new Document(
                        "input",
                        new Document(
                            "$sortArray",
                            new Document("input", "$" + navPropertyWithRootPrefix)
                                .append("sortBy", new Document(depthVariable, 1))))
                    .append("initialValue", List.of())
                    .append(
                        "in",
                        new Document(
                            "$let",
                            new Document(
                                    "vars",
                                    new Document("current", "$$this").append("acc", "$$value"))
                                .append(
                                    "in",
                                    new Document(
                                        "$cond",
                                        List.of(
                                            new Document(
                                                "$or",
                                                List.of(
                                                    new Document(
                                                        "$eq",
                                                        List.of("$$current." + depthVariable, 0)),
                                                    new Document(
                                                        "$in",
                                                        List.of(
                                                            "$$current." + mongoConnectTo,
                                                            "$$acc." + mongoConnectFrom)))),
                                            new Document(
                                                "$concatArrays",
                                                List.of("$$acc", List.of("$$current"))),
                                            "$$acc"))))))));
  }

  private static Document prepareArrayWithChildrenArrayGroupByParentAndLevel(
      String navPropertyWithRootPrefix,
      String navPropName,
      String depthVariable,
      String mongoConnectTo,
      String mongoConnectFrom) {

    return Document.parse(
        """
            {
              $set: {
                  %1$s: {
                    $reduce: {
                      input: { $ifNull: ["$%2$s", []] },
                              initialValue: [],
                      in: {
                        $let: {
                          vars: {
                            index: { $indexOfArray: ["$$value.%4$s", "$$this.%4$s"] }
                          },
                          in: {
                            $cond: [
                            { $eq: ["$$index", -1] },
                            {
                              $concatArrays: [
                              "$$value",
                                  [{ %4$s: "$$this.%4$s", %3$s: "$$this.%3$s", %5$s: ["$$this"] }]
                                ]
                            },
                            {
                              $map: {
                                input: "$$value",
                                        as: "bucket",
                                        in: {
                                  $cond: [
                                  { $eq: ["$$bucket.%4$s", "$$this.%4$s"] },
                                  {
                                    %4$s: "$$bucket.%4$s",
                                            %5$s: { $concatArrays: ["$$bucket.%5$s", ["$$this"]] }
                                  },
                                  "$$bucket"
                                    ]
                                }
                              }
                            }
                            ]
                          }
                        }
                      }
                    }
                  }
                }
              }
            """
            .formatted(
                navPropertyWithRootPrefix + ODATA_GRAPHLOOKUP_STAGE_TMP_ARRAY_SUFFIX,
                navPropertyWithRootPrefix,
                depthVariable,
                mongoConnectTo,
                navPropName));
  }

  private static Document prepareArrayWithSortedChildrenArray(
      String navPropertyWithRootPrefix, String navPropName, Document sortObject) {

    return Document.parse(
        """
            {
                $set: {
                  %1$s: {
                    $map: {
                      input: { $ifNull: ["$%1$s", []] },
                      as: "item",
                      in: {
                        $mergeObjects: [
                                  "$$item",
                                  {
                                    %2$s: {
                                      $sortArray: {
                                        input: "$$item.%2$s",
                                        sortBy: %3$s
                                      }
                                    }
                                  }
                                ]
                      }
                    }
                  }
                }
              }
            """
            .formatted(
                navPropertyWithRootPrefix + ODATA_GRAPHLOOKUP_STAGE_TMP_ARRAY_SUFFIX,
                navPropName,
                sortObject.toJson()));
  }

  private static Document prepareArrayWithSkippedAndLimitedChildrenArray(
      String navPropertyWithRootPrefix, String navPropName, Integer skip, Integer top) {

    return Document.parse(
        """
                {
                    $set: {
                      %1$s: {
                        $map: {
                          input: { $ifNull: ["$%1$s", []] },
                          as: "item",
                          in: {
                            $mergeObjects: [
                                      "$$item",
                                      {
                                        %2$s: {
                                          $slice: [
                                            "$$item.%2$s",
                                            %3$s,
                                            %4$s
                                          ]
                                        }
                                      }
                                    ]
                          }
                        }
                      }
                    }
                  }
                """
            .formatted(
                navPropertyWithRootPrefix + ODATA_GRAPHLOOKUP_STAGE_TMP_ARRAY_SUFFIX,
                navPropName,
                skip == null ? 0 : skip,
                top == null
                    ? """
                                    { $size: "$$item.%2$s" }
                                    """
                    : top));
  }

  private static Document prepareFlatterArrayBasedOnChildrenArray(
      String navPropertyWithRootPrefix, String navPropName) {

    return Document.parse(
        """
                    {
                        $set: {
                          %1$s: {
                            $reduce: {
                                    input: "$%1$s",
                                    initialValue: [],
                                    in: {
                                      $concatArrays: ["$$value", "$$this.%3$s"]
                                    }
                            }
                          }
                        }
                     }
                    """
            .formatted(
                navPropertyWithRootPrefix + ODATA_GRAPHLOOKUP_STAGE_TMP_ARRAY_SUFFIX,
                navPropertyWithRootPrefix,
                navPropName));
  }

  /**
   * Translates the OData $levels option value to the MongoDB $graphLookup maxDepth value.
   *
   * <p>OData $levels=1 corresponds to a maxDepth of 0 in MongoDB, as maxDepth 0 includes only the
   * immediate related documents (one level of recursion).
   *
   * @param eOption the expand item containing the levels option
   * @param expandParserContext the expand parser context containing the maxLevel configuration
   * @return the calculated maxDepth for $graphLookup
   */
  private int translateODataExpandLevelsToGraphLookupMaxDepth(
      ExpandItem eOption, ExpandParserContext expandParserContext, String edmPath)
      throws ODataApplicationException {
    int levelsValue =
        eOption.getLevelsOption().isMax()
            ? expandParserContext.getMaxLevel()
            : eOption.getLevelsOption().getValue();
    if (levelsValue > expandParserContext.getMaxLevel()) {
      if (expandParserContext.isThrowExceptionOnExpandLevelsExceeded()) {
        throw new ExpandLevelExceededException(
            edmPath, eOption.getLevelsOption().getValue(), expandParserContext.getMaxLevel());
      }
      levelsValue = expandParserContext.getMaxLevel();
    }
    return levelsValue - 1;
  }

  private static class DefaultExpandOperatorResult implements ExpandOperatorResult {

    private final List<Bson> stageObjects;
    private final Map<String, ExpandElement> expandElements;
    private final List<UsedNavigationProperty> usedNavigationProperties;
    private final List<OlingoOperatorResult> nestedOperatorResults;

    private DefaultExpandOperatorResult(List<Bson> stageObjects) {
      this(stageObjects, Collections.emptyMap(), Collections.emptyList(), Collections.emptyList());
    }

    private DefaultExpandOperatorResult(
        List<Bson> stageObjects, Map<String, ExpandElement> expandElements) {
      this(stageObjects, expandElements, Collections.emptyList(), Collections.emptyList());
    }

    private DefaultExpandOperatorResult(
        List<Bson> stageObjects,
        Map<String, ExpandElement> expandElements,
        List<UsedNavigationProperty> usedNavigationProperties) {
      this(stageObjects, expandElements, usedNavigationProperties, Collections.emptyList());
    }

    private DefaultExpandOperatorResult(
        List<Bson> stageObjects,
        Map<String, ExpandElement> expandElements,
        List<UsedNavigationProperty> usedNavigationProperties,
        List<OlingoOperatorResult> nestedOperatorResults) {
      this.stageObjects = stageObjects;
      this.expandElements =
          expandElements != null
              ? Collections.unmodifiableMap(new HashMap<>(expandElements))
              : Collections.emptyMap();
      this.usedNavigationProperties =
          usedNavigationProperties != null
              ? Collections.unmodifiableList(new ArrayList<>(usedNavigationProperties))
              : Collections.emptyList();
      this.nestedOperatorResults =
          nestedOperatorResults != null
              ? Collections.unmodifiableList(new ArrayList<>(nestedOperatorResults))
              : Collections.emptyList();
    }

    @Override
    public Map<String, ExpandElement> getExpandElements() {
      return expandElements;
    }

    @Override
    public List<Bson> getStageObjects() {
      return stageObjects;
    }

    @Override
    public List<UsedNavigationProperty> getUsedNavigationProperties() {
      return usedNavigationProperties;
    }

    @Override
    public List<OlingoOperatorResult> getNestedOperatorResults() {
      return nestedOperatorResults;
    }

    @Override
    public List<String> getUsedMongoDocumentProperties() {
      return List.of();
    }

    @Override
    public List<String> getWrittenMongoDocumentProperties() {
      return List.of();
    }

    @Override
    public List<String> getAddedMongoDocumentProperties() {
      // TODO top elements for $expand
      return List.of();
    }

    @Override
    public List<String> getRemovedMongoDocumentProperties() {
      return List.of();
    }

    @Override
    public boolean isDocumentShapeRedefined() {
      return false;
    }
  }

  /** Default implementation of {@link ExpandParserContext}. */
  public static class DefaultExpandParserContext implements ExpandParserContext {
    private final Map<String, EdmMongoContextFacade> edmTypeMapping;
    private final Map<KeyValue<String, String>, String> edmTablesToMongoDBCollections;
    private final Integer maxLevel;
    private final boolean useLookupForLevelGreaterThanOne;
    private final boolean propagateGraphLookUpJoinKeys;
    private final boolean throwExceptionOnExpandLevelsExceeded;
    private final Integer maxAllowedNestedExpandLevel;
    private final String rootEdmEntityTypeName;
    private final EdmMongoContextFacade rootEdmMongoContextFacade;
    private final boolean ignoreGloballyMissingNavigationProperty;
    private final Set<String> ignoreForSpecificExpandElementMissingNavigationProperty;
    private final boolean ignoreGloballyMissingProperty;
    private final Set<String> ignoreForSpecificExpandElementMissingProperty;
    private final ODataSearchToMongoAtlasSearchParser globalSearchParser;
    private final Map<String, ODataSearchToMongoAtlasSearchParser> navigationPropertySearchParsers;
    private final Map<KeyValue<String, String>, ODataSearchToMongoAtlasSearchParser>
        edmTablesToSearchParsers;
    private final ApplySearchToMongoPipelineParser globalApplySearchParser;
    private final Map<String, ApplySearchToMongoPipelineParser>
        navigationPropertyApplySearchParsers;
    private final Map<KeyValue<String, String>, ApplySearchToMongoPipelineParser>
        edmTablesToApplySearchParsers;
    private final ODataSearchToMongoAtlasSearchLookupParser globalLookupSearchParser;
    private final Map<String, ODataSearchToMongoAtlasSearchLookupParser>
        navigationPropertyLookupSearchParsers;
    private final Map<KeyValue<String, String>, ODataSearchToMongoAtlasSearchLookupParser>
        edmTablesToLookupSearchParsers;
    private final Map<OlingoOperatorType, CustomAggregationPipelineEnrichers>
        globalCustomAggregationPipelineEnrichers;
    private final Map<OlingoOperatorType, CustomAggregationPipelineEnrichers>
        expandCustomAggregationPipelineEnrichers;

    /**
     * Constructs a new DefaultExpandParserContext.
     *
     * @param edmTypeMapping mapping between EDM type names and their Mongo path resolvers
     * @param edmTablesToMongoDBCollections mapping between EDM entity sets and their MongoDB
     *     collection names
     * @param maxLevel maximum level of recursion for $expand
     */
    public DefaultExpandParserContext(
        Map<String, EdmMongoContextFacade> edmTypeMapping,
        Map<KeyValue<String, String>, String> edmTablesToMongoDBCollections,
        Integer maxLevel) {
      this(edmTypeMapping, edmTablesToMongoDBCollections, maxLevel, false);
    }

    /**
     * Constructs a new DefaultExpandParserContext.
     *
     * @param edmTypeMapping mapping between EDM type names and their Mongo path resolvers
     * @param edmTablesToMongoDBCollections mapping between EDM entity sets and their MongoDB
     *     collection names
     * @param maxLevel maximum level of recursion for $expand
     * @param useLookupForLevelGreaterThanOne true if the $lookup stage should be used to handle
     *     $level greater than 1
     */
    public DefaultExpandParserContext(
        Map<String, EdmMongoContextFacade> edmTypeMapping,
        Map<KeyValue<String, String>, String> edmTablesToMongoDBCollections,
        Integer maxLevel,
        boolean useLookupForLevelGreaterThanOne) {
      this(
          edmTypeMapping,
          edmTablesToMongoDBCollections,
          maxLevel,
          useLookupForLevelGreaterThanOne,
          false);
    }

    /**
     * Constructs a new DefaultExpandParserContext.
     *
     * @param edmTypeMapping mapping between EDM type names and their Mongo path resolvers
     * @param edmTablesToMongoDBCollections mapping between EDM entity sets and their MongoDB
     *     collection names
     * @param maxLevel maximum level of recursion for $expand
     * @param useLookupForLevelGreaterThanOne true if the $lookup stage should be used to handle
     *     $level greater than 1
     * @param propagateGraphLookUpJoinKeys true if join keys used for the $graphLookup stage should
     *     be propagated
     */
    public DefaultExpandParserContext(
        Map<String, EdmMongoContextFacade> edmTypeMapping,
        Map<KeyValue<String, String>, String> edmTablesToMongoDBCollections,
        Integer maxLevel,
        boolean useLookupForLevelGreaterThanOne,
        boolean propagateGraphLookUpJoinKeys) {
      this(
          edmTypeMapping,
          edmTablesToMongoDBCollections,
          maxLevel,
          useLookupForLevelGreaterThanOne,
          propagateGraphLookUpJoinKeys,
          false);
    }

    /**
     * Constructs a new DefaultExpandParserContext.
     *
     * @param edmTypeMapping mapping between EDM type names and their Mongo path resolvers
     * @param edmTablesToMongoDBCollections mapping between EDM entity sets and their MongoDB
     *     collection names
     * @param maxLevel maximum level of recursion for $expand
     * @param useLookupForLevelGreaterThanOne true if the $lookup stage should be used to handle
     *     $level greater than 1
     * @param propagateGraphLookUpJoinKeys true if join keys used for the $graphLookup stage should
     *     be propagated
     * @param throwExceptionOnExpandLevelsExceeded true if an exception should be thrown when expand
     *     levels are exceeded
     */
    public DefaultExpandParserContext(
        Map<String, EdmMongoContextFacade> edmTypeMapping,
        Map<KeyValue<String, String>, String> edmTablesToMongoDBCollections,
        Integer maxLevel,
        boolean useLookupForLevelGreaterThanOne,
        boolean propagateGraphLookUpJoinKeys,
        boolean throwExceptionOnExpandLevelsExceeded) {
      this(
          edmTypeMapping,
          edmTablesToMongoDBCollections,
          maxLevel,
          useLookupForLevelGreaterThanOne,
          propagateGraphLookUpJoinKeys,
          throwExceptionOnExpandLevelsExceeded,
          null,
          null,
          null);
    }

    /**
     * Constructs a new DefaultExpandParserContext.
     *
     * @param edmTypeMapping mapping between EDM type names and their Mongo path resolvers
     * @param edmTablesToMongoDBCollections mapping between EDM entity sets and their MongoDB
     *     collection names
     * @param maxLevel maximum level of recursion for $expand
     * @param useLookupForLevelGreaterThanOne true if the $lookup stage should be used to handle
     *     $level greater than 1
     * @param propagateGraphLookUpJoinKeys true if join keys used for the $graphLookup stage should
     *     be propagated
     * @param throwExceptionOnExpandLevelsExceeded true if an exception should be thrown when expand
     *     levels are exceeded
     * @param maxAllowedNestedExpandLevel the maximum allowed nested expand level
     * @param rootEdmEntityTypeName the root EDM entity type name
     */
    public DefaultExpandParserContext(
        Map<String, EdmMongoContextFacade> edmTypeMapping,
        Map<KeyValue<String, String>, String> edmTablesToMongoDBCollections,
        Integer maxLevel,
        boolean useLookupForLevelGreaterThanOne,
        boolean propagateGraphLookUpJoinKeys,
        boolean throwExceptionOnExpandLevelsExceeded,
        Integer maxAllowedNestedExpandLevel,
        String rootEdmEntityTypeName) {
      this(
          edmTypeMapping,
          edmTablesToMongoDBCollections,
          maxLevel,
          useLookupForLevelGreaterThanOne,
          propagateGraphLookUpJoinKeys,
          throwExceptionOnExpandLevelsExceeded,
          maxAllowedNestedExpandLevel,
          rootEdmEntityTypeName,
          null);
    }

    /**
     * Constructs a new DefaultExpandParserContext.
     *
     * @param edmTypeMapping mapping between EDM type names and their Mongo path resolvers
     * @param edmTablesToMongoDBCollections mapping between EDM entity sets and their MongoDB
     *     collection names
     * @param maxLevel maximum level of recursion for $expand
     * @param useLookupForLevelGreaterThanOne true if the $lookup stage should be used to handle
     *     $level greater than 1
     * @param propagateGraphLookUpJoinKeys true if join keys used for the $graphLookup stage should
     *     be propagated
     * @param throwExceptionOnExpandLevelsExceeded true if an exception should be thrown when expand
     *     levels are exceeded
     * @param maxAllowedNestedExpandLevel the maximum allowed nested expand level
     * @param rootEdmEntityTypeName the root EDM entity type name
     * @param rootEdmMongoContextFacade the root EDM mongo context facade
     */
    public DefaultExpandParserContext(
        Map<String, EdmMongoContextFacade> edmTypeMapping,
        Map<KeyValue<String, String>, String> edmTablesToMongoDBCollections,
        Integer maxLevel,
        boolean useLookupForLevelGreaterThanOne,
        boolean propagateGraphLookUpJoinKeys,
        boolean throwExceptionOnExpandLevelsExceeded,
        Integer maxAllowedNestedExpandLevel,
        String rootEdmEntityTypeName,
        EdmMongoContextFacade rootEdmMongoContextFacade) {
      this(
          edmTypeMapping,
          edmTablesToMongoDBCollections,
          maxLevel,
          useLookupForLevelGreaterThanOne,
          propagateGraphLookUpJoinKeys,
          throwExceptionOnExpandLevelsExceeded,
          maxAllowedNestedExpandLevel,
          rootEdmEntityTypeName,
          rootEdmMongoContextFacade,
          false,
          Collections.emptySet());
    }

    /**
     * Constructs a new DefaultExpandParserContext.
     *
     * @param edmTypeMapping mapping between EDM type names and their Mongo path resolvers
     * @param edmTablesToMongoDBCollections mapping between EDM entity sets and their MongoDB
     *     collection names
     * @param maxLevel maximum level of recursion for $expand
     * @param useLookupForLevelGreaterThanOne true if the $lookup stage should be used to handle
     *     $level greater than 1
     * @param propagateGraphLookUpJoinKeys true if join keys used for the $graphLookup stage should
     *     be propagated
     * @param throwExceptionOnExpandLevelsExceeded true if an exception should be thrown when expand
     *     levels are exceeded
     * @param maxAllowedNestedExpandLevel the maximum allowed nested expand level
     * @param rootEdmEntityTypeName the root EDM entity type name
     * @param rootEdmMongoContextFacade the root EDM mongo context facade
     * @param ignoreGloballyMissingNavigationProperty true if missing navigation properties should
     *     be globally ignored
     * @param ignoreForSpecificExpandElementMissingNavigationProperty set of EDM paths to ignore
     *     missing navigation properties
     */
    public DefaultExpandParserContext(
        Map<String, EdmMongoContextFacade> edmTypeMapping,
        Map<KeyValue<String, String>, String> edmTablesToMongoDBCollections,
        Integer maxLevel,
        boolean useLookupForLevelGreaterThanOne,
        boolean propagateGraphLookUpJoinKeys,
        boolean throwExceptionOnExpandLevelsExceeded,
        Integer maxAllowedNestedExpandLevel,
        String rootEdmEntityTypeName,
        EdmMongoContextFacade rootEdmMongoContextFacade,
        boolean ignoreGloballyMissingNavigationProperty,
        Set<String> ignoreForSpecificExpandElementMissingNavigationProperty) {
      this(
          edmTypeMapping,
          edmTablesToMongoDBCollections,
          maxLevel,
          useLookupForLevelGreaterThanOne,
          propagateGraphLookUpJoinKeys,
          throwExceptionOnExpandLevelsExceeded,
          maxAllowedNestedExpandLevel,
          rootEdmEntityTypeName,
          rootEdmMongoContextFacade,
          ignoreGloballyMissingNavigationProperty,
          ignoreForSpecificExpandElementMissingNavigationProperty,
          false,
          Collections.emptySet());
    }

    /**
     * Constructs a new DefaultExpandParserContext.
     *
     * @param edmTypeMapping mapping between EDM type names and their Mongo path resolvers
     * @param edmTablesToMongoDBCollections mapping between EDM entity sets and their MongoDB
     *     collection names
     * @param maxLevel maximum level of recursion for $expand
     * @param useLookupForLevelGreaterThanOne true if the $lookup stage should be used to handle
     *     $level greater than 1
     * @param propagateGraphLookUpJoinKeys true if join keys used for the $graphLookup stage should
     *     be propagated
     * @param throwExceptionOnExpandLevelsExceeded true if an exception should be thrown when expand
     *     levels are exceeded
     * @param maxAllowedNestedExpandLevel the maximum allowed nested expand level
     * @param rootEdmEntityTypeName the root EDM entity type name
     * @param rootEdmMongoContextFacade the root EDM mongo context facade
     * @param ignoreGloballyMissingNavigationProperty true if missing navigation properties should
     *     be globally ignored
     * @param ignoreForSpecificExpandElementMissingNavigationProperty set of EDM paths to ignore
     *     missing navigation properties
     * @param ignoreGloballyMissingProperty true if missing properties should be globally ignored
     * @param ignoreForSpecificExpandElementMissingProperty set of EDM paths to ignore missing
     *     properties
     */
    public DefaultExpandParserContext(
        Map<String, EdmMongoContextFacade> edmTypeMapping,
        Map<KeyValue<String, String>, String> edmTablesToMongoDBCollections,
        Integer maxLevel,
        boolean useLookupForLevelGreaterThanOne,
        boolean propagateGraphLookUpJoinKeys,
        boolean throwExceptionOnExpandLevelsExceeded,
        Integer maxAllowedNestedExpandLevel,
        String rootEdmEntityTypeName,
        EdmMongoContextFacade rootEdmMongoContextFacade,
        boolean ignoreGloballyMissingNavigationProperty,
        Set<String> ignoreForSpecificExpandElementMissingNavigationProperty,
        boolean ignoreGloballyMissingProperty,
        Set<String> ignoreForSpecificExpandElementMissingProperty) {
      this(
          edmTypeMapping,
          edmTablesToMongoDBCollections,
          maxLevel,
          useLookupForLevelGreaterThanOne,
          propagateGraphLookUpJoinKeys,
          throwExceptionOnExpandLevelsExceeded,
          maxAllowedNestedExpandLevel,
          rootEdmEntityTypeName,
          rootEdmMongoContextFacade,
          ignoreGloballyMissingNavigationProperty,
          ignoreForSpecificExpandElementMissingNavigationProperty,
          ignoreGloballyMissingProperty,
          ignoreForSpecificExpandElementMissingProperty,
          null,
          Collections.emptyMap(),
          Collections.emptyMap());
    }

    /**
     * Constructs a new DefaultExpandParserContext.
     *
     * @param edmTypeMapping mapping between EDM type names and their Mongo path resolvers
     * @param edmTablesToMongoDBCollections mapping between EDM entity sets and their MongoDB
     *     collection names
     * @param maxLevel maximum level of recursion for $expand
     * @param useLookupForLevelGreaterThanOne true if the $lookup stage should be used to handle
     *     $level greater than 1
     * @param propagateGraphLookUpJoinKeys true if join keys used for the $graphLookup stage should
     *     be propagated
     * @param throwExceptionOnExpandLevelsExceeded true if an exception should be thrown when expand
     *     levels are exceeded
     * @param maxAllowedNestedExpandLevel the maximum allowed nested expand level
     * @param rootEdmEntityTypeName the root EDM entity type name
     * @param rootEdmMongoContextFacade the root EDM mongo context facade
     * @param ignoreGloballyMissingNavigationProperty true if missing navigation properties should
     *     be globally ignored
     * @param ignoreForSpecificExpandElementMissingNavigationProperty set of EDM paths to ignore
     *     missing navigation properties
     * @param ignoreGloballyMissingProperty true if missing properties should be globally ignored
     * @param ignoreForSpecificExpandElementMissingProperty set of EDM paths to ignore missing
     *     properties
     * @param globalSearchParser the global ODataSearchToMongoAtlasSearchParser
     * @param navigationPropertySearchParsers mapping between navigation property EDM paths and
     *     their dedicated ODataSearchToMongoAtlasSearchParser instances
     * @param edmTablesToSearchParsers mapping between EDM entity type keys and their dedicated
     *     ODataSearchToMongoAtlasSearchParser instances
     */
    public DefaultExpandParserContext(
        Map<String, EdmMongoContextFacade> edmTypeMapping,
        Map<KeyValue<String, String>, String> edmTablesToMongoDBCollections,
        Integer maxLevel,
        boolean useLookupForLevelGreaterThanOne,
        boolean propagateGraphLookUpJoinKeys,
        boolean throwExceptionOnExpandLevelsExceeded,
        Integer maxAllowedNestedExpandLevel,
        String rootEdmEntityTypeName,
        EdmMongoContextFacade rootEdmMongoContextFacade,
        boolean ignoreGloballyMissingNavigationProperty,
        Set<String> ignoreForSpecificExpandElementMissingNavigationProperty,
        boolean ignoreGloballyMissingProperty,
        Set<String> ignoreForSpecificExpandElementMissingProperty,
        ODataSearchToMongoAtlasSearchParser globalSearchParser,
        Map<String, ODataSearchToMongoAtlasSearchParser> navigationPropertySearchParsers,
        Map<KeyValue<String, String>, ODataSearchToMongoAtlasSearchParser>
            edmTablesToSearchParsers) {
      this(
          edmTypeMapping,
          edmTablesToMongoDBCollections,
          maxLevel,
          useLookupForLevelGreaterThanOne,
          propagateGraphLookUpJoinKeys,
          throwExceptionOnExpandLevelsExceeded,
          maxAllowedNestedExpandLevel,
          rootEdmEntityTypeName,
          rootEdmMongoContextFacade,
          ignoreGloballyMissingNavigationProperty,
          ignoreForSpecificExpandElementMissingNavigationProperty,
          ignoreGloballyMissingProperty,
          ignoreForSpecificExpandElementMissingProperty,
          globalSearchParser,
          navigationPropertySearchParsers,
          edmTablesToSearchParsers,
          null,
          Collections.emptyMap(),
          Collections.emptyMap());
    }

    /**
     * Constructs a new DefaultExpandParserContext.
     *
     * @param edmTypeMapping mapping between EDM type names and their Mongo path resolvers
     * @param edmTablesToMongoDBCollections mapping between EDM entity sets and their MongoDB
     *     collection names
     * @param maxLevel maximum level of recursion for $expand
     * @param useLookupForLevelGreaterThanOne true if the $lookup stage should be used to handle
     *     $level greater than 1
     * @param propagateGraphLookUpJoinKeys true if join keys used for the $graphLookup stage should
     *     be propagated
     * @param throwExceptionOnExpandLevelsExceeded true if an exception should be thrown when expand
     *     levels are exceeded
     * @param maxAllowedNestedExpandLevel the maximum allowed nested expand level
     * @param rootEdmEntityTypeName the root EDM entity type name
     * @param rootEdmMongoContextFacade the root EDM mongo context facade
     * @param ignoreGloballyMissingNavigationProperty true if missing navigation properties should
     *     be globally ignored
     * @param ignoreForSpecificExpandElementMissingNavigationProperty set of EDM paths to ignore
     *     missing navigation properties
     * @param ignoreGloballyMissingProperty true if missing properties should be globally ignored
     * @param ignoreForSpecificExpandElementMissingProperty set of EDM paths to ignore missing
     *     properties
     * @param globalSearchParser the global ODataSearchToMongoAtlasSearchParser
     * @param navigationPropertySearchParsers mapping between navigation property EDM paths and
     *     their dedicated ODataSearchToMongoAtlasSearchParser instances
     * @param edmTablesToSearchParsers mapping between EDM entity type keys and their dedicated
     *     ODataSearchToMongoAtlasSearchParser instances
     * @param globalApplySearchParser the global ApplySearchToMongoPipelineParser
     * @param navigationPropertyApplySearchParsers mapping between navigation property EDM paths and
     *     their dedicated ApplySearchToMongoPipelineParser instances
     * @param edmTablesToApplySearchParsers mapping between EDM entity type keys and their dedicated
     *     ApplySearchToMongoPipelineParser instances
     */
    public DefaultExpandParserContext(
        Map<String, EdmMongoContextFacade> edmTypeMapping,
        Map<KeyValue<String, String>, String> edmTablesToMongoDBCollections,
        Integer maxLevel,
        boolean useLookupForLevelGreaterThanOne,
        boolean propagateGraphLookUpJoinKeys,
        boolean throwExceptionOnExpandLevelsExceeded,
        Integer maxAllowedNestedExpandLevel,
        String rootEdmEntityTypeName,
        EdmMongoContextFacade rootEdmMongoContextFacade,
        boolean ignoreGloballyMissingNavigationProperty,
        Set<String> ignoreForSpecificExpandElementMissingNavigationProperty,
        boolean ignoreGloballyMissingProperty,
        Set<String> ignoreForSpecificExpandElementMissingProperty,
        ODataSearchToMongoAtlasSearchParser globalSearchParser,
        Map<String, ODataSearchToMongoAtlasSearchParser> navigationPropertySearchParsers,
        Map<KeyValue<String, String>, ODataSearchToMongoAtlasSearchParser> edmTablesToSearchParsers,
        ApplySearchToMongoPipelineParser globalApplySearchParser,
        Map<String, ApplySearchToMongoPipelineParser> navigationPropertyApplySearchParsers,
        Map<KeyValue<String, String>, ApplySearchToMongoPipelineParser>
            edmTablesToApplySearchParsers) {
      this(
          edmTypeMapping,
          edmTablesToMongoDBCollections,
          maxLevel,
          useLookupForLevelGreaterThanOne,
          propagateGraphLookUpJoinKeys,
          throwExceptionOnExpandLevelsExceeded,
          maxAllowedNestedExpandLevel,
          rootEdmEntityTypeName,
          rootEdmMongoContextFacade,
          ignoreGloballyMissingNavigationProperty,
          ignoreForSpecificExpandElementMissingNavigationProperty,
          ignoreGloballyMissingProperty,
          ignoreForSpecificExpandElementMissingProperty,
          globalSearchParser,
          navigationPropertySearchParsers,
          edmTablesToSearchParsers,
          globalApplySearchParser,
          navigationPropertyApplySearchParsers,
          edmTablesToApplySearchParsers,
          null,
          Collections.emptyMap(),
          Collections.emptyMap());
    }

    /**
     * Constructs a new DefaultExpandParserContext.
     *
     * @param edmTypeMapping mapping between EDM type names and their Mongo path resolvers
     * @param edmTablesToMongoDBCollections mapping between EDM entity sets and their MongoDB
     *     collection names
     * @param maxLevel maximum level of recursion for $expand
     * @param useLookupForLevelGreaterThanOne true if the $lookup stage should be used to handle
     *     $level greater than 1
     * @param propagateGraphLookUpJoinKeys true if join keys used for the $graphLookup stage should
     *     be propagated
     * @param throwExceptionOnExpandLevelsExceeded true if an exception should be thrown when expand
     *     levels are exceeded
     * @param maxAllowedNestedExpandLevel the maximum allowed nested expand level
     * @param rootEdmEntityTypeName the root EDM entity type name
     * @param rootEdmMongoContextFacade the root EDM mongo context facade
     * @param ignoreGloballyMissingNavigationProperty true if missing navigation properties should
     *     be globally ignored
     * @param ignoreForSpecificExpandElementMissingNavigationProperty set of EDM paths to ignore
     *     missing navigation properties
     * @param ignoreGloballyMissingProperty true if missing properties should be globally ignored
     * @param ignoreForSpecificExpandElementMissingProperty set of EDM paths to ignore missing
     *     properties
     * @param globalSearchParser the global ODataSearchToMongoAtlasSearchParser
     * @param navigationPropertySearchParsers mapping between navigation property EDM paths and
     *     their dedicated ODataSearchToMongoAtlasSearchParser instances
     * @param edmTablesToSearchParsers mapping between EDM entity type keys and their dedicated
     *     ODataSearchToMongoAtlasSearchParser instances
     * @param globalApplySearchParser the global ApplySearchToMongoPipelineParser
     * @param navigationPropertyApplySearchParsers mapping between navigation property EDM paths and
     *     their dedicated ApplySearchToMongoPipelineParser instances
     * @param edmTablesToApplySearchParsers mapping between EDM entity type keys and their dedicated
     *     ApplySearchToMongoPipelineParser instances
     * @param globalLookupSearchParser the global ODataSearchToMongoAtlasSearchLookupParser
     * @param navigationPropertyLookupSearchParsers mapping between navigation property EDM paths
     *     and their dedicated ODataSearchToMongoAtlasSearchLookupParser instances
     * @param edmTablesToLookupSearchParsers mapping between EDM entity type keys and their
     *     dedicated ODataSearchToMongoAtlasSearchLookupParser instances
     */
    public DefaultExpandParserContext(
        Map<String, EdmMongoContextFacade> edmTypeMapping,
        Map<KeyValue<String, String>, String> edmTablesToMongoDBCollections,
        Integer maxLevel,
        boolean useLookupForLevelGreaterThanOne,
        boolean propagateGraphLookUpJoinKeys,
        boolean throwExceptionOnExpandLevelsExceeded,
        Integer maxAllowedNestedExpandLevel,
        String rootEdmEntityTypeName,
        EdmMongoContextFacade rootEdmMongoContextFacade,
        boolean ignoreGloballyMissingNavigationProperty,
        Set<String> ignoreForSpecificExpandElementMissingNavigationProperty,
        boolean ignoreGloballyMissingProperty,
        Set<String> ignoreForSpecificExpandElementMissingProperty,
        ODataSearchToMongoAtlasSearchParser globalSearchParser,
        Map<String, ODataSearchToMongoAtlasSearchParser> navigationPropertySearchParsers,
        Map<KeyValue<String, String>, ODataSearchToMongoAtlasSearchParser> edmTablesToSearchParsers,
        ApplySearchToMongoPipelineParser globalApplySearchParser,
        Map<String, ApplySearchToMongoPipelineParser> navigationPropertyApplySearchParsers,
        Map<KeyValue<String, String>, ApplySearchToMongoPipelineParser>
            edmTablesToApplySearchParsers,
        ODataSearchToMongoAtlasSearchLookupParser globalLookupSearchParser,
        Map<String, ODataSearchToMongoAtlasSearchLookupParser>
            navigationPropertyLookupSearchParsers,
        Map<KeyValue<String, String>, ODataSearchToMongoAtlasSearchLookupParser>
            edmTablesToLookupSearchParsers) {
      this(
          edmTypeMapping,
          edmTablesToMongoDBCollections,
          maxLevel,
          useLookupForLevelGreaterThanOne,
          propagateGraphLookUpJoinKeys,
          throwExceptionOnExpandLevelsExceeded,
          maxAllowedNestedExpandLevel,
          rootEdmEntityTypeName,
          rootEdmMongoContextFacade,
          ignoreGloballyMissingNavigationProperty,
          ignoreForSpecificExpandElementMissingNavigationProperty,
          ignoreGloballyMissingProperty,
          ignoreForSpecificExpandElementMissingProperty,
          globalSearchParser,
          navigationPropertySearchParsers,
          edmTablesToSearchParsers,
          globalApplySearchParser,
          navigationPropertyApplySearchParsers,
          edmTablesToApplySearchParsers,
          globalLookupSearchParser,
          navigationPropertyLookupSearchParsers,
          edmTablesToLookupSearchParsers,
          Collections.emptyMap(),
          Collections.emptyMap());
    }

    /**
     * Constructs a new DefaultExpandParserContext with custom aggregation pipeline enrichers.
     *
     * @param edmTypeMapping mapping between EDM type names and their Mongo path resolvers
     * @param edmTablesToMongoDBCollections mapping between EDM entity sets and their MongoDB
     *     collection names
     * @param maxLevel maximum level of recursion for $expand
     * @param useLookupForLevelGreaterThanOne true if the $lookup stage should be used to handle
     *     $level greater than 1
     * @param propagateGraphLookUpJoinKeys true if join keys used for the $graphLookup stage should
     *     be propagated
     * @param throwExceptionOnExpandLevelsExceeded true if an exception should be thrown when expand
     *     levels are exceeded
     * @param maxAllowedNestedExpandLevel the maximum allowed nested expand level
     * @param rootEdmEntityTypeName the root EDM entity type name
     * @param rootEdmMongoContextFacade the root EDM mongo context facade
     * @param ignoreGloballyMissingNavigationProperty true if missing navigation properties should
     *     be globally ignored
     * @param ignoreForSpecificExpandElementMissingNavigationProperty set of EDM paths to ignore
     *     missing navigation properties
     * @param ignoreGloballyMissingProperty true if missing properties should be globally ignored
     * @param ignoreForSpecificExpandElementMissingProperty set of EDM paths to ignore missing
     *     properties
     * @param globalSearchParser the global ODataSearchToMongoAtlasSearchParser
     * @param navigationPropertySearchParsers mapping between navigation property EDM paths and
     *     their dedicated ODataSearchToMongoAtlasSearchParser instances
     * @param edmTablesToSearchParsers mapping between EDM entity type keys and their dedicated
     *     ODataSearchToMongoAtlasSearchParser instances
     * @param globalApplySearchParser the global ApplySearchToMongoPipelineParser
     * @param navigationPropertyApplySearchParsers mapping between navigation property EDM paths and
     *     their dedicated ApplySearchToMongoPipelineParser instances
     * @param edmTablesToApplySearchParsers mapping between EDM entity type keys and their dedicated
     *     ApplySearchToMongoPipelineParser instances
     * @param globalLookupSearchParser the global ODataSearchToMongoAtlasSearchLookupParser
     * @param navigationPropertyLookupSearchParsers mapping between navigation property EDM paths
     *     and their dedicated ODataSearchToMongoAtlasSearchLookupParser instances
     * @param edmTablesToLookupSearchParsers mapping between EDM entity type keys and their
     *     dedicated ODataSearchToMongoAtlasSearchLookupParser instances
     * @param globalCustomAggregationPipelineEnrichers optional global custom enrichers map
     * @param expandCustomAggregationPipelineEnrichers optional expand custom enrichers map
     * @throws IllegalArgumentException if any enricher map contains a null key
     */
    public DefaultExpandParserContext(
        Map<String, EdmMongoContextFacade> edmTypeMapping,
        Map<KeyValue<String, String>, String> edmTablesToMongoDBCollections,
        Integer maxLevel,
        boolean useLookupForLevelGreaterThanOne,
        boolean propagateGraphLookUpJoinKeys,
        boolean throwExceptionOnExpandLevelsExceeded,
        Integer maxAllowedNestedExpandLevel,
        String rootEdmEntityTypeName,
        EdmMongoContextFacade rootEdmMongoContextFacade,
        boolean ignoreGloballyMissingNavigationProperty,
        Set<String> ignoreForSpecificExpandElementMissingNavigationProperty,
        boolean ignoreGloballyMissingProperty,
        Set<String> ignoreForSpecificExpandElementMissingProperty,
        ODataSearchToMongoAtlasSearchParser globalSearchParser,
        Map<String, ODataSearchToMongoAtlasSearchParser> navigationPropertySearchParsers,
        Map<KeyValue<String, String>, ODataSearchToMongoAtlasSearchParser> edmTablesToSearchParsers,
        ApplySearchToMongoPipelineParser globalApplySearchParser,
        Map<String, ApplySearchToMongoPipelineParser> navigationPropertyApplySearchParsers,
        Map<KeyValue<String, String>, ApplySearchToMongoPipelineParser>
            edmTablesToApplySearchParsers,
        ODataSearchToMongoAtlasSearchLookupParser globalLookupSearchParser,
        Map<String, ODataSearchToMongoAtlasSearchLookupParser>
            navigationPropertyLookupSearchParsers,
        Map<KeyValue<String, String>, ODataSearchToMongoAtlasSearchLookupParser>
            edmTablesToLookupSearchParsers,
        Map<OlingoOperatorType, CustomAggregationPipelineEnrichers>
            globalCustomAggregationPipelineEnrichers,
        Map<OlingoOperatorType, CustomAggregationPipelineEnrichers>
            expandCustomAggregationPipelineEnrichers) {
      this.edmTypeMapping = edmTypeMapping;
      this.edmTablesToMongoDBCollections = edmTablesToMongoDBCollections;
      this.maxLevel = maxLevel;
      this.useLookupForLevelGreaterThanOne = useLookupForLevelGreaterThanOne;
      this.propagateGraphLookUpJoinKeys = propagateGraphLookUpJoinKeys;
      this.throwExceptionOnExpandLevelsExceeded = throwExceptionOnExpandLevelsExceeded;
      this.maxAllowedNestedExpandLevel = maxAllowedNestedExpandLevel;
      this.rootEdmEntityTypeName = rootEdmEntityTypeName;
      this.rootEdmMongoContextFacade = rootEdmMongoContextFacade;
      this.ignoreGloballyMissingNavigationProperty = ignoreGloballyMissingNavigationProperty;
      this.ignoreForSpecificExpandElementMissingNavigationProperty =
          ignoreForSpecificExpandElementMissingNavigationProperty;
      this.ignoreGloballyMissingProperty = ignoreGloballyMissingProperty;
      this.ignoreForSpecificExpandElementMissingProperty =
          ignoreForSpecificExpandElementMissingProperty;
      this.globalSearchParser = globalSearchParser;
      this.navigationPropertySearchParsers = navigationPropertySearchParsers;
      this.edmTablesToSearchParsers = edmTablesToSearchParsers;
      this.globalApplySearchParser = globalApplySearchParser;
      this.navigationPropertyApplySearchParsers = navigationPropertyApplySearchParsers;
      this.edmTablesToApplySearchParsers = edmTablesToApplySearchParsers;
      this.globalLookupSearchParser = globalLookupSearchParser;
      this.navigationPropertyLookupSearchParsers = navigationPropertyLookupSearchParsers;
      this.edmTablesToLookupSearchParsers = edmTablesToLookupSearchParsers;
      this.globalCustomAggregationPipelineEnrichers =
          CustomAggregationPipelineEnrichers.copyMap(globalCustomAggregationPipelineEnrichers);
      this.expandCustomAggregationPipelineEnrichers =
          CustomAggregationPipelineEnrichers.copyMap(expandCustomAggregationPipelineEnrichers);
    }

    @Override
    public Map<String, EdmMongoContextFacade> getEDMTypeMapping() {
      return edmTypeMapping;
    }

    @Override
    public Map<KeyValue<String, String>, String> getEDMTablesToMongoDBCollections() {
      return edmTablesToMongoDBCollections;
    }

    @Override
    public Integer getMaxLevel() {
      return maxLevel;
    }

    @Override
    public boolean isUseLookupForLevelGreaterThanOne() {
      return useLookupForLevelGreaterThanOne;
    }

    @Override
    public boolean propagateGraphLookUpJoinKeys() {
      return propagateGraphLookUpJoinKeys;
    }

    @Override
    public boolean isThrowExceptionOnExpandLevelsExceeded() {
      return throwExceptionOnExpandLevelsExceeded;
    }

    @Override
    public Integer getMaxAllowedNestedExpandLevel() {
      return maxAllowedNestedExpandLevel;
    }

    @Override
    public String getRootEdmEntityTypeName() {
      return rootEdmEntityTypeName;
    }

    @Override
    public EdmMongoContextFacade getRootEdmMongoContextFacade() {
      return rootEdmMongoContextFacade;
    }

    @Override
    public boolean isIgnoreGloballyMissingNavigationProperty() {
      return ignoreGloballyMissingNavigationProperty;
    }

    @Override
    public Set<String> getIgnoreForSpecificExpandElementMissingNavigationProperty() {
      return ignoreForSpecificExpandElementMissingNavigationProperty;
    }

    @Override
    public boolean isIgnoreGloballyMissingProperty() {
      return ignoreGloballyMissingProperty;
    }

    @Override
    public Set<String> getIgnoreForSpecificExpandElementMissingProperty() {
      return ignoreForSpecificExpandElementMissingProperty;
    }

    @Override
    public ODataSearchToMongoAtlasSearchParser getGlobalSearchParser() {
      return globalSearchParser;
    }

    @Override
    public Map<String, ODataSearchToMongoAtlasSearchParser> getNavigationPropertySearchParsers() {
      return navigationPropertySearchParsers;
    }

    @Override
    public Map<KeyValue<String, String>, ODataSearchToMongoAtlasSearchParser>
        getEdmTablesToSearchParsers() {
      return edmTablesToSearchParsers;
    }

    @Override
    public ApplySearchToMongoPipelineParser getGlobalApplySearchParser() {
      return globalApplySearchParser;
    }

    @Override
    public Map<String, ApplySearchToMongoPipelineParser> getNavigationPropertyApplySearchParsers() {
      return navigationPropertyApplySearchParsers;
    }

    @Override
    public Map<KeyValue<String, String>, ApplySearchToMongoPipelineParser>
        getEdmTablesToApplySearchParsers() {
      return edmTablesToApplySearchParsers;
    }

    @Override
    public ODataSearchToMongoAtlasSearchLookupParser getGlobalLookupSearchParser() {
      return globalLookupSearchParser;
    }

    @Override
    public Map<String, ODataSearchToMongoAtlasSearchLookupParser>
        getNavigationPropertyLookupSearchParsers() {
      return navigationPropertyLookupSearchParsers;
    }

    @Override
    public Map<KeyValue<String, String>, ODataSearchToMongoAtlasSearchLookupParser>
        getEdmTablesToLookupSearchParsers() {
      return edmTablesToLookupSearchParsers;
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
      DefaultExpandParserContext that = (DefaultExpandParserContext) o;
      return useLookupForLevelGreaterThanOne == that.useLookupForLevelGreaterThanOne
          && propagateGraphLookUpJoinKeys == that.propagateGraphLookUpJoinKeys
          && throwExceptionOnExpandLevelsExceeded == that.throwExceptionOnExpandLevelsExceeded
          && Objects.equals(edmTypeMapping, that.edmTypeMapping)
          && Objects.equals(edmTablesToMongoDBCollections, that.edmTablesToMongoDBCollections)
          && Objects.equals(maxLevel, that.maxLevel)
          && Objects.equals(maxAllowedNestedExpandLevel, that.maxAllowedNestedExpandLevel)
          && Objects.equals(rootEdmEntityTypeName, that.rootEdmEntityTypeName)
          && Objects.equals(rootEdmMongoContextFacade, that.rootEdmMongoContextFacade)
          && ignoreGloballyMissingNavigationProperty == that.ignoreGloballyMissingNavigationProperty
          && Objects.equals(
              ignoreForSpecificExpandElementMissingNavigationProperty,
              that.ignoreForSpecificExpandElementMissingNavigationProperty)
          && ignoreGloballyMissingProperty == that.ignoreGloballyMissingProperty
          && Objects.equals(
              ignoreForSpecificExpandElementMissingProperty,
              that.ignoreForSpecificExpandElementMissingProperty)
          && Objects.equals(globalSearchParser, that.globalSearchParser)
          && Objects.equals(navigationPropertySearchParsers, that.navigationPropertySearchParsers)
          && Objects.equals(edmTablesToSearchParsers, that.edmTablesToSearchParsers)
          && Objects.equals(globalApplySearchParser, that.globalApplySearchParser)
          && Objects.equals(
              navigationPropertyApplySearchParsers, that.navigationPropertyApplySearchParsers)
          && Objects.equals(edmTablesToApplySearchParsers, that.edmTablesToApplySearchParsers)
          && Objects.equals(globalLookupSearchParser, that.globalLookupSearchParser)
          && Objects.equals(
              navigationPropertyLookupSearchParsers, that.navigationPropertyLookupSearchParsers)
          && Objects.equals(edmTablesToLookupSearchParsers, that.edmTablesToLookupSearchParsers)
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
          edmTypeMapping,
          edmTablesToMongoDBCollections,
          maxLevel,
          useLookupForLevelGreaterThanOne,
          propagateGraphLookUpJoinKeys,
          throwExceptionOnExpandLevelsExceeded,
          maxAllowedNestedExpandLevel,
          rootEdmEntityTypeName,
          rootEdmMongoContextFacade,
          ignoreGloballyMissingNavigationProperty,
          ignoreForSpecificExpandElementMissingNavigationProperty,
          ignoreGloballyMissingProperty,
          ignoreForSpecificExpandElementMissingProperty,
          globalSearchParser,
          navigationPropertySearchParsers,
          edmTablesToSearchParsers,
          globalApplySearchParser,
          navigationPropertyApplySearchParsers,
          edmTablesToApplySearchParsers,
          globalLookupSearchParser,
          navigationPropertyLookupSearchParsers,
          edmTablesToLookupSearchParsers,
          globalCustomAggregationPipelineEnrichers,
          expandCustomAggregationPipelineEnrichers);
    }

    @Override
    public String toString() {
      return "DefaultExpandParserContext{"
          + "edmTypeMapping="
          + edmTypeMapping
          + ", edmTablesToMongoDBCollections="
          + edmTablesToMongoDBCollections
          + ", maxLevel="
          + maxLevel
          + ", useLookupForLevelGreaterThanOne="
          + useLookupForLevelGreaterThanOne
          + ", propagateGraphLookUpJoinKeys="
          + propagateGraphLookUpJoinKeys
          + ", throwExceptionOnExpandLevelsExceeded="
          + throwExceptionOnExpandLevelsExceeded
          + ", maxAllowedNestedExpandLevel="
          + maxAllowedNestedExpandLevel
          + ", rootEdmEntityTypeName='"
          + rootEdmEntityTypeName
          + '\''
          + ", rootEdmMongoContextFacade="
          + rootEdmMongoContextFacade
          + ", ignoreGloballyMissingNavigationProperty="
          + ignoreGloballyMissingNavigationProperty
          + ", ignoreForSpecificExpandElementMissingNavigationProperty="
          + ignoreForSpecificExpandElementMissingNavigationProperty
          + ", ignoreGloballyMissingProperty="
          + ignoreGloballyMissingProperty
          + ", ignoreForSpecificExpandElementMissingProperty="
          + ignoreForSpecificExpandElementMissingProperty
          + ", globalSearchParser="
          + globalSearchParser
          + ", navigationPropertySearchParsers="
          + navigationPropertySearchParsers
          + ", edmTablesToSearchParsers="
          + edmTablesToSearchParsers
          + ", globalApplySearchParser="
          + globalApplySearchParser
          + ", navigationPropertyApplySearchParsers="
          + navigationPropertyApplySearchParsers
          + ", edmTablesToApplySearchParsers="
          + edmTablesToApplySearchParsers
          + ", globalLookupSearchParser="
          + globalLookupSearchParser
          + ", navigationPropertyLookupSearchParsers="
          + navigationPropertyLookupSearchParsers
          + ", edmTablesToLookupSearchParsers="
          + edmTablesToLookupSearchParsers
          + ", globalCustomAggregationPipelineEnrichers="
          + globalCustomAggregationPipelineEnrichers
          + ", expandCustomAggregationPipelineEnrichers="
          + expandCustomAggregationPipelineEnrichers
          + '}';
    }

    /**
     * Returns a new builder for DefaultExpandParserContext.
     *
     * @return the builder instance
     */
    /**
     * Creates a new Builder for DefaultExpandParserContext.
     *
     * @return a new builder
     */
    public static Builder builder() {
      return new Builder();
    }

    /** Builder for {@link DefaultExpandParserContext}. */
    public static class Builder {
      private Map<String, EdmMongoContextFacade> edmTypeMapping = new HashMap<>();
      private Map<KeyValue<String, String>, String> edmTablesToMongoDBCollections = new HashMap<>();
      private Integer maxLevel = DEFAULT_MAX_LEVEL;
      private boolean useLookupForLevelGreaterThanOne = false;
      private boolean propagateGraphLookUpJoinKeys = false;
      private boolean throwExceptionOnExpandLevelsExceeded = false;
      private Integer maxAllowedNestedExpandLevel = null;
      private String rootEdmEntityTypeName = null;
      private EdmMongoContextFacade rootEdmMongoContextFacade = null;
      private boolean ignoreGloballyMissingNavigationProperty = false;
      private Set<String> ignoreForSpecificExpandElementMissingNavigationProperty = new HashSet<>();
      private boolean ignoreGloballyMissingProperty = false;
      private Set<String> ignoreForSpecificExpandElementMissingProperty = new HashSet<>();
      private ODataSearchToMongoAtlasSearchParser globalSearchParser = null;
      private Map<String, ODataSearchToMongoAtlasSearchParser> navigationPropertySearchParsers =
          new HashMap<>();
      private Map<KeyValue<String, String>, ODataSearchToMongoAtlasSearchParser>
          edmTablesToSearchParsers = new HashMap<>();
      private ApplySearchToMongoPipelineParser globalApplySearchParser = null;
      private Map<String, ApplySearchToMongoPipelineParser> navigationPropertyApplySearchParsers =
          new HashMap<>();
      private Map<KeyValue<String, String>, ApplySearchToMongoPipelineParser>
          edmTablesToApplySearchParsers = new HashMap<>();
      private ODataSearchToMongoAtlasSearchLookupParser globalLookupSearchParser = null;
      private Map<String, ODataSearchToMongoAtlasSearchLookupParser>
          navigationPropertyLookupSearchParsers = new HashMap<>();
      private Map<KeyValue<String, String>, ODataSearchToMongoAtlasSearchLookupParser>
          edmTablesToLookupSearchParsers = new HashMap<>();
      private final Map<OlingoOperatorType, CustomAggregationPipelineEnrichers>
          globalCustomAggregationPipelineEnrichers = new LinkedHashMap<>();
      private final Map<OlingoOperatorType, CustomAggregationPipelineEnrichers>
          expandCustomAggregationPipelineEnrichers = new LinkedHashMap<>();

      /**
       * Sets the mapping between EDM type names and their Mongo path resolvers.
       *
       * @param edmTypeMapping the type mapping
       * @return the builder instance
       */
      public Builder withEdmTypeMapping(Map<String, EdmMongoContextFacade> edmTypeMapping) {
        this.edmTypeMapping = edmTypeMapping;
        return this;
      }

      /**
       * Sets the mapping between EDM entity sets and their MongoDB collection names.
       *
       * @param edmTablesToMongoDBCollections the collection mapping
       * @return the builder instance
       */
      public Builder withEdmTablesToMongoDBCollections(
          Map<KeyValue<String, String>, String> edmTablesToMongoDBCollections) {
        this.edmTablesToMongoDBCollections = edmTablesToMongoDBCollections;
        return this;
      }

      /**
       * Sets the maximum level of recursion for $expand.
       *
       * @param maxLevel the maximum level
       * @return the builder instance
       */
      public Builder withMaxLevel(Integer maxLevel) {
        this.maxLevel = maxLevel;
        return this;
      }

      /**
       * Sets whether to use $lookup for $level greater than 1.
       *
       * @param useLookupForLevelGreaterThanOne true to use $lookup
       * @return the builder instance
       */
      public Builder withUseLookupForLevelGreaterThanOne(boolean useLookupForLevelGreaterThanOne) {
        this.useLookupForLevelGreaterThanOne = useLookupForLevelGreaterThanOne;
        return this;
      }

      /**
       * Sets whether to propagate join keys used for the $graphLookup stage.
       *
       * @param propagateGraphLookUpJoinKeys true to propagate join keys
       * @return the builder instance
       */
      public Builder withPropagateGraphLookUpJoinKeys(boolean propagateGraphLookUpJoinKeys) {
        this.propagateGraphLookUpJoinKeys = propagateGraphLookUpJoinKeys;
        return this;
      }

      /**
       * Sets whether to throw an exception when expand levels are exceeded.
       *
       * @param throwExceptionOnExpandLevelsExceeded true to throw an exception
       * @return the builder instance
       */
      public Builder withThrowExceptionOnExpandLevelsExceeded(
          boolean throwExceptionOnExpandLevelsExceeded) {
        this.throwExceptionOnExpandLevelsExceeded = throwExceptionOnExpandLevelsExceeded;
        return this;
      }

      /**
       * Sets the maximum allowed nested expand level.
       *
       * @param maxAllowedNestedExpandLevel the maximum allowed nested expand level
       * @return the builder instance
       */
      public Builder withMaxAllowedNestedExpandLevel(Integer maxAllowedNestedExpandLevel) {
        this.maxAllowedNestedExpandLevel = maxAllowedNestedExpandLevel;
        return this;
      }

      /**
       * Sets the root EDM entity type name.
       *
       * @param rootEdmEntityTypeName the root EDM entity type name
       * @return the builder instance
       */
      public Builder withRootEdmEntityTypeName(String rootEdmEntityTypeName) {
        this.rootEdmEntityTypeName = rootEdmEntityTypeName;
        return this;
      }

      /**
       * Sets the root EDM mongo context facade.
       *
       * @param rootEdmMongoContextFacade the root EDM mongo context facade
       * @return the builder instance
       */
      public Builder withRootEdmMongoContextFacade(
          EdmMongoContextFacade rootEdmMongoContextFacade) {
        this.rootEdmMongoContextFacade = rootEdmMongoContextFacade;
        return this;
      }

      /**
       * Sets whether to globally ignore missing navigation properties.
       *
       * @param ignoreGloballyMissingNavigationProperty true to globally ignore missing navigation
       *     properties
       * @return the builder instance
       */
      public Builder withIgnoreGloballyMissingNavigationProperty(
          boolean ignoreGloballyMissingNavigationProperty) {
        this.ignoreGloballyMissingNavigationProperty = ignoreGloballyMissingNavigationProperty;
        return this;
      }

      /**
       * Sets the EDM paths for which missing navigation properties should be ignored.
       *
       * @param ignoreForSpecificExpandElementMissingNavigationProperty set of EDM paths to ignore
       * @return the builder instance
       */
      public Builder withIgnoreForSpecificExpandElementMissingNavigationProperty(
          Set<String> ignoreForSpecificExpandElementMissingNavigationProperty) {
        this.ignoreForSpecificExpandElementMissingNavigationProperty =
            ignoreForSpecificExpandElementMissingNavigationProperty;
        return this;
      }

      /**
       * Sets whether to globally ignore missing properties.
       *
       * @param ignoreGloballyMissingProperty true to globally ignore missing properties
       * @return the builder instance
       */
      public Builder withIgnoreGloballyMissingProperty(boolean ignoreGloballyMissingProperty) {
        this.ignoreGloballyMissingProperty = ignoreGloballyMissingProperty;
        return this;
      }

      /**
       * Sets the EDM paths for which missing properties should be ignored.
       *
       * @param ignoreForSpecificExpandElementMissingProperty set of EDM paths to ignore
       * @return the builder instance
       */
      public Builder withIgnoreForSpecificExpandElementMissingProperty(
          Set<String> ignoreForSpecificExpandElementMissingProperty) {
        this.ignoreForSpecificExpandElementMissingProperty =
            ignoreForSpecificExpandElementMissingProperty;
        return this;
      }

      /**
       * Sets the global ODataSearchToMongoAtlasSearchParser.
       *
       * @param globalSearchParser the global search parser
       * @return the builder instance
       */
      public Builder withGlobalSearchParser(
          ODataSearchToMongoAtlasSearchParser globalSearchParser) {
        this.globalSearchParser = globalSearchParser;
        return this;
      }

      /**
       * Sets the mapping between navigation property EDM paths and their dedicated
       * ODataSearchToMongoAtlasSearchParser instances.
       *
       * @param navigationPropertySearchParsers mapping of navigation property EDM paths to search
       *     parsers
       * @return the builder instance
       */
      public Builder withNavigationPropertySearchParsers(
          Map<String, ODataSearchToMongoAtlasSearchParser> navigationPropertySearchParsers) {
        this.navigationPropertySearchParsers = navigationPropertySearchParsers;
        return this;
      }

      /**
       * Sets the mapping between EDM entity type keys and their dedicated
       * ODataSearchToMongoAtlasSearchParser instances.
       *
       * @param edmTablesToSearchParsers mapping of EDM entity type keys to search parsers
       * @return the builder instance
       */
      public Builder withEdmTablesToSearchParsers(
          Map<KeyValue<String, String>, ODataSearchToMongoAtlasSearchParser>
              edmTablesToSearchParsers) {
        this.edmTablesToSearchParsers = edmTablesToSearchParsers;
        return this;
      }

      /**
       * Sets the global ApplySearchToMongoPipelineParser.
       *
       * @param globalApplySearchParser the global apply search parser
       * @return the builder instance
       */
      public Builder withGlobalApplySearchParser(
          ApplySearchToMongoPipelineParser globalApplySearchParser) {
        this.globalApplySearchParser = globalApplySearchParser;
        return this;
      }

      /**
       * Sets the mapping between navigation property EDM paths and their dedicated
       * ApplySearchToMongoPipelineParser instances.
       *
       * @param navigationPropertyApplySearchParsers mapping of navigation property EDM paths to
       *     apply search parsers
       * @return the builder instance
       */
      public Builder withNavigationPropertyApplySearchParsers(
          Map<String, ApplySearchToMongoPipelineParser> navigationPropertyApplySearchParsers) {
        this.navigationPropertyApplySearchParsers = navigationPropertyApplySearchParsers;
        return this;
      }

      /**
       * Sets the mapping between EDM entity type keys and their dedicated
       * ApplySearchToMongoPipelineParser instances.
       *
       * @param edmTablesToApplySearchParsers mapping of EDM entity type keys to apply search
       *     parsers
       * @return the builder instance
       */
      public Builder withEdmTablesToApplySearchParsers(
          Map<KeyValue<String, String>, ApplySearchToMongoPipelineParser>
              edmTablesToApplySearchParsers) {
        this.edmTablesToApplySearchParsers = edmTablesToApplySearchParsers;
        return this;
      }

      /**
       * Sets the global ODataSearchToMongoAtlasSearchLookupParser.
       *
       * @param globalLookupSearchParser the global lookup search parser
       * @return the builder instance
       */
      public Builder withGlobalLookupSearchParser(
          ODataSearchToMongoAtlasSearchLookupParser globalLookupSearchParser) {
        this.globalLookupSearchParser = globalLookupSearchParser;
        return this;
      }

      /**
       * Sets the mapping between navigation property EDM paths and their dedicated
       * ODataSearchToMongoAtlasSearchLookupParser instances.
       *
       * @param navigationPropertyLookupSearchParsers mapping of navigation property EDM paths to
       *     lookup search parsers
       * @return the builder instance
       */
      public Builder withNavigationPropertyLookupSearchParsers(
          Map<String, ODataSearchToMongoAtlasSearchLookupParser>
              navigationPropertyLookupSearchParsers) {
        this.navigationPropertyLookupSearchParsers = navigationPropertyLookupSearchParsers;
        return this;
      }

      /**
       * Sets the mapping between EDM entity type keys and their dedicated
       * ODataSearchToMongoAtlasSearchLookupParser instances.
       *
       * @param edmTablesToLookupSearchParsers mapping of EDM entity type keys to lookup search
       *     parsers
       * @return the builder instance
       */
      public Builder withEdmTablesToLookupSearchParsers(
          Map<KeyValue<String, String>, ODataSearchToMongoAtlasSearchLookupParser>
              edmTablesToLookupSearchParsers) {
        this.edmTablesToLookupSearchParsers = edmTablesToLookupSearchParsers;
        return this;
      }

      /**
       * Replaces the global custom aggregation pipeline enrichers map.
       *
       * @param enrichers the map of operator types to enrichers (may be null to clear)
       * @return the builder instance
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
       * Replaces the expand custom aggregation pipeline enrichers map.
       *
       * @param enrichers the map of operator types to enrichers (may be null to clear)
       * @return the builder instance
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
       * @return the builder instance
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
       * @return the builder instance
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
       * @return the builder instance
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
       * @return the builder instance
       * @throws IllegalArgumentException if type or enricher is null
       */
      public Builder addGlobalCustomAggregationPipelineEnricherAfter(
          OlingoOperatorType type, CustomAggregationPipelineEnricher enricher) {
        return addGlobalCustomAggregationPipelineEnricher(
            type, CustomAggregationPipelineEnricherPosition.AFTER, enricher);
      }

      /**
       * Registers an expand-scoped custom aggregation pipeline enricher to execute after the
       * specified operator type.
       *
       * @param type the target operator type
       * @param enricher the custom enricher
       * @return the builder instance
       * @throws IllegalArgumentException if type or enricher is null
       */
      public Builder addExpandCustomAggregationPipelineEnricher(
          OlingoOperatorType type, CustomAggregationPipelineEnricher enricher) {
        return addExpandCustomAggregationPipelineEnricher(
            type, CustomAggregationPipelineEnricherPosition.AFTER, enricher);
      }

      /**
       * Registers an expand-scoped custom aggregation pipeline enricher at the specified position
       * for the target operator type.
       *
       * @param type the target operator type
       * @param position the execution position relative to the operator
       * @param enricher the custom enricher
       * @return the builder instance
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
       * @return the builder instance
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
       * @return the builder instance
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
       * Copies properties from an existing DefaultExpandParserContext.
       *
       * @param defaultExpandParserContext the context to copy from
       * @return the builder instance
       */
      public Builder withDefaultExpandParserContext(
          DefaultExpandParserContext defaultExpandParserContext) {
        this.edmTypeMapping = defaultExpandParserContext.edmTypeMapping;
        this.edmTablesToMongoDBCollections =
            defaultExpandParserContext.edmTablesToMongoDBCollections;
        this.maxLevel = defaultExpandParserContext.maxLevel;
        this.useLookupForLevelGreaterThanOne =
            defaultExpandParserContext.useLookupForLevelGreaterThanOne;
        this.propagateGraphLookUpJoinKeys = defaultExpandParserContext.propagateGraphLookUpJoinKeys;
        this.throwExceptionOnExpandLevelsExceeded =
            defaultExpandParserContext.throwExceptionOnExpandLevelsExceeded;
        this.maxAllowedNestedExpandLevel = defaultExpandParserContext.maxAllowedNestedExpandLevel;
        this.rootEdmEntityTypeName = defaultExpandParserContext.rootEdmEntityTypeName;
        this.rootEdmMongoContextFacade = defaultExpandParserContext.rootEdmMongoContextFacade;
        this.ignoreGloballyMissingNavigationProperty =
            defaultExpandParserContext.ignoreGloballyMissingNavigationProperty;
        this.ignoreForSpecificExpandElementMissingNavigationProperty =
            defaultExpandParserContext.ignoreForSpecificExpandElementMissingNavigationProperty;
        this.ignoreGloballyMissingProperty =
            defaultExpandParserContext.ignoreGloballyMissingProperty;
        this.ignoreForSpecificExpandElementMissingProperty =
            defaultExpandParserContext.ignoreForSpecificExpandElementMissingProperty;
        this.globalSearchParser = defaultExpandParserContext.globalSearchParser;
        this.navigationPropertySearchParsers =
            defaultExpandParserContext.navigationPropertySearchParsers;
        this.edmTablesToSearchParsers = defaultExpandParserContext.edmTablesToSearchParsers;
        this.globalApplySearchParser = defaultExpandParserContext.globalApplySearchParser;
        this.navigationPropertyApplySearchParsers =
            defaultExpandParserContext.navigationPropertyApplySearchParsers;
        this.edmTablesToApplySearchParsers =
            defaultExpandParserContext.edmTablesToApplySearchParsers;
        this.globalLookupSearchParser = defaultExpandParserContext.globalLookupSearchParser;
        this.navigationPropertyLookupSearchParsers =
            defaultExpandParserContext.navigationPropertyLookupSearchParsers;
        this.edmTablesToLookupSearchParsers =
            defaultExpandParserContext.edmTablesToLookupSearchParsers;
        this.globalCustomAggregationPipelineEnrichers.clear();
        this.globalCustomAggregationPipelineEnrichers.putAll(
            defaultExpandParserContext.globalCustomAggregationPipelineEnrichers);
        this.expandCustomAggregationPipelineEnrichers.clear();
        this.expandCustomAggregationPipelineEnrichers.putAll(
            defaultExpandParserContext.expandCustomAggregationPipelineEnrichers);
        return this;
      }

      /**
       * Builds a new DefaultExpandParserContext.
       *
       * @return a new DefaultExpandParserContext
       */
      public DefaultExpandParserContext build() {
        return new DefaultExpandParserContext(
            edmTypeMapping,
            edmTablesToMongoDBCollections,
            maxLevel,
            useLookupForLevelGreaterThanOne,
            propagateGraphLookUpJoinKeys,
            throwExceptionOnExpandLevelsExceeded,
            maxAllowedNestedExpandLevel,
            rootEdmEntityTypeName,
            rootEdmMongoContextFacade,
            ignoreGloballyMissingNavigationProperty,
            ignoreForSpecificExpandElementMissingNavigationProperty,
            ignoreGloballyMissingProperty,
            ignoreForSpecificExpandElementMissingProperty,
            globalSearchParser,
            navigationPropertySearchParsers,
            edmTablesToSearchParsers,
            globalApplySearchParser,
            navigationPropertyApplySearchParsers,
            edmTablesToApplySearchParsers,
            globalLookupSearchParser,
            navigationPropertyLookupSearchParsers,
            edmTablesToLookupSearchParsers,
            globalCustomAggregationPipelineEnrichers,
            expandCustomAggregationPipelineEnrichers);
      }
    }
  }
}
