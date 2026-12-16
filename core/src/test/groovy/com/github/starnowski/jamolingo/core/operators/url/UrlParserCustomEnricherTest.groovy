package com.github.starnowski.jamolingo.core.operators.url

import com.github.starnowski.jamolingo.common.beans.KeyValue
import com.github.starnowski.jamolingo.core.AbstractSpecification
import com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnricher
import com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnricherPosition
import com.github.starnowski.jamolingo.core.operators.DefaultCustomOperatorResult
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType
import com.github.starnowski.jamolingo.core.operators.UsedNavigationProperty
import com.github.starnowski.jamolingo.core.operators.expand.CannotHandleExpandWithCustomEnrichersByGraphLookupException
import com.github.starnowski.jamolingo.core.operators.expand.ODataExpandToMongoAggregationPipelineParser
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchLookupParser
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchOptions
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchParser
import com.github.starnowski.jamolingo.core.operators.search.SearchDocumentForQueryStringFactory
import com.github.starnowski.jamolingo.core.utils.DefaultNavigationPropertyLookupContext
import org.apache.olingo.commons.api.edm.Edm
import org.apache.olingo.server.api.OData
import org.apache.olingo.server.api.uri.UriInfo
import org.apache.olingo.server.api.uri.queryoption.search.SearchExpression
import org.apache.olingo.server.core.uri.parser.Parser
import org.bson.Document
import org.bson.conversions.Bson
import spock.lang.Unroll

class UrlParserCustomEnricherTest extends AbstractSpecification {

    private static Document markerStage(String marker) {
        return new Document('$match', new Document(marker, true))
    }

    private static CustomAggregationPipelineEnricher stageEnricher(String marker) {
        return { UriInfo uriInfo, ctx ->
            DefaultCustomOperatorResult.builder()
                    .withStageObjects([markerStage(marker)])
                    .build()
        }
    }

    private static SearchDocumentForQueryStringFactory createSearchFactory() {
        return new SearchDocumentForQueryStringFactory() {
            @Override
            Bson build(
                    SearchExpression searchExpression,
                    SearchDocumentForQueryStringFactory.QueryStringParsingResult queryStringParsingResult,
                    ODataSearchToMongoAtlasSearchOptions options) {
                return new Document("index", "atlas_search_index")
                        .append("queryString", new Document("query", queryStringParsingResult.getQuery())
                                .append("defaultPath", "name"))
            }
        }
    }

    private static ODataSearchToMongoAtlasSearchParser createPrimarySearchParser() {
        return new ODataSearchToMongoAtlasSearchParser(createSearchFactory())
    }

    private static ODataSearchToMongoAtlasSearchLookupParser createLookupSearchParser() {
        return ODataSearchToMongoAtlasSearchLookupParser.builder()
                .withCollectionName("treeType1s")
                .withAsPropertyName("searchMeta")
                .withSearchDocumentFactory(createSearchFactory())
                .build()
    }

    def "should execute BEFORE and AFTER enrichers in exact evaluation order for every operator in LIST, COUNT, and LIST_COUNT modes"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        String query = "\$apply=filter(index gt 0)" +
                "&\$search=hello" +
                "&\$filter=categoryId eq 1" +
                "&\$count=true" +
                "&\$orderby=index asc" +
                "&\$skip=2" +
                "&\$top=5" +
                "&\$expand=category" +
                "&\$select=_id,index"
        UriInfo uriInfo = new Parser(edm, OData.newInstance()).parseUri("treeType1s", query, null, null)

