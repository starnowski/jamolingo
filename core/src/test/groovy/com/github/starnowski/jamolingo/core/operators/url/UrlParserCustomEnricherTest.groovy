package com.github.starnowski.jamolingo.core.operators.url

import com.github.starnowski.jamolingo.common.beans.KeyValue
import com.github.starnowski.jamolingo.core.AbstractSpecification
import com.github.starnowski.jamolingo.core.api.EdmMongoContextFacade
import com.github.starnowski.jamolingo.core.context.DefaultEdmMongoContextFacade
import com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnricher
import com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnricherContext
import com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnricherPosition
import com.github.starnowski.jamolingo.core.operators.DefaultCustomOperatorResult
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult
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

    def "should populate enriched context snapshots across all 13 operator hooks in LIST, COUNT, and LIST_COUNT modes"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        String query = "\$apply=filter(index gt 0)" +
                "&\$search=hello" +
                "&\$filter=categoryId eq 1" +
                "&\$count=true" +
                "&\$orderby=index desc" +
                "&\$skip=2" +
                "&\$top=5" +
                "&\$expand=category" +
                "&\$select=_id,index"
        UriInfo uriInfo = new Parser(edm, OData.newInstance()).parseUri("treeType1s(42)", query, null, null)
        EdmMongoContextFacade rootFacade = DefaultEdmMongoContextFacade.builder().build()

        Map<UrlParserMode, List<Map>> capturedByMode = [
                (UrlParserMode.LIST)      : [],
                (UrlParserMode.COUNT)     : [],
                (UrlParserMode.LIST_COUNT): []
        ]

        def builder = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST, UrlParserMode.COUNT, UrlParserMode.LIST_COUNT)
                .withIncludeKeyPredicates(true)
                .withEdmMongoContextFacade(rootFacade)
                .withSearchParser(createPrimarySearchParser())
                .withLookupSearchParser(createLookupSearchParser())

        def allOps = [
                OlingoOperatorType.KEY_PREDICATE,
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
            [CustomAggregationPipelineEnricherPosition.BEFORE, CustomAggregationPipelineEnricherPosition.AFTER].each { pos ->
                builder.addRootCustomAggregationPipelineEnricher(op, pos) { uri, ctx ->
                    UrlParserMode mode = ctx.getUrlParserMode().orElse(null)
                    capturedByMode[mode] << [
                            op       : ctx.getOperatorType(),
                            pos      : ctx.getPosition(),
                            mode     : mode,
                            facade   : ctx.getEdmMongoContextFacade().orElse(null),
                            stages   : ctx.getCurrentStages(),
                            preceding: ctx.getPrecedingOperatorResults(),
                            current  : ctx.getCurrentOperatorResult()
                    ]
                    return null
                }
            }
        }

        def tested = new UrlParser()

        when:
        tested.parse(uriInfo, builder.build())

        then:
        // All invocations received the active mode and exact root facade
        capturedByMode[UrlParserMode.LIST].every { it.mode == UrlParserMode.LIST && it.facade.is(rootFacade) }
        capturedByMode[UrlParserMode.COUNT].every { it.mode == UrlParserMode.COUNT && it.facade.is(rootFacade) }
        capturedByMode[UrlParserMode.LIST_COUNT].every { it.mode == UrlParserMode.LIST_COUNT && it.facade.is(rootFacade) }

        // BEFORE hooks always have empty currentOperatorResult; AFTER hooks receive target operator result
        [UrlParserMode.LIST, UrlParserMode.COUNT, UrlParserMode.LIST_COUNT].each { mode ->
            capturedByMode[mode].each { entry ->
                if (entry.pos == CustomAggregationPipelineEnricherPosition.BEFORE) {
                    assert entry.current.isEmpty()
                } else {
                    assert entry.current.isPresent()
                    assert entry.current.get().getOperatorType() == entry.op
                }
            }
        }

        // Verify expected hook order in LIST mode (BEFORE URL_LIST runs first)
        capturedByMode[UrlParserMode.LIST].collect { "${it.pos}_${it.op}" } == [
                "BEFORE_URL_LIST",
                "BEFORE_KEY_PREDICATE", "AFTER_KEY_PREDICATE",
                "BEFORE_APPLY", "AFTER_APPLY",
                "BEFORE_SEARCH", "AFTER_SEARCH",
                "BEFORE_FILTER", "AFTER_FILTER",
                "BEFORE_ORDERBY", "AFTER_ORDERBY",
                "BEFORE_SKIP", "AFTER_SKIP",
                "BEFORE_TOP", "AFTER_TOP",
                "BEFORE_EXPAND", "AFTER_EXPAND",
                "BEFORE_SELECT", "AFTER_SELECT",
                "AFTER_URL_LIST"
        ]

        // Verify LIST_COUNT $facet branch isolation:
        // BEFORE_ORDERBY inside $facet.list sees pre-facet stages (KEY_PREDICATE, APPLY, SEARCH, FILTER) and NOT $count
        def listCountBeforeOrderBy = capturedByMode[UrlParserMode.LIST_COUNT].find {
            it.op == OlingoOperatorType.ORDERBY && it.pos == CustomAggregationPipelineEnricherPosition.BEFORE
        }
        listCountBeforeOrderBy.preceding.collect { it.getOperatorType() } == [
                OlingoOperatorType.KEY_PREDICATE,
                OlingoOperatorType.APPLY,
                OlingoOperatorType.SEARCH,
                OlingoOperatorType.FILTER
        ]
        !listCountBeforeOrderBy.stages.any { ((Document) it).containsKey('$count') }

        // AFTER_URL_LIST_COUNT sees pre-facet stages + $facet stage and assembled UrlResult as currentOperatorResult
        def afterListCount = capturedByMode[UrlParserMode.LIST_COUNT].find {
            it.op == OlingoOperatorType.URL_LIST_COUNT && it.pos == CustomAggregationPipelineEnricherPosition.AFTER
        }
        ((Document) afterListCount.stages.last()).containsKey('$facet')
        afterListCount.current.get().getOperatorType() == OlingoOperatorType.URL_LIST_COUNT
        afterListCount.current.get().getFacetOperatorResults().keySet() == [UrlResult.FACET_COUNT_KEY, UrlResult.FACET_LIST_KEY] as Set
    }

    def "should enforce immutability of context snapshots and isolate earlier snapshots from later enrichers"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance()).parseUri("treeType1s", "\$filter=index gt 1", null, null)

        List<CustomAggregationPipelineEnricherContext> capturedContexts = []
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .addRootCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER) { uri, ctx ->
                    capturedContexts << ctx
                    return DefaultCustomOperatorResult.builder().withStageObjects([markerStage("before_1")]).build()
                }
                .addRootCustomAggregationPipelineEnricherAfter(OlingoOperatorType.FILTER) { uri, ctx ->
                    capturedContexts << ctx
                    return DefaultCustomOperatorResult.builder().withStageObjects([markerStage("after_1")]).build()
                }
                .build()
        def tested = new UrlParser()

        when:
        tested.parse(uriInfo, context)

        then:
        capturedContexts.size() == 2
        // Earlier captured snapshot was not mutated by later stages
        capturedContexts[0].getCurrentStages().isEmpty()
        capturedContexts[0].getPrecedingOperatorResults().isEmpty()
        capturedContexts[1].getCurrentStages().size() == 2
        capturedContexts[1].getPrecedingOperatorResults().size() == 2

        when:
        capturedContexts[1].getCurrentStages().add(markerStage("illegal"))
        then:
        thrown(UnsupportedOperationException)

        when:
        capturedContexts[1].getPrecedingOperatorResults().clear()
        then:
        thrown(UnsupportedOperationException)
    }

    def "should propagate added, replaced, and removed stages across chained enrichers on the same operator and position"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", "\$filter=index gt 1&\$orderby=index desc", null, null)

        def beforeSeenBySecond = []
        def afterOrderBySeenBySecond = null
        def afterFilterSeenBySecond = null

        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                // Chained BEFORE FILTER: #1 adds stage, #2 sees #1's stage
                .addRootCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER, stageEnricher("b1"))
                .addRootCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER) { uri, ctx ->
                    beforeSeenBySecond = ctx.getCurrentStages()
                    return DefaultCustomOperatorResult.builder().withStageObjects([markerStage("b2")]).build()
                }
                // Chained AFTER FILTER: #1 removes FILTER via empty replacement, #2 sees empty currentOperatorResult
                .addRootCustomAggregationPipelineEnricherAfter(OlingoOperatorType.FILTER) { uri, ctx ->
                    return DefaultCustomOperatorResult.builder()
                            .withStageObjects([])
                            .withReplaceTargetOperatorResult(true)
                            .build()
                }
                .addRootCustomAggregationPipelineEnricherAfter(OlingoOperatorType.FILTER) { uri, ctx ->
                    afterFilterSeenBySecond = [stages: ctx.getCurrentStages(), current: ctx.getCurrentOperatorResult()]
                    return null
                }
                // Chained AFTER ORDERBY: #1 replaces ORDERBY, #2 sees #1's replacement and amends it again
                .addRootCustomAggregationPipelineEnricherAfter(OlingoOperatorType.ORDERBY) { uri, ctx ->
                    Document originalSort = ((Document) ctx.getCurrentOperatorResult().get().getStageObjects()[0]).get('$sort', Document)
                    Document step1Sort = new Document(originalSort).append("categoryId", 1)
                    return DefaultCustomOperatorResult.builder()
                            .withOperatorType(ctx.getOperatorType())
                            .withStageObjects([new Document('$sort', step1Sort)])
                            .withUsedMongoDocumentProperties(["index", "categoryId"])
                            .withReplaceTargetOperatorResult(true)
                            .build()
                }
                .addRootCustomAggregationPipelineEnricherAfter(OlingoOperatorType.ORDERBY) { uri, ctx ->
                    afterOrderBySeenBySecond = [stages: ctx.getCurrentStages(), current: ctx.getCurrentOperatorResult()]
                    Document step1Sort = ((Document) ctx.getCurrentOperatorResult().get().getStageObjects()[0]).get('$sort', Document)
                    Document step2Sort = new Document(step1Sort).append("_id", 1)
                    return DefaultCustomOperatorResult.builder()
                            .withOperatorType(ctx.getOperatorType())
                            .withStageObjects([new Document('$sort', step2Sort)])
                            .withUsedMongoDocumentProperties(["index", "categoryId", "_id"])
                            .withReplaceTargetOperatorResult(true)
                            .build()
                }
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)

        then:
        // Chained BEFORE FILTER #2 saw b1
        beforeSeenBySecond == [markerStage("b1")]

        // Chained AFTER FILTER #2 saw FILTER removed
        afterFilterSeenBySecond.current.isEmpty()
        afterFilterSeenBySecond.stages == [markerStage("b1"), markerStage("b2")]

        // Chained AFTER ORDERBY #2 saw step1 replacement in currentOperatorResult and currentStages
        afterOrderBySeenBySecond.current.isPresent()
        afterOrderBySeenBySecond.current.get().getStageObjects() == [new Document('$sort', new Document("index", -1).append("categoryId", 1))]
        afterOrderBySeenBySecond.stages.last() == new Document('$sort', new Document("index", -1).append("categoryId", 1))

        // Final pipeline has b1, b2, and single doubly-amended $sort (FILTER was removed, no duplicate $sort)
        result.getStageObjects() == [
                markerStage("b1"),
                markerStage("b2"),
                new Document('$sort', new Document("index", -1).append("categoryId", 1).append("_id", 1))
        ]
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.CUSTOM,
                OlingoOperatorType.CUSTOM,
                OlingoOperatorType.ORDERBY
        ]
        result.getUsedMongoDocumentProperties() == ["index", "categoryId", "_id"]
    }

    def "should support ORDERBY tie-breaker amendment and absent-ORDERBY default sort in LIST and LIST_COUNT modes"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        CustomAggregationPipelineEnricher tieBreakerEnricher = { UriInfo uri, CustomAggregationPipelineEnricherContext ctx ->
            if (ctx.getCurrentOperatorResult().isPresent()) {
                OlingoOperatorResult current = ctx.getCurrentOperatorResult().get()
                Document sortStage = (Document) current.getStageObjects()[0]
                Document sortSpec = new Document(sortStage.get('$sort', Document))
                if (!sortSpec.containsKey("_id")) {
                    sortSpec.append("_id", 1)
                }
                List<String> usedProps = new ArrayList<>(current.getUsedMongoDocumentProperties())
                if (!usedProps.contains("_id")) {
                    usedProps.add("_id")
                }
                return DefaultCustomOperatorResult.builder()
                        .withOperatorType(ctx.getOperatorType())
                        .withStageObjects([new Document('$sort', sortSpec)])
                        .withUsedMongoDocumentProperties(usedProps)
                        .withReplaceTargetOperatorResult(true)
                        .build()
            }
            return DefaultCustomOperatorResult.builder()
                    .withOperatorType(ctx.getOperatorType())
                    .withStageObjects([new Document('$sort', new Document("_id", 1))])
                    .withUsedMongoDocumentProperties(["_id"])
                    .withReplaceTargetOperatorResult(true)
                    .build()
        }

        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST, UrlParserMode.LIST_COUNT)
                .addRootCustomAggregationPipelineEnricherAfter(OlingoOperatorType.ORDERBY, tieBreakerEnricher)
                .build()
        def tested = new UrlParser()

        UriInfo withOrderByUri = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", "\$filter=categoryId eq 1&\$orderby=index desc&\$skip=10&\$top=10&\$count=true", null, null)
        UriInfo withoutOrderByUri = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", "\$filter=categoryId eq 1&\$skip=10&\$top=10&\$count=true", null, null)

        when:
        def withOrderByResults = tested.parse(withOrderByUri, context)
        def withoutOrderByResults = tested.parse(withoutOrderByUri, context)

        then:
        // 1a. With $orderby in LIST mode: single merged $sort { index: -1, _id: 1 }
        def listWithOrderBy = withOrderByResults[0]
        listWithOrderBy.getStageObjects().size() == 4
        listWithOrderBy.getStageObjects()[1] == new Document('$sort', new Document("index", -1).append("_id", 1))
        listWithOrderBy.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.FILTER,
                OlingoOperatorType.ORDERBY,
                OlingoOperatorType.SKIP,
                OlingoOperatorType.TOP
        ]
        listWithOrderBy.getUsedMongoDocumentProperties() == ["categoryId", "index", "_id"]

        // 1b. With $orderby in LIST_COUNT mode: $facet.list has single merged $sort, $facet.count is untouched
        def listCountWithOrderBy = withOrderByResults[1]
        def facetDocWithOrderBy = ((Document) listCountWithOrderBy.getStageObjects()[1]).get('$facet', Document)
        facetDocWithOrderBy.getList(UrlResult.FACET_COUNT_KEY, Bson) == [new Document('$count', "count")]
        def facetListWithOrderBy = facetDocWithOrderBy.getList(UrlResult.FACET_LIST_KEY, Bson)
        facetListWithOrderBy.size() == 3
        facetListWithOrderBy[0] == new Document('$sort', new Document("index", -1).append("_id", 1))
        listCountWithOrderBy.getFacetOperatorResults().get(UrlResult.FACET_LIST_KEY).collect { it.getOperatorType() } == [
                OlingoOperatorType.ORDERBY,
                OlingoOperatorType.SKIP,
                OlingoOperatorType.TOP
        ]
        listCountWithOrderBy.getFacetOperatorResults().get(UrlResult.FACET_COUNT_KEY).collect { it.getOperatorType() } == [
                OlingoOperatorType.COUNT
        ]
        listCountWithOrderBy.getUsedMongoDocumentProperties() == ["categoryId", "index", "_id"]

        // 2a. Without $orderby in LIST mode: default $sort { _id: 1 } inserted at ORDERBY position
        def listWithoutOrderBy = withoutOrderByResults[0]
        listWithoutOrderBy.getStageObjects().size() == 4
        listWithoutOrderBy.getStageObjects()[1] == new Document('$sort', new Document("_id", 1))
        listWithoutOrderBy.getUsedMongoDocumentProperties() == ["categoryId", "_id"]

        // 2b. Without $orderby in LIST_COUNT mode: $facet.list has default $sort { _id: 1 }, $facet.count untouched
        def listCountWithoutOrderBy = withoutOrderByResults[1]
        def facetDocWithoutOrderBy = ((Document) listCountWithoutOrderBy.getStageObjects()[1]).get('$facet', Document)
        facetDocWithoutOrderBy.getList(UrlResult.FACET_COUNT_KEY, Bson) == [new Document('$count', "count")]
        facetDocWithoutOrderBy.getList(UrlResult.FACET_LIST_KEY, Bson)[0] == new Document('$sort', new Document("_id", 1))
        listCountWithoutOrderBy.getUsedMongoDocumentProperties() == ["categoryId", "_id"]
    }

    def "should handle replacement edge cases including BEFORE flag, absent operator insert chaining, and in-place replacement after appended enricher"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance()).parseUri("treeType1s", "\$filter=index eq 1", null, null)

        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                // BEFORE with replaceTargetOperatorResult=true appends safely (no target exists yet)
                .addRootCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER) { uri, ctx ->
                    DefaultCustomOperatorResult.builder()
                            .withStageObjects([markerStage("before_with_replace_flag")])
                            .withReplaceTargetOperatorResult(true)
                            .build()
                }
                // AFTER FILTER #1 appends (replace=false), #2 replaces FILTER in-place (leaving #1 after it)
                .addRootCustomAggregationPipelineEnricherAfter(OlingoOperatorType.FILTER, stageEnricher("appended_after_filter"))
                .addRootCustomAggregationPipelineEnricherAfter(OlingoOperatorType.FILTER) { uri, ctx ->
                    assert ctx.getCurrentOperatorResult().get().getOperatorType() == OlingoOperatorType.FILTER
                    return DefaultCustomOperatorResult.builder()
                            .withOperatorType(OlingoOperatorType.FILTER)
                            .withStageObjects([markerStage("replaced_filter")])
                            .withUsedMongoDocumentProperties(["replacedField"])
                            .withReplaceTargetOperatorResult(true)
                            .build()
                }
                // Absent ORDERBY: #1 inserts via replace=true, #2 sees #1 as currentOperatorResult and replaces it
                .addRootCustomAggregationPipelineEnricherAfter(OlingoOperatorType.ORDERBY) { uri, ctx ->
                    assert ctx.getCurrentOperatorResult().isEmpty()
                    return DefaultCustomOperatorResult.builder()
                            .withOperatorType(OlingoOperatorType.ORDERBY)
                            .withStageObjects([new Document('$sort', new Document("index", 1))])
                            .withReplaceTargetOperatorResult(true)
                            .build()
                }
                .addRootCustomAggregationPipelineEnricherAfter(OlingoOperatorType.ORDERBY) { uri, ctx ->
                    assert ctx.getCurrentOperatorResult().isPresent()
                    assert ctx.getCurrentOperatorResult().get().getStageObjects() == [new Document('$sort', new Document("index", 1))]
                    return DefaultCustomOperatorResult.builder()
                            .withOperatorType(OlingoOperatorType.ORDERBY)
                            .withStageObjects([new Document('$sort', new Document("index", 1).append("_id", 1))])
                            .withReplaceTargetOperatorResult(true)
                            .build()
                }
                // Absent TOP with empty stages + replace=true -> no-op
                .addRootCustomAggregationPipelineEnricherAfter(OlingoOperatorType.TOP) { uri, ctx ->
                    DefaultCustomOperatorResult.builder()
                            .withStageObjects([])
                            .withReplaceTargetOperatorResult(true)
                            .build()
                }
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)

        then:
        result.getStageObjects() == [
                markerStage("before_with_replace_flag"),
                markerStage("replaced_filter"),
                markerStage("appended_after_filter"),
                new Document('$sort', new Document("index", 1).append("_id", 1))
        ]
        // Original FILTER's used property ("index") was replaced by "replacedField"
        result.getUsedMongoDocumentProperties() == ["replacedField"]
    }

    def "should support mode-level AFTER replacement and chaining for URL_LIST, URL_COUNT, and URL_LIST_COUNT"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance()).parseUri("treeType1s", "\$filter=index eq 1", null, null)

        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST, UrlParserMode.COUNT, UrlParserMode.LIST_COUNT)
                .addRootCustomAggregationPipelineEnricherAfter(OlingoOperatorType.URL_LIST) { uri, ctx ->
                    assert ctx.getCurrentOperatorResult().get().getOperatorType() == OlingoOperatorType.URL_LIST
                    return DefaultCustomOperatorResult.builder()
                            .withStageObjects([markerStage("replaced_list")])
                            .withUsedMongoDocumentProperties(["customListProp"])
                            .withReplaceTargetOperatorResult(true)
                            .build()
                }
                .addRootCustomAggregationPipelineEnricherAfter(OlingoOperatorType.URL_LIST) { uri, ctx ->
                    assert ctx.getCurrentStages() == [markerStage("replaced_list")]
                    return DefaultCustomOperatorResult.builder()
                            .withStageObjects([markerStage("post_replaced_list")])
                            .withAddedMongoDocumentProperties(["extraProp"])
                            .build()
                }
                .addRootCustomAggregationPipelineEnricherAfter(OlingoOperatorType.URL_COUNT) { uri, ctx ->
                    assert ctx.getCurrentOperatorResult().get().getOperatorType() == OlingoOperatorType.URL_COUNT
                    return DefaultCustomOperatorResult.builder()
                            .withStageObjects([])
                            .withReplaceTargetOperatorResult(true)
                            .build()
                }
                .addRootCustomAggregationPipelineEnricherAfter(OlingoOperatorType.URL_LIST_COUNT) { uri, ctx ->
                    OlingoOperatorResult current = ctx.getCurrentOperatorResult().get()
                    assert current.getOperatorType() == OlingoOperatorType.URL_LIST_COUNT
                    return DefaultCustomOperatorResult.builder()
                            .withStageObjects([markerStage("replaced_list_count")])
                            .withUsedMongoDocumentProperties(["facetOverrideProp"])
                            .withNestedOperatorResults(current.getNestedOperatorResults())
                            .withFacetOperatorResults(current.getFacetOperatorResults())
                            .withDocumentShapeRedefined(true)
                            .withReplaceTargetOperatorResult(true)
                            .build()
                }
                .build()
        def tested = new UrlParser()

        when:
        def results = tested.parse(uriInfo, context)

        then:
        // URL_LIST replaced then appended
        results[0].getOperatorType() == OlingoOperatorType.URL_LIST
        results[0].getMode() == UrlParserMode.LIST
        results[0].getStageObjects() == [markerStage("replaced_list"), markerStage("post_replaced_list")]
        results[0].getUsedMongoDocumentProperties() == ["customListProp"]
        results[0].getAddedMongoDocumentProperties() == ["extraProp"]

        // URL_COUNT replaced with empty stages
        results[1].getOperatorType() == OlingoOperatorType.URL_COUNT
        results[1].getMode() == UrlParserMode.COUNT
        results[1].getStageObjects().isEmpty()
        results[1].getNestedOperatorResults().isEmpty()

        // URL_LIST_COUNT replaced while carrying over nested and facet results
        results[2].getOperatorType() == OlingoOperatorType.URL_LIST_COUNT
        results[2].getMode() == UrlParserMode.LIST_COUNT
        results[2].getStageObjects() == [markerStage("replaced_list_count")]
        results[2].getUsedMongoDocumentProperties() == ["facetOverrideProp"]
        results[2].getFacetOperatorResults().containsKey(UrlResult.FACET_COUNT_KEY)
        results[2].getFacetOperatorResults().containsKey(UrlResult.FACET_LIST_KEY)
    }

    def "should expose stage-0 \$search in getCurrentStages including deferred KEY_PREDICATE and switch \$search when BEFORE URL_LIST emits stages"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s(7)", "\$search=hello&\$filter=categoryId eq 1", null, null)

        def beforeKeyPredicateStages = null
        def beforeFilterStages = null

        def primarySearchContext = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withIncludeKeyPredicates(true)
                .withSearchParser(createPrimarySearchParser())
                .addRootCustomAggregationPipelineEnricherBefore(OlingoOperatorType.KEY_PREDICATE) { uri, ctx ->
                    beforeKeyPredicateStages = ctx.getCurrentStages()
                    return null
                }
                .addRootCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER) { uri, ctx ->
                    beforeFilterStages = ctx.getCurrentStages()
                    return null
                }
                .build()

        def beforeModeStageContext = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withIncludeKeyPredicates(true)
                .withSearchParser(createPrimarySearchParser())
                .withLookupSearchParser(createLookupSearchParser())
                .addRootCustomAggregationPipelineEnricherBefore(OlingoOperatorType.URL_LIST, stageEnricher("leading_mode_stage"))
                .build()

        def tested = new UrlParser()

        when:
        def primaryResult = tested.parse(uriInfo, primarySearchContext).get(0)
        def lookupResult = tested.parse(uriInfo, beforeModeStageContext).get(0)

        then:
        // Deferred KEY_PREDICATE and FILTER both see $search at stage 0
        beforeKeyPredicateStages.size() == 1
        ((Document) beforeKeyPredicateStages[0]).containsKey('$search')
        beforeFilterStages.size() == 2
        ((Document) beforeFilterStages[0]).containsKey('$search')
        ((Document) beforeFilterStages[1]).containsKey('$match')
        ((Document) primaryResult.getStageObjects()[0]).containsKey('$search')

        // When BEFORE URL_LIST emits a stage, KEY_PREDICATE runs before $search and $search switches to lookupSearchParser
        lookupResult.getStageObjects()[0] == markerStage("leading_mode_stage")
        ((Document) lookupResult.getStageObjects()[1]).containsKey('$match')
        ((Document) lookupResult.getStageObjects()[2]).containsKey('$lookup')
    }

    def "should isolate \$expand sub-pipeline stages and target EdmMongoContextFacade while propagating active UrlParserMode"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", "\$filter=categoryId eq 1&\$expand=treeType2s(\$filter=index gt 0;\$orderby=index desc)", null, null)

        EdmMongoContextFacade rootFacade = DefaultEdmMongoContextFacade.builder().build()
        EdmMongoContextFacade treeType2Facade = DefaultEdmMongoContextFacade.builder().build()
        def capturedExpandEvents = []

        def expandContext = ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .withEdmTypeMapping(["MyService.TreeType2": treeType2Facade])
                .build()

        def urlContext = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST, UrlParserMode.LIST_COUNT)
                .withEdmMongoContextFacade(rootFacade)
                .withExpandParserContext(expandContext)
                .addRootCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER, stageEnricher("root_only_stage"))
                .addExpandCustomAggregationPipelineEnricherAfter(OlingoOperatorType.ORDERBY) { uri, ctx ->
                    capturedExpandEvents << [
                            mode     : ctx.getUrlParserMode().orElse(null),
                            facade   : ctx.getEdmMongoContextFacade().orElse(null),
                            stages   : ctx.getCurrentStages(),
                            preceding: ctx.getPrecedingOperatorResults(),
                            current  : ctx.getCurrentOperatorResult()
                    ]
                    Document origSort = ((Document) ctx.getCurrentOperatorResult().get().getStageObjects()[0]).get('$sort', Document)
                    return DefaultCustomOperatorResult.builder()
                            .withOperatorType(ctx.getOperatorType())
                            .withStageObjects([new Document('$sort', new Document(origSort).append("_id", 1))])
                            .withReplaceTargetOperatorResult(true)
                            .build()
                }
                .build()
        def tested = new UrlParser()

        when:
        def results = tested.parse(uriInfo, urlContext)

        then:
        capturedExpandEvents.size() == 2
        capturedExpandEvents.collect { it.mode } == [UrlParserMode.LIST, UrlParserMode.LIST_COUNT]
        capturedExpandEvents.every { event ->
            // Target facade is TreeType2's facade, NOT rootFacade
            event.facade.is(treeType2Facade) && !event.facade.is(rootFacade) &&
                    // Only sub-pipeline stages ($filter + $orderby), NO root_only_stage or root $filter
                    event.stages.size() == 2 &&
                    !event.stages.contains(markerStage("root_only_stage")) &&
                    event.preceding.collect { it.getOperatorType() } == [OlingoOperatorType.FILTER, OlingoOperatorType.ORDERBY] &&
                    event.current.isPresent() &&
                    event.current.get().getOperatorType() == OlingoOperatorType.ORDERBY
        }

        // Verify amended $sort inside $lookup pipeline in both LIST and LIST_COUNT
        def listLookup = ((Document) results[0].getStageObjects()[2]).get('$lookup', Document)
        listLookup.getList("pipeline", Bson)[1] == new Document('$sort', new Document("index", -1).append("_id", 1))

        def facetDoc = ((Document) results[1].getStageObjects()[2]).get('$facet', Document)
        def facetLookup = ((Document) facetDoc.getList(UrlResult.FACET_LIST_KEY, Bson)[0]).get('$lookup', Document)
        facetLookup.getList("pipeline", Bson)[1] == new Document('$sort', new Document("index", -1).append("_id", 1))
    }
}
