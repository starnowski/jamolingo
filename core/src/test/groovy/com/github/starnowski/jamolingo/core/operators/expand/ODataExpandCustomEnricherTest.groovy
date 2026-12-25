package com.github.starnowski.jamolingo.core.operators.expand

import com.github.starnowski.jamolingo.core.AbstractSpecification
import com.github.starnowski.jamolingo.core.api.EdmMongoContextFacade
import com.github.starnowski.jamolingo.core.context.DefaultEdmMongoContextFacade
import com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnricher
import com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnricherContext
import com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnricherPosition
import com.github.starnowski.jamolingo.core.operators.DefaultCustomOperatorResult
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType
import com.github.starnowski.jamolingo.core.operators.url.UrlParserMode
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchLookupParser
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchOptions
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchParser
import com.github.starnowski.jamolingo.core.operators.search.SearchDocumentForQueryStringFactory
import org.apache.olingo.commons.api.edm.Edm
import org.apache.olingo.server.api.OData
import org.apache.olingo.server.api.uri.UriInfo
import org.apache.olingo.server.api.uri.queryoption.search.SearchExpression
import org.apache.olingo.server.core.uri.parser.Parser
import org.bson.Document
import org.bson.conversions.Bson
import spock.lang.Unroll

class ODataExpandCustomEnricherTest extends AbstractSpecification {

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
                .withCollectionName("treeType2s")
                .withAsPropertyName("searchMeta")
                .withSearchDocumentFactory(createSearchFactory())
                .build()
    }

    def "should pass null UriInfo via 2-arg parse and exact UriInfo via 3-arg parse"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance()).parseUri("treeType1s", "\$expand=category", null, null)
        def capturedUris = []
        def capturedContexts = []
        def expandContext = ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .addExpandCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER) { uri, ctx ->
                    capturedUris << uri
                    capturedContexts << ctx
                    return DefaultCustomOperatorResult.builder().withStageObjects([markerStage("f")]).build()
                }
                .build()
        def tested = new ODataExpandToMongoAggregationPipelineParser()

        when:
        tested.parse(uriInfo.getExpandOption(), expandContext)
        tested.parse(uriInfo, uriInfo.getExpandOption(), expandContext)

        then:
        capturedUris.size() == 2
        capturedUris[0] == null
        capturedUris[1].is(uriInfo)
        capturedContexts.every {
            it.getOperatorType() == OlingoOperatorType.FILTER &&
                    it.getPosition() == CustomAggregationPipelineEnricherPosition.BEFORE
        }
    }

    def "should promote plain expand to lookup with pipeline when enricher emits stages and stay simple lookup when enrichers return null or empty"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance()).parseUri("treeType1s", "\$expand=category", null, null)
        def tested = new ODataExpandToMongoAggregationPipelineParser()

        def contextWithStage = ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .addExpandCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER, stageEnricher("tenant_guard"))
                .build()
        def contextWithNoStages = ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .addExpandCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER) { uri, ctx -> null }
                .addExpandCustomAggregationPipelineEnricherAfter(OlingoOperatorType.FILTER) { uri, ctx ->
                    DefaultCustomOperatorResult.builder().withStageObjects([]).build()
                }
                .build()

        when:
        def promotedResult = tested.parse(uriInfo, uriInfo.getExpandOption(), contextWithStage)
        def simpleResult = tested.parse(uriInfo, uriInfo.getExpandOption(), contextWithNoStages)

        then:
        def promotedLookup = ((Document) promotedResult.getStageObjects()[0]).get('$lookup', Document)
        promotedLookup.containsKey("pipeline")
        promotedLookup.getList("pipeline", Bson) == [markerStage("tenant_guard")]

        def simpleLookup = ((Document) simpleResult.getStageObjects()[0]).get('$lookup', Document)
        !simpleLookup.containsKey("pipeline")
    }

    def "should execute BEFORE and AFTER enrichers in exact order across all lookup inner operators and populate ExpandNestedStageResult"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        String query = "\$expand=treeType2s(" +
                "\$apply=filter(index gt 0);" +
                "\$search=hello;" +
                "\$filter=categoryId eq 1;" +
                "\$orderby=index asc;" +
                "\$skip=1;" +
                "\$top=3;" +
                "\$expand=category;" +
                "\$select=_id,index)"
        UriInfo uriInfo = new Parser(edm, OData.newInstance()).parseUri("treeType1s", query, null, null)

        def builder = ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .withGlobalSearchParser(createPrimarySearchParser())
                .withGlobalLookupSearchParser(createLookupSearchParser())

        def innerOps = [
                OlingoOperatorType.APPLY,
                OlingoOperatorType.SEARCH,
                OlingoOperatorType.FILTER,
                OlingoOperatorType.ORDERBY,
                OlingoOperatorType.SKIP,
                OlingoOperatorType.TOP,
                OlingoOperatorType.EXPAND,
                OlingoOperatorType.SELECT
        ]
        innerOps.each { op ->
            builder.addExpandCustomAggregationPipelineEnricherBefore(op, stageEnricher("before_" + op.name()))
            builder.addExpandCustomAggregationPipelineEnricherAfter(op, stageEnricher("after_" + op.name()))
        }

        def tested = new ODataExpandToMongoAggregationPipelineParser()

        when:
        def result = tested.parse(uriInfo, uriInfo.getExpandOption(), builder.build())

        then:
        result.getNestedOperatorResults().size() == 1
        def outerLookupNestedResult = result.getNestedOperatorResults()[0]
        outerLookupNestedResult.getNestedOperatorResults().collect {
            it.getOperatorType() == OlingoOperatorType.CUSTOM
                    ? ((Document) it.getStageObjects()[0]).get('$match', Document).keySet().iterator().next()
                    : it.getOperatorType().name()
        } == [
                "before_APPLY", "APPLY", "after_APPLY",
                "before_SEARCH", "SEARCH", "after_SEARCH",
                "before_FILTER", "FILTER", "after_FILTER",
                "before_ORDERBY", "ORDERBY", "after_ORDERBY",
                "before_SKIP", "SKIP", "after_SKIP",
                "before_TOP", "TOP", "after_TOP",
                "before_EXPAND", "EXPAND", "after_EXPAND",
                "before_SELECT", "SELECT", "after_SELECT"
        ]
    }

    def "should apply Expand-over-Global override per (operatorType, position) with Global fallback and preserve registration order"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", "\$expand=category", null, null)

        def globalBeforeInvoked = false
        def expandContext = ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .addGlobalCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER) { uri, ctx ->
                    globalBeforeInvoked = true
                    return DefaultCustomOperatorResult.builder().withStageObjects([markerStage("global_before")]).build()
                }
                .addGlobalCustomAggregationPipelineEnricherAfter(OlingoOperatorType.FILTER, stageEnricher("global_after_1"))
                .addGlobalCustomAggregationPipelineEnricher(OlingoOperatorType.FILTER, stageEnricher("global_after_2"))
                .addExpandCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER, stageEnricher("expand_before_1"))
                .addExpandCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER, stageEnricher("expand_before_2"))
                .build()
        def tested = new ODataExpandToMongoAggregationPipelineParser()

        when:
        def result = tested.parse(uriInfo, uriInfo.getExpandOption(), expandContext)

        then:
        !globalBeforeInvoked
        def lookupDoc = ((Document) result.getStageObjects()[0]).get('$lookup', Document)
        lookupDoc.getList("pipeline", Bson) == [
                markerStage("expand_before_1"),
                markerStage("expand_before_2"),
                markerStage("global_after_1"),
                markerStage("global_after_2")
        ]
    }

    def "should invoke enrichers at every level for nested expand and multi-level lookup"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        def tested = new ODataExpandToMongoAggregationPipelineParser()

        // 1. Nested expand: treeType2s($expand=category)
        UriInfo nestedUriInfo = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", "\$expand=treeType2s(\$expand=category)", null, null)
        def nestedExpandContext = ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .addExpandCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER, stageEnricher("nested_guard"))
                .build()

        // 2. Multi-level lookup: children($levels=2) with useLookupForLevelGreaterThanOne = true
        UriInfo multiLevelUriInfo = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", "\$expand=children(\$levels=2)", null, null)
        def multiLevelContext = ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .withUseLookupForLevelGreaterThanOne(true)
                .addExpandCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER, stageEnricher("level_guard"))
                .build()

        when:
        def nestedResult = tested.parse(nestedUriInfo, nestedUriInfo.getExpandOption(), nestedExpandContext)
        def multiLevelResult = tested.parse(multiLevelUriInfo, multiLevelUriInfo.getExpandOption(), multiLevelContext)

        then:
        // Nested expand: both outer treeType2s lookup and inner category lookup contain nested_guard
        def outerLookup = ((Document) nestedResult.getStageObjects()[0]).get('$lookup', Document)
        def outerPipeline = outerLookup.getList("pipeline", Bson)
        outerPipeline[0] == markerStage("nested_guard")
        def innerLookup = ((Document) outerPipeline[1]).get('$lookup', Document)
        innerLookup.getList("pipeline", Bson) == [markerStage("nested_guard")]

        // Multi-level lookup: level 1 and level 2 lookups both contain level_guard
        def level1Lookup = ((Document) multiLevelResult.getStageObjects()[0]).get('$lookup', Document)
        def level1Pipeline = level1Lookup.getList("pipeline", Bson)
        level1Pipeline[0] == markerStage("level_guard")
        def level2Lookup = ((Document) level1Pipeline[1]).get('$lookup', Document)
        level2Lookup.getList("pipeline", Bson) == [markerStage("level_guard")]
    }

    @Unroll
    def "should switch inner \$search to lookupSearchParser when #triggerOp #triggerPos enricher emits stages inside expand"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", "\$expand=treeType2s(\$search=hello)", null, null)
        def contextWithLookup = ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .withGlobalSearchParser(createPrimarySearchParser())
                .withGlobalLookupSearchParser(createLookupSearchParser())
                .addExpandCustomAggregationPipelineEnricher(triggerOp, triggerPos, stageEnricher("early_expand_stage"))
                .build()
        def contextWithoutLookup = ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .withGlobalSearchParser(createPrimarySearchParser())
                .addExpandCustomAggregationPipelineEnricher(triggerOp, triggerPos, stageEnricher("early_expand_stage"))
                .build()
        def tested = new ODataExpandToMongoAggregationPipelineParser()

        when:
        def result = tested.parse(uriInfo, uriInfo.getExpandOption(), contextWithLookup)

        then:
        def outerLookup = ((Document) result.getStageObjects()[0]).get('$lookup', Document)
        def lookupPipeline = outerLookup.getList("pipeline", Bson)
        lookupPipeline[0] == markerStage("early_expand_stage")
        // lookupSearchParser emits $lookup stage instead of primary $search stage
        ((Document) lookupPipeline[1]).containsKey('$lookup')

        when:
        tested.parse(uriInfo, uriInfo.getExpandOption(), contextWithoutLookup)

        then:
        thrown(SearchNotEnabledForNavigationPathExpandException)

        where:
        triggerOp                 | triggerPos
        OlingoOperatorType.APPLY  | CustomAggregationPipelineEnricherPosition.BEFORE
        OlingoOperatorType.APPLY  | CustomAggregationPipelineEnricherPosition.AFTER
        OlingoOperatorType.SEARCH | CustomAggregationPipelineEnricherPosition.BEFORE
    }

    def "should populate standalone expand enricher context with target facade, empty urlParserMode, and optional propagated urlParserMode"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", "\$expand=treeType2s(\$filter=index gt 0;\$orderby=index asc)", null, null)

        EdmMongoContextFacade rootFacade = DefaultEdmMongoContextFacade.builder().build()
        EdmMongoContextFacade treeType2Facade = DefaultEdmMongoContextFacade.builder().build()
        def captured = []

        def mappedExpandContext = ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .withRootEdmMongoContextFacade(rootFacade)
                .withEdmTypeMapping(["MyService.TreeType2": treeType2Facade])
                .addExpandCustomAggregationPipelineEnricherAfter(OlingoOperatorType.ORDERBY) { uri, ctx ->
                    captured << [
                            mode     : ctx.getUrlParserMode(),
                            facade   : ctx.getEdmMongoContextFacade(),
                            stages   : ctx.getCurrentStages(),
                            preceding: ctx.getPrecedingOperatorResults(),
                            current  : ctx.getCurrentOperatorResult()
                    ]
                    return null
                }
                .build()

        def unmappedExpandContext = ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .withRootEdmMongoContextFacade(rootFacade)
                .addExpandCustomAggregationPipelineEnricherAfter(OlingoOperatorType.ORDERBY) { uri, ctx ->
                    captured << [
                            mode  : ctx.getUrlParserMode(),
                            facade: ctx.getEdmMongoContextFacade()
                    ]
                    return null
                }
                .build()

        def tested = new ODataExpandToMongoAggregationPipelineParser()

        when:
        tested.parse(uriInfo, uriInfo.getExpandOption(), mappedExpandContext)
        tested.parse(uriInfo, uriInfo.getExpandOption(), mappedExpandContext, UrlParserMode.LIST_COUNT)
        tested.parse(uriInfo, uriInfo.getExpandOption(), unmappedExpandContext)

        then:
        captured.size() == 3

        // 1. Standalone 3-arg parse: empty UrlParserMode, mapped target facade, sub-pipeline state
        captured[0].mode.isEmpty()
        captured[0].facade.isPresent()
        captured[0].facade.get().is(treeType2Facade)
        captured[0].stages.size() == 2
        captured[0].preceding.collect { it.getOperatorType() } == [OlingoOperatorType.FILTER, OlingoOperatorType.ORDERBY]
        captured[0].current.isPresent()
        captured[0].current.get().getOperatorType() == OlingoOperatorType.ORDERBY

        // 2. 4-arg parse with UrlParserMode: propagates LIST_COUNT
        captured[1].mode == Optional.of(UrlParserMode.LIST_COUNT)
        captured[1].facade.get().is(treeType2Facade)

        // 3. Unmapped target entity: receives a default target facade (NOT rootFacade)
        captured[2].mode.isEmpty()
        captured[2].facade.isPresent()
        !captured[2].facade.get().is(rootFacade)
    }

    def "should isolate sub-pipeline stages and facades across nested expand and multi-level lookup"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        def tested = new ODataExpandToMongoAggregationPipelineParser()

        // 1. Nested expand: treeType2s($filter=index gt 0;$expand=category)
        EdmMongoContextFacade treeType2Facade = DefaultEdmMongoContextFacade.builder().build()
        EdmMongoContextFacade categoryFacade = DefaultEdmMongoContextFacade.builder().build()
        def nestedCaptured = []

        UriInfo nestedUri = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", "\$expand=treeType2s(\$filter=index gt 0;\$expand=category)", null, null)
        def nestedContext = ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .withEdmTypeMapping([
                        "MyService.TreeType2": treeType2Facade,
                        "MyService.Category" : categoryFacade
                ])
                .addExpandCustomAggregationPipelineEnricherAfter(OlingoOperatorType.FILTER) { uri, ctx ->
                    nestedCaptured << [facade: ctx.getEdmMongoContextFacade().get(), stages: ctx.getCurrentStages(), current: ctx.getCurrentOperatorResult()]
                    return DefaultCustomOperatorResult.builder().withStageObjects([markerStage("after_filter")]).build()
                }
                .build()

        // 2. Multi-level lookup: children($levels=2;$filter=index gt 0) with useLookupForLevelGreaterThanOne=true
        def multiLevelCaptured = []
        UriInfo multiLevelUri = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", "\$expand=children(\$levels=2;\$filter=index gt 0)", null, null)
        def multiLevelContext = ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .withUseLookupForLevelGreaterThanOne(true)
                .addExpandCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER) { uri, ctx ->
                    multiLevelCaptured << ctx.getCurrentStages()
                    return DefaultCustomOperatorResult.builder().withStageObjects([markerStage("level_before_filter")]).build()
                }
                .build()

        when:
        tested.parse(nestedUri, nestedUri.getExpandOption(), nestedContext)
        tested.parse(multiLevelUri, multiLevelUri.getExpandOption(), multiLevelContext)

        then:
        // Category inner expand runs first (nestedExpandResult prepared before outer prepareLookUpStage)
        nestedCaptured.size() == 2
        def categoryCapture = nestedCaptured.find { it.facade.is(categoryFacade) }
        def treeType2Capture = nestedCaptured.find { it.facade.is(treeType2Facade) }
        categoryCapture != null
        treeType2Capture != null
        // Category has no $filter option -> empty currentStages & empty currentOperatorResult
        categoryCapture.stages.isEmpty()
        categoryCapture.current.isEmpty()
        // TreeType2 has $filter=index gt 0 -> 1 stage & FILTER currentOperatorResult (no category stages)
        treeType2Capture.stages.size() == 1
        treeType2Capture.current.isPresent()
        treeType2Capture.current.get().getOperatorType() == OlingoOperatorType.FILTER

        // Multi-level lookup: both level 1 and level 2 start with empty currentStages before FILTER
        multiLevelCaptured.size() == 2
        multiLevelCaptured[0].isEmpty()
        multiLevelCaptured[1].isEmpty()
    }

    def "should support replacement, removal, and chained AFTER enrichers inside lookup pipelines keeping pipeline and nested results synchronized"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        def tested = new ODataExpandToMongoAggregationPipelineParser()

        // 1. ORDERBY tie-breaker replacement + chained AFTER enricher + SELECT replacement keeping $unset
        UriInfo queryUri = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", "\$expand=treeType2s(\$filter=index gt 0;\$orderby=index desc;\$select=index)", null, null)

        def chainedAfterOrderBySeen = null
        def replaceContext = ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .addExpandCustomAggregationPipelineEnricherAfter(OlingoOperatorType.ORDERBY) { uri, ctx ->
                    Document origSort = ((Document) ctx.getCurrentOperatorResult().get().getStageObjects()[0]).get('$sort', Document)
                    return DefaultCustomOperatorResult.builder()
                            .withOperatorType(ctx.getOperatorType())
                            .withStageObjects([new Document('$sort', new Document(origSort).append("categoryId", 1))])
                            .withReplaceTargetOperatorResult(true)
                            .build()
                }
                .addExpandCustomAggregationPipelineEnricherAfter(OlingoOperatorType.ORDERBY) { uri, ctx ->
                    chainedAfterOrderBySeen = ctx.getCurrentOperatorResult().get().getStageObjects()
                    Document step1Sort = ((Document) ctx.getCurrentOperatorResult().get().getStageObjects()[0]).get('$sort', Document)
                    return DefaultCustomOperatorResult.builder()
                            .withOperatorType(ctx.getOperatorType())
                            .withStageObjects([new Document('$sort', new Document(step1Sort).append("_id", 1))])
                            .withReplaceTargetOperatorResult(true)
                            .build()
                }
                .addExpandCustomAggregationPipelineEnricherAfter(OlingoOperatorType.SELECT) { uri, ctx ->
                    assert ctx.getCurrentOperatorResult().isPresent()
                    assert ctx.getCurrentOperatorResult().get().getOperatorType() == OlingoOperatorType.SELECT
                    return DefaultCustomOperatorResult.builder()
                            .withOperatorType(OlingoOperatorType.SELECT)
                            .withStageObjects([new Document('$project', new Document("index", 1).append("_id", 1))])
                            .withReplaceTargetOperatorResult(true)
                            .build()
                }
                .build()

        // 2. Removing the only inner operator via empty replacement reverts lookup to simple lookup (no pipeline)
        UriInfo filterOnlyUri = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", "\$expand=treeType2s(\$filter=index gt 0)", null, null)
        def removeOnlyStageContext = ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .addExpandCustomAggregationPipelineEnricherAfter(OlingoOperatorType.FILTER) { uri, ctx ->
                    DefaultCustomOperatorResult.builder()
                            .withStageObjects([])
                            .withReplaceTargetOperatorResult(true)
                            .build()
                }
                .build()

        // 3. Multi-result EXPAND slice replacement (nested $expand + recursive level lookup)
        UriInfo multiExpandUri = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", "\$expand=children(\$levels=2;\$expand=category)", null, null)
        def capturedExpandTarget = null
        def replaceExpandSliceContext = ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .withUseLookupForLevelGreaterThanOne(true)
                .addExpandCustomAggregationPipelineEnricherAfter(OlingoOperatorType.EXPAND) { uri, ctx ->
                    if (ctx.getCurrentOperatorResult().isPresent()
                            && ctx.getCurrentOperatorResult().get().getNestedOperatorResults().size() > 1) {
                        capturedExpandTarget = ctx.getCurrentOperatorResult().get()
                        return DefaultCustomOperatorResult.builder()
                                .withOperatorType(OlingoOperatorType.EXPAND)
                                .withStageObjects([markerStage("replaced_expand_slice")])
                                .withReplaceTargetOperatorResult(true)
                                .build()
                    }
                    return null
                }
                .build()

        when:
        def replaceResult = tested.parse(queryUri, queryUri.getExpandOption(), replaceContext)
        def removeOnlyResult = tested.parse(filterOnlyUri, filterOnlyUri.getExpandOption(), removeOnlyStageContext)
        def replaceSliceResult = tested.parse(multiExpandUri, multiExpandUri.getExpandOption(), replaceExpandSliceContext)

        then:
        // 1. ORDERBY doubly amended in-place and SELECT replaced while preserving trailing $unset
        chainedAfterOrderBySeen == [new Document('$sort', new Document("index", -1).append("categoryId", 1))]
        def lookupDoc = ((Document) replaceResult.getStageObjects()[0]).get('$lookup', Document)
        def lookupPipeline = lookupDoc.getList("pipeline", Bson)
        lookupPipeline.size() == 4
        ((Document) lookupPipeline[0]).containsKey('$match')
        lookupPipeline[1] == new Document('$sort', new Document("index", -1).append("categoryId", 1).append("_id", 1))
        lookupPipeline[2] == new Document('$project', new Document("index", 1).append("_id", 1))
        ((Document) lookupPipeline[3]).containsKey('$unset')

        // Nested operator results match lookupPipeline 1-to-1
        def innerResults = replaceResult.getNestedOperatorResults()[0].getNestedOperatorResults()
        innerResults.collect { it.getOperatorType() } == [
                OlingoOperatorType.FILTER,
                OlingoOperatorType.ORDERBY,
                OlingoOperatorType.SELECT,
                OlingoOperatorType.EXPAND_NESTED_STAGE
        ]
        innerResults.collectMany { it.getStageObjects() } == lookupPipeline

        // 2. Removing the only FILTER stage leaves simple lookup with no pipeline and empty nested results
        def simpleLookupDoc = ((Document) removeOnlyResult.getStageObjects()[0]).get('$lookup', Document)
        !simpleLookupDoc.containsKey("pipeline")
        removeOnlyResult.getNestedOperatorResults()[0].getNestedOperatorResults().isEmpty()

        // 3. Multi-result EXPAND slice (next-level lookup + nested category expand) replaced cleanly
        capturedExpandTarget != null
        capturedExpandTarget.getOperatorType() == OlingoOperatorType.EXPAND
        capturedExpandTarget.getNestedOperatorResults().size() == 2
        def sliceLookupDoc = ((Document) replaceSliceResult.getStageObjects()[0]).get('$lookup', Document)
        sliceLookupDoc.getList("pipeline", Bson) == [markerStage("replaced_expand_slice")]
        replaceSliceResult.getNestedOperatorResults()[0].getNestedOperatorResults().collect { it.getOperatorType() } == [OlingoOperatorType.EXPAND]
    }
}