        def builder = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST, UrlParserMode.COUNT, UrlParserMode.LIST_COUNT)
                .withSearchParser(createPrimarySearchParser())
                .withLookupSearchParser(createLookupSearchParser())

        def allOps = [
                OlingoOperatorType.APPLY,
                OlingoOperatorType.SEARCH,
                OlingoOperatorType.FILTER,
                OlingoOperatorType.COUNT,
                OlingoOperatorType.ORDERBY,
                OlingoOperatorType.SKIP,
                OlingoOperatorType.TOP,
                OlingoOperatorType.EXPAND,
                OlingoOperatorType.SELECT,
                OlingoOperatorType.URL_LIST,
                OlingoOperatorType.URL_COUNT,
                OlingoOperatorType.URL_LIST_COUNT
        ]
        allOps.each { op ->
            builder.addRootCustomAggregationPipelineEnricherBefore(op, stageEnricher("before_" + op.name()))
            builder.addRootCustomAggregationPipelineEnricherAfter(op, stageEnricher("after_" + op.name()))
        }

        def tested = new UrlParser()

        when:
        def results = tested.parse(uriInfo, builder.build())

        then:
        results.size() == 3

        // 1. LIST mode
        def listResult = results[0]
        listResult.getOperatorType() == OlingoOperatorType.URL_LIST
        listResult.getNestedOperatorResults().collect {
            it.getOperatorType() == OlingoOperatorType.CUSTOM
                    ? ((Document) it.getStageObjects()[0]).get('$match', Document).keySet().iterator().next()
                    : it.getOperatorType().name()
        } == [
                "before_URL_LIST",
                "before_APPLY", "APPLY", "after_APPLY",
                "before_SEARCH", "SEARCH", "after_SEARCH",
                "before_FILTER", "FILTER", "after_FILTER",
                "before_ORDERBY", "ORDERBY", "after_ORDERBY",
                "before_SKIP", "SKIP", "after_SKIP",
                "before_TOP", "TOP", "after_TOP",
                "before_EXPAND", "EXPAND", "after_EXPAND",
                "before_SELECT", "SELECT", "after_SELECT",
                "after_URL_LIST"
        ]

        // 2. COUNT mode
        def countResult = results[1]
        countResult.getOperatorType() == OlingoOperatorType.URL_COUNT
        countResult.getNestedOperatorResults().collect {
            it.getOperatorType() == OlingoOperatorType.CUSTOM
                    ? ((Document) it.getStageObjects()[0]).get('$match', Document).keySet().iterator().next()
                    : it.getOperatorType().name()
        } == [
                "before_URL_COUNT",
                "before_APPLY", "APPLY", "after_APPLY",
                "before_SEARCH", "SEARCH", "after_SEARCH",
                "before_FILTER", "FILTER", "after_FILTER",
                "before_COUNT", "COUNT", "after_COUNT",
                "after_URL_COUNT"
        ]

        // 3. LIST_COUNT mode
        def listCountResult = results[2]
        listCountResult.getOperatorType() == OlingoOperatorType.URL_LIST_COUNT
        listCountResult.getNestedOperatorResults().collect {
            it.getOperatorType() == OlingoOperatorType.CUSTOM
                    ? ((Document) it.getStageObjects()[0]).get('$match', Document).keySet().iterator().next()
                    : it.getOperatorType().name()
        } == [
                "before_URL_LIST_COUNT",
                "before_APPLY", "APPLY", "after_APPLY",
                "before_SEARCH", "SEARCH", "after_SEARCH",
                "before_FILTER", "FILTER", "after_FILTER",
                "URL_LIST_COUNT",
                "after_URL_LIST_COUNT"
        ]

        // Verify $facet count and list branches and post-facet stage
        listCountResult.getFacetOperatorResults().get(UrlResult.FACET_COUNT_KEY).collect {
            it.getOperatorType() == OlingoOperatorType.CUSTOM
                    ? ((Document) it.getStageObjects()[0]).get('$match', Document).keySet().iterator().next()
                    : it.getOperatorType().name()
        } == ["before_COUNT", "COUNT", "after_COUNT"]

        listCountResult.getFacetOperatorResults().get(UrlResult.FACET_LIST_KEY).collect {
            it.getOperatorType() == OlingoOperatorType.CUSTOM
                    ? ((Document) it.getStageObjects()[0]).get('$match', Document).keySet().iterator().next()
                    : it.getOperatorType().name()
        } == [
                "before_ORDERBY", "ORDERBY", "after_ORDERBY",
                "before_SKIP", "SKIP", "after_SKIP",
                "before_TOP", "TOP", "after_TOP",
                "before_EXPAND", "EXPAND", "after_EXPAND",
                "before_SELECT", "SELECT", "after_SELECT"
        ]

        // Last stage in LIST_COUNT pipeline is after_URL_LIST_COUNT, preceded by $facet
        listCountResult.getStageObjects().last() == markerStage("after_URL_LIST_COUNT")
        ((Document) listCountResult.getStageObjects()[listCountResult.getStageObjects().size() - 2]).containsKey('$facet')
        def facetDoc = ((Document) listCountResult.getStageObjects()[listCountResult.getStageObjects().size() - 2]).get('$facet', Document)
        def countBranchStages = facetDoc.getList(UrlResult.FACET_COUNT_KEY, Bson)
        countBranchStages[0] == markerStage("before_COUNT")
        countBranchStages[2] == markerStage("after_COUNT")
    }

    def "should execute enrichers even when corresponding OData query options are absent from UriInfo"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance()).parseUri("treeType1s", "", null, null)
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .addRootCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER, stageEnricher("tenant_filter"))
                .addRootCustomAggregationPipelineEnricherAfter(OlingoOperatorType.SELECT, stageEnricher("default_proj"))
                .addRootCustomAggregationPipelineEnricherBefore(OlingoOperatorType.COUNT, stageEnricher("should_not_run_in_list"))
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)

        then:
        result.getStageObjects() == [markerStage("tenant_filter"), markerStage("default_proj")]
        result.getNestedOperatorResults().size() == 2
        result.getNestedOperatorResults().every { it.getOperatorType() == OlingoOperatorType.CUSTOM }
    }

    def "should ignore null and empty-stage enricher results without adding empty entries"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance()).parseUri("treeType1s", "\$filter=index eq 1", null, null)
        def invocations = []
        CustomAggregationPipelineEnricher nullEnricher = { uri, ctx ->
            invocations << "null"
            return null
        }
        CustomAggregationPipelineEnricher emptyEnricher = { uri, ctx ->
            invocations << "empty"
            return DefaultCustomOperatorResult.builder().withStageObjects([]).build()
        }
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .addRootCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER, nullEnricher)
                .addRootCustomAggregationPipelineEnricherAfter(OlingoOperatorType.FILTER, emptyEnricher)
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)

        then:
        invocations == ["null", "empty"]
        result.getStageObjects().size() == 1
        result.getNestedOperatorResults().size() == 1
        result.getNestedOperatorResults()[0].getOperatorType() == OlingoOperatorType.FILTER
    }

    def "should preserve registration order for multiple enrichers within the same scope, operatorType, and position"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance()).parseUri("treeType1s", "\$filter=index eq 1", null, null)
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .addRootCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER, stageEnricher("b1"))
                .addRootCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER, stageEnricher("b2"))
                .addRootCustomAggregationPipelineEnricherAfter(OlingoOperatorType.FILTER, stageEnricher("a1"))
                .addRootCustomAggregationPipelineEnricher(OlingoOperatorType.FILTER, stageEnricher("a2"))
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)

        then:
        result.getStageObjects().size() == 5
        result.getStageObjects()[0] == markerStage("b1")
        result.getStageObjects()[1] == markerStage("b2")
        result.getStageObjects()[3] == markerStage("a1")
        result.getStageObjects()[4] == markerStage("a2")
    }

    def "should apply Root-over-Global override per (operatorType, position) while keeping Global fallback for non-overridden slots and Expand"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", "\$filter=index eq 1&\$expand=category", null, null)

        def globalBeforeCalls = 0
        CustomAggregationPipelineEnricher globalFilterBefore = { uri, ctx ->
            globalBeforeCalls++
            DefaultCustomOperatorResult.builder().withStageObjects([markerStage("global_filter_before")]).build()
        }
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .addGlobalCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER, globalFilterBefore)
                .addGlobalCustomAggregationPipelineEnricherAfter(OlingoOperatorType.FILTER, stageEnricher("global_filter_after"))
                .addRootCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER, stageEnricher("root_filter_before"))
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)

        then:
        // Global BEFORE FILTER should NOT be invoked at root, only once inside $expand=category
        globalBeforeCalls == 1

        // Root stages: root_filter_before -> $filter -> global_filter_after -> $lookup(category) -> $unwind(category)
        result.getStageObjects().size() == 5
        result.getStageObjects()[0] == markerStage("root_filter_before")
        result.getStageObjects()[2] == markerStage("global_filter_after")
        ((Document) result.getStageObjects()[4]).containsKey('$unwind')

        // Inside $expand=category, Global BEFORE and Global AFTER both execute
        def lookupDoc = ((Document) result.getStageObjects()[3]).get('$lookup', Document)
        def lookupPipeline = lookupDoc.getList("pipeline", Bson)
        lookupPipeline == [markerStage("global_filter_before"), markerStage("global_filter_after")]
    }

    def "should apply Expand-over-Global override inside expand while keeping Global at root, and isolate Root and Expand scopes"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", "\$expand=category", null, null)

        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .addGlobalCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER, stageEnricher("global_filter_before"))
                .addRootCustomAggregationPipelineEnricherAfter(OlingoOperatorType.FILTER, stageEnricher("root_only_after"))
                .addExpandCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER, stageEnricher("expand_override_before"))
                .addExpandCustomAggregationPipelineEnricherAfter(OlingoOperatorType.SELECT, stageEnricher("expand_only_select_after"))
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)

        then:
        // At root: Global BEFORE FILTER runs (not overridden by Root), Root AFTER FILTER runs, Expand enrichers do NOT run
        // Stages: global_filter_before -> root_only_after -> $lookup(category) -> $unwind(category)
        result.getStageObjects().size() == 4
        result.getStageObjects()[0] == markerStage("global_filter_before")
        result.getStageObjects()[1] == markerStage("root_only_after")
        ((Document) result.getStageObjects()[3]).containsKey('$unwind')

        // Inside $expand=category: Expand overrides Global BEFORE FILTER; Root AFTER FILTER does NOT run; Expand AFTER SELECT runs
        def lookupDoc = ((Document) result.getStageObjects()[2]).get('$lookup', Document)
        def lookupPipeline = lookupDoc.getList("pipeline", Bson)
        lookupPipeline == [markerStage("expand_override_before"), markerStage("expand_only_select_after")]
    }

    def "should pass exact UriInfo and CustomAggregationPipelineEnricherContext to both root and expand enrichers"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", "\$expand=category", null, null)

        def capturedRoot = []
        def capturedExpand = []
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .addRootCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER) { uri, ctx ->
                    capturedRoot << [uri: uri, type: ctx.getOperatorType(), pos: ctx.getPosition()]
                    return DefaultCustomOperatorResult.builder().withStageObjects([markerStage("r")]).build()
                }
                .addExpandCustomAggregationPipelineEnricherAfter(OlingoOperatorType.ORDERBY) { uri, ctx ->
                    capturedExpand << [uri: uri, type: ctx.getOperatorType(), pos: ctx.getPosition()]
                    return DefaultCustomOperatorResult.builder().withStageObjects([markerStage("e")]).build()
                }
                .build()
        def tested = new UrlParser()

        when:
        tested.parse(uriInfo, context)

        then:
        capturedRoot.size() == 1
        capturedRoot[0].uri.is(uriInfo)
        capturedRoot[0].type == OlingoOperatorType.FILTER
        capturedRoot[0].pos == CustomAggregationPipelineEnricherPosition.BEFORE

        capturedExpand.size() == 1
        capturedExpand[0].uri.is(uriInfo)
        capturedExpand[0].type == OlingoOperatorType.ORDERBY
        capturedExpand[0].pos == CustomAggregationPipelineEnricherPosition.AFTER
    }

    @Unroll
    def "should switch \$search to lookupSearchParser when #triggerOp #triggerPos enricher emits stages"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance()).parseUri("treeType1s", "\$search=hello", null, null)
        def contextWithLookup = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withSearchParser(createPrimarySearchParser())
                .withLookupSearchParser(createLookupSearchParser())
                .addRootCustomAggregationPipelineEnricher(triggerOp, triggerPos, stageEnricher("early_stage"))
                .build()
        def contextWithoutLookup = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withSearchParser(createPrimarySearchParser())
                .addRootCustomAggregationPipelineEnricher(triggerOp, triggerPos, stageEnricher("early_stage"))
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, contextWithLookup).get(0)

        then:
        result.getStageObjects()[0] == markerStage("early_stage")
        // lookupSearchParser emits $lookup stage instead of primary $search stage
        ((Document) result.getStageObjects()[1]).containsKey('$lookup')

        when:
        tested.parse(uriInfo, contextWithoutLookup)

        then:
        thrown(IllegalArgumentException)

        where:
        triggerOp                 | triggerPos
        OlingoOperatorType.APPLY  | CustomAggregationPipelineEnricherPosition.BEFORE
        OlingoOperatorType.APPLY  | CustomAggregationPipelineEnricherPosition.AFTER
        OlingoOperatorType.SEARCH | CustomAggregationPipelineEnricherPosition.BEFORE
    }

    def "should merge UrlParserContext Global and Expand enrichers with user-provided ExpandParserContext without mutating original"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", "\$expand=category", null, null)

        def originalExpandContext = ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .withEdmTablesToMongoDBCollections([(new KeyValue<>("MyService", "Category")): "custom_categories"])
                .addGlobalCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER, stageEnricher("expand_ctx_global_before"))
                .addExpandCustomAggregationPipelineEnricherAfter(OlingoOperatorType.FILTER, stageEnricher("expand_ctx_expand_after"))
                .build()

        def urlContext = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withExpandParserContext(originalExpandContext)
                .addGlobalCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER, stageEnricher("url_ctx_global_before"))
                .addExpandCustomAggregationPipelineEnricherAfter(OlingoOperatorType.FILTER, stageEnricher("url_ctx_expand_after"))
                .addRootCustomAggregationPipelineEnricherBefore(OlingoOperatorType.SELECT, stageEnricher("root_must_not_leak"))
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, urlContext).get(0)

        then:
        // Original ExpandParserContext was not mutated
        originalExpandContext.getGlobalCustomAggregationPipelineEnrichers().get(OlingoOperatorType.FILTER).getBefore().size() == 1
        originalExpandContext.getExpandCustomAggregationPipelineEnrichers().get(OlingoOperatorType.FILTER).getAfter().size() == 1

        // Custom collection mapping from originalExpandContext is preserved
        def lookupStage = result.getStageObjects().find { ((Document) it).containsKey('$lookup') } as Document
        def lookupDoc = lookupStage.get('$lookup', Document)
        lookupDoc.getString("from") == "custom_categories"

        // Merged Global + Expand enrichers both execute inside $expand, without Root enricher leaking
        def lookupPipeline = lookupDoc.getList("pipeline", Bson)
        lookupPipeline == [
                markerStage("url_ctx_global_before"),
                markerStage("expand_ctx_global_before"),
                markerStage("url_ctx_expand_after"),
                markerStage("expand_ctx_expand_after")
        ]
    }

    def "should aggregate metadata from custom enricher results into UrlResult across LIST, COUNT, and LIST_COUNT modes"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance()).parseUri("treeType1s", "", null, null)
        def navProp = UsedNavigationProperty.builder()
                .withEdmPath("category")
                .withMongoPath("category")
                .withEdmPropertyName("category")
                .withEdmEntityFullName("MyService.Category")
                .withCollection(false)
                .withLocalKeyProperty("categoryId")
                .withForeignKeyProperty("_id")
                .build()

        CustomAggregationPipelineEnricher metadataEnricher = { uri, ctx ->
            DefaultCustomOperatorResult.builder()
                    .withStageObjects([markerStage("meta")])
                    .withUsedMongoDocumentProperties(["tenantId"])
                    .withWrittenMongoDocumentProperties(["enrichedFlag"])
                    .withAddedMongoDocumentProperties(["enrichedFlag"])
                    .withRemovedMongoDocumentProperties(["internalSecret"])
                    .withDocumentShapeRedefined(true)
                    .withUsedNavigationProperties([navProp])
                    .build()
        }

        CustomAggregationPipelineEnricher postFacetEnricher = { uri, ctx ->
            DefaultCustomOperatorResult.builder()
                    .withStageObjects([new Document('$addFields', new Document("postFacetField", 1))])
                    .withWrittenMongoDocumentProperties(["postFacetField"])
                    .withAddedMongoDocumentProperties(["postFacetField"])
                    .build()
        }

        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST, UrlParserMode.COUNT, UrlParserMode.LIST_COUNT)
                .addRootCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER, metadataEnricher)
                .addRootCustomAggregationPipelineEnricherAfter(OlingoOperatorType.URL_LIST_COUNT, postFacetEnricher)
                .build()
        def tested = new UrlParser()

        when:
        def results = tested.parse(uriInfo, context)

        then:
        // LIST
        results[0].getUsedMongoDocumentProperties() == ["tenantId"]
        results[0].getWrittenMongoDocumentProperties() == ["enrichedFlag"]
        results[0].getAddedMongoDocumentProperties() == ["enrichedFlag"]
        results[0].getRemovedMongoDocumentProperties() == ["internalSecret"]
        results[0].isDocumentShapeRedefined()
        results[0].getUsedNavigationProperties() == [navProp]

        // COUNT
        results[1].getUsedMongoDocumentProperties() == ["tenantId"]
        results[1].getWrittenMongoDocumentProperties().contains("enrichedFlag")
        results[1].getAddedMongoDocumentProperties().contains("enrichedFlag")
        results[1].getRemovedMongoDocumentProperties() == ["internalSecret"]
        results[1].isDocumentShapeRedefined()
        results[1].getUsedNavigationProperties() == [navProp]

        // LIST_COUNT
        results[2].getUsedMongoDocumentProperties() == ["tenantId"]
        results[2].getWrittenMongoDocumentProperties().containsAll(["enrichedFlag", "postFacetField"])
        results[2].getAddedMongoDocumentProperties().containsAll(["enrichedFlag", "postFacetField"])
        results[2].getRemovedMongoDocumentProperties() == ["internalSecret"]
        results[2].isDocumentShapeRedefined()
        results[2].getUsedNavigationProperties() == [navProp]
    }

    def "should execute BEFORE FILTER enricher ahead of auto-navigation lookup stages"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_url_auto_nav_lookups.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("mainItems", "\$filter=filterRef/status eq 'ACTIVE'", null, null)
        def navLookupContext = DefaultNavigationPropertyLookupContext.builder()
                .withRootEdmEntityTypeName("MyService.MainItem")
                .withEdmTablesToMongoDBCollections([
                        (new KeyValue<>("MyService", "MainItem")) : "mainItems",
                        (new KeyValue<>("MyService", "FilterRef")): "filterRefs"
                ])
                .build()
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withNavigationPropertyLookupContext(navLookupContext)
                .withAutoNavigationLookupsStageBuilderConfig(
                        DefaultAutoNavigationLookupsStageBuilderConfig.builder().withFilter(true).build())
                .addRootCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER, stageEnricher("tenant_guard"))
                .addRootCustomAggregationPipelineEnricherAfter(OlingoOperatorType.FILTER, stageEnricher("post_filter"))
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)
        def stages = result.getStageObjects()

        then:
        // Expected order: BEFORE FILTER -> $lookup -> $unwind -> $filter -> AFTER FILTER -> $unset
        stages[0] == markerStage("tenant_guard")
        ((Document) stages[1]).containsKey('$lookup')
        ((Document) stages[2]).containsKey('$unwind')
        ((Document) stages[3]).containsKey('$match')
        stages[4] == markerStage("post_filter")
        ((Document) stages[5]).containsKey('$unset')
    }

    @Unroll
    def "should throw CannotHandleExpandWithCustomEnrichersByGraphLookupException in UrlParser when #scenario with graphLookup: #query"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", query, null, null)

        def contextBuilder = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)

        if (scenario == "url global enricher") {
            contextBuilder.addGlobalCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER, stageEnricher("global_guard"))
        } else if (scenario == "url expand enricher") {
            contextBuilder.addExpandCustomAggregationPipelineEnricherAfter(OlingoOperatorType.ORDERBY, stageEnricher("expand_guard"))
        } else if (scenario == "nested expandContext enricher") {
            contextBuilder.withExpandParserContext(
                    ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                            .withUseLookupForLevelGreaterThanOne(false)
                            .addExpandCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER, stageEnricher("nested_ctx_guard"))
                            .build())
        }

        def tested = new UrlParser()

        when:
        tested.parse(uriInfo, contextBuilder.build())

        then:
        def e = thrown(CannotHandleExpandWithCustomEnrichersByGraphLookupException)
        e.getEdmPath() == expectedEdmPath

        where:
        scenario                         | query                                                 | expectedEdmPath
        "url global enricher"            | '$expand=children($levels=2)'                         | 'children'
        "url global enricher"            | '$expand=children($levels=max)'                       | 'children'
        "url expand enricher"            | '$expand=children($levels=2)'                         | 'children'
        "url expand enricher"            | '$expand=treeType2s($expand=treeType3s($levels=max))' | 'treeType2s.treeType3s'
        "nested expandContext enricher"  | '$expand=children($levels=2)'                         | 'children'
    }

    @Unroll
    def "should not throw CannotHandleExpandWithCustomEnrichersByGraphLookupException in UrlParser when #scenario"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", '$expand=children($levels=2)', null, null)

        def contextBuilder = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)

        if (scenario == "only root enrichers configured") {
            contextBuilder
                    .addRootCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER, stageEnricher("root_filter"))
                    .addRootCustomAggregationPipelineEnricherBefore(OlingoOperatorType.EXPAND, stageEnricher("root_before_expand"))
                    .addRootCustomAggregationPipelineEnricherAfter(OlingoOperatorType.EXPAND, stageEnricher("root_after_expand"))
        } else if (scenario == "only global root-only operator enrichers configured") {
            contextBuilder
                    .addGlobalCustomAggregationPipelineEnricherBefore(OlingoOperatorType.COUNT, stageEnricher("global_count"))
                    .addGlobalCustomAggregationPipelineEnricherAfter(OlingoOperatorType.URL_LIST, stageEnricher("global_url_list"))
        } else if (scenario == "useLookupForLevelGreaterThanOne=true with global enricher") {
            contextBuilder
                    .addGlobalCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER, stageEnricher("global_filter"))
                    .withExpandParserContext(
                            ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                                    .withUseLookupForLevelGreaterThanOne(true)
                                    .build())
        }

        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, contextBuilder.build()).get(0)

        then:
        noExceptionThrown()
        result != null
        if (scenario == "only root enrichers configured") {
            def stages = result.getStageObjects()
            stages[0] == markerStage("root_filter")
            stages[1] == markerStage("root_before_expand")
            ((Document) stages[2]).containsKey('$graphLookup')
            stages[-1] == markerStage("root_after_expand")
        } else if (scenario == "useLookupForLevelGreaterThanOne=true with global enricher") {
            def stages = result.getStageObjects()
            stages[0] == markerStage("global_filter")
            def level1Lookup = ((Document) stages[1]).get('$lookup', Document)
            def level1Pipeline = level1Lookup.getList("pipeline", Bson)
            level1Pipeline[0] == markerStage("global_filter")
            def level2Lookup = ((Document) level1Pipeline[1]).get('$lookup', Document)
            level2Lookup.getList("pipeline", Bson) == [markerStage("global_filter")]
        }

        where:
        scenario << [
                "only root enrichers configured",
                "only global root-only operator enrichers configured",
                "useLookupForLevelGreaterThanOne=true with global enricher"
        ]
    }
}
