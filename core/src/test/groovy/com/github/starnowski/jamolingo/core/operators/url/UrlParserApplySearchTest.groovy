package com.github.starnowski.jamolingo.core.operators.url

import com.github.starnowski.jamolingo.common.beans.KeyValue
import com.github.starnowski.jamolingo.core.AbstractSpecification
import com.github.starnowski.jamolingo.core.context.DefaultEdmMongoContextFacade
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType
import com.github.starnowski.jamolingo.core.operators.apply.ODataApplyToMongoAggregationPipelineParser
import com.github.starnowski.jamolingo.core.operators.apply.ODataApplyToMongoAtlasSearchPipelineParser
import com.github.starnowski.jamolingo.core.operators.expand.ODataExpandToMongoAggregationPipelineParser
import com.github.starnowski.jamolingo.core.operators.search.DefaultODataSearchToMongoAtlasSearchOptions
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

class UrlParserApplySearchTest extends AbstractSpecification {

    private static SearchDocumentForQueryStringFactory createSearchFactory(String indexName = "atlas_search_index", String defaultPath = "plainString") {
        return new SearchDocumentForQueryStringFactory() {
            @Override
            Bson build(
                    SearchExpression searchExpression,
                    SearchDocumentForQueryStringFactory.QueryStringParsingResult queryStringParsingResult,
                    ODataSearchToMongoAtlasSearchOptions options) {
                return new Document("index", indexName)
                        .append("queryString", new Document("query", queryStringParsingResult.getQuery())
                                .append("defaultPath", defaultPath))
            }
        }
    }

    private static ODataSearchToMongoAtlasSearchParser createPrimarySearchParser(String indexName = "atlas_search_index", String defaultPath = "plainString") {
        return new ODataSearchToMongoAtlasSearchParser(createSearchFactory(indexName, defaultPath))
    }

    private static ODataSearchToMongoAtlasSearchLookupParser createLookupSearchParser(String indexName = "atlas_search_index", String defaultPath = "plainString") {
        return ODataSearchToMongoAtlasSearchLookupParser.builder()
                .withCollectionName("Items")
                .withAsPropertyName("metaResult")
                .withSearchDocumentFactory(createSearchFactory(indexName, defaultPath))
                .build()
    }

    @Unroll
    def "should parse \$apply=search(#searchExpr) via UrlParser using auto-resolved searchParser"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$apply=search(" + searchExpr + ")", null, null)
        def primaryParser = createPrimarySearchParser()
        def expectedApplyResult = new ODataApplyToMongoAggregationPipelineParser(
                new ODataApplyToMongoAtlasSearchPipelineParser(primaryParser))
                .parse(uriInfo.getApplyOption(), DefaultEdmMongoContextFacade.builder().build())
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withSearchParser(primaryParser)
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)

        then:
        result.getOperatorType() == OlingoOperatorType.URL_LIST
        result.getStageObjects() == expectedApplyResult.getStageObjects()
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [OlingoOperatorType.APPLY]
        result.getFacetOperatorResults().isEmpty()

        where:
        searchExpr << [
                "database",
                "search",
                "database AND search",
                "database OR \"only search\""
        ]
    }

    def "should prefer explicit applySearchToMongoPipelineParser over auto-resolved searchParser"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$apply=search(database)", null, null)
        def explicitApplySearchParser = new ODataApplyToMongoAtlasSearchPipelineParser(
                createPrimarySearchParser("explicit_index", "plainString"))
        def fallbackSearchParser = createPrimarySearchParser("fallback_index", "plainString")
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withSearchParser(fallbackSearchParser)
                .withApplySearchToMongoPipelineParser(explicitApplySearchParser)
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)

        then:
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [OlingoOperatorType.APPLY]
        def searchDoc = ((Document) result.getStageObjects()[0]).get('$search', Document.class)
        searchDoc.getString("index") == "explicit_index"
    }

    def "should forward searchOptions when auto-resolving \$apply=search(...)"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$apply=search(search)", null, null)
        def primaryParser = createPrimarySearchParser()
        def options = DefaultODataSearchToMongoAtlasSearchOptions.builder()
                .withDefaultTextScore(0.01d)
                .withScoreFieldName("apply_score")
                .build()
        def expectedApplyResult = new ODataApplyToMongoAggregationPipelineParser(
                new ODataApplyToMongoAtlasSearchPipelineParser(primaryParser, null, options))
                .parse(uriInfo.getApplyOption(), DefaultEdmMongoContextFacade.builder().build())
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withSearchParser(primaryParser)
                .withSearchOptions(options)
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)

        then:
        result.getStageObjects() == expectedApplyResult.getStageObjects()
        result.getStageObjects().size() == 3
        ((Document) result.getStageObjects()[0]).containsKey('$search')
        ((Document) result.getStageObjects()[1]).containsKey('$set')
        ((Document) result.getStageObjects()[2]).containsKey('$match')
    }

    @Unroll
    def "should parse chained transformations after search in \$apply via UrlParser: #applyQuery"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$apply=" + applyQuery, null, null)
        def primaryParser = createPrimarySearchParser()
        def expectedApplyResult = new ODataApplyToMongoAggregationPipelineParser(
                new ODataApplyToMongoAtlasSearchPipelineParser(primaryParser))
                .parse(uriInfo.getApplyOption(), DefaultEdmMongoContextFacade.builder().build())
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withSearchParser(primaryParser)
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)

        then:
        result.getOperatorType() == OlingoOperatorType.URL_LIST
        result.getStageObjects() == expectedApplyResult.getStageObjects()
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [OlingoOperatorType.APPLY]
        ((Document) result.getStageObjects()[0]).containsKey('$search')

        where:
        applyQuery << [
                "search(search)/filter(plainString eq 'database search')",
                "search(search)/groupby((plainString))"
        ]
    }

    @Unroll
    def "should parse \$apply=filter(...)/search(#searchExpr) via UrlParser using auto-resolved lookupSearchParser"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2",
                        "\$apply=filter(contains(plainString,'search'))/search(" + searchExpr + ")",
                        null, null)
        def primaryParser = createPrimarySearchParser()
        def lookupParser = createLookupSearchParser()
        def expectedApplyResult = new ODataApplyToMongoAggregationPipelineParser(
                new ODataApplyToMongoAtlasSearchPipelineParser(primaryParser, lookupParser))
                .parse(uriInfo.getApplyOption(), DefaultEdmMongoContextFacade.builder().build())
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withSearchParser(primaryParser)
                .withLookupSearchParser(lookupParser)
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)

        then:
        result.getOperatorType() == OlingoOperatorType.URL_LIST
        result.getStageObjects() == expectedApplyResult.getStageObjects()
        result.getStageObjects().size() == 3
        ((Document) result.getStageObjects()[0]).containsKey('$match')
        ((Document) result.getStageObjects()[1]).containsKey('$lookup')
        ((Document) result.getStageObjects()[2]).containsKey('$match')

        where:
        searchExpr << [
                "database",
                "search",
                "database AND search",
                "database OR \"only search\""
        ]
    }

    def "should parse \$apply=filter(...)/search(...) via searchParser lookup fallback and via explicit applySearchParser with options"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2",
                        "\$apply=filter(contains(plainString,'search'))/search(search)",
                        null, null)
        def lookupParser = createLookupSearchParser()
        def options = DefaultODataSearchToMongoAtlasSearchOptions.builder()
                .withDefaultTextScore(0.01d)
                .build()
        def expectedWithOptions = new ODataApplyToMongoAggregationPipelineParser(
                new ODataApplyToMongoAtlasSearchPipelineParser(lookupParser, null, options))
                .parse(uriInfo.getApplyOption(), DefaultEdmMongoContextFacade.builder().build())
        def fallbackContext = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withSearchParser(lookupParser)
                .withSearchOptions(options)
                .build()
        def explicitContext = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withApplySearchToMongoPipelineParser(
                        new ODataApplyToMongoAtlasSearchPipelineParser(createPrimarySearchParser(), lookupParser, options))
                .build()
        def tested = new UrlParser()

        when:
        def fallbackResult = tested.parse(uriInfo, fallbackContext).get(0)
        def explicitResult = tested.parse(uriInfo, explicitContext).get(0)

        then:
        fallbackResult.getStageObjects() == expectedWithOptions.getStageObjects()
        explicitResult.getStageObjects() == expectedWithOptions.getStageObjects()
    }

    def "should combine \$apply=search(...) with top-level \$filter, \$orderby, \$skip, \$top, \$expand, and \$select in exact OData order"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_expand.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2",
                        "\$apply=search(database)&\$filter=_id gt 1&\$orderby=_id desc&\$skip=1&\$top=5&\$expand=parent&\$select=parentId",
                        null, null)
        def expandContext = ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .withEdmTablesToMongoDBCollections([(new KeyValue<>("MyService", "Example2")): "examples2"])
                .build()
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withSearchParser(createPrimarySearchParser())
                .withExpandParserContext(expandContext)
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)

        then:
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.APPLY,
                OlingoOperatorType.FILTER,
                OlingoOperatorType.ORDERBY,
                OlingoOperatorType.SKIP,
                OlingoOperatorType.TOP,
                OlingoOperatorType.EXPAND,
                OlingoOperatorType.SELECT
        ]
        ((Document) result.getStageObjects()[0]).containsKey('$search')
        def projectDoc = ((Document) result.getStageObjects().last()).get('$project', Document.class)
        projectDoc.get("parentId") == 1
        projectDoc.get("parent") == 1
    }

    def "should place \$apply=search(...) in pre-count pipeline for COUNT and pre-facet pipeline for LIST_COUNT"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2",
                        "\$apply=search(search)&\$filter=plainString eq 'only search'&\$orderby=plainString asc&\$top=1",
                        null, null)
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST, UrlParserMode.COUNT, UrlParserMode.LIST_COUNT)
                .withSearchParser(createPrimarySearchParser())
                .build()
        def tested = new UrlParser()

        when:
        def results = tested.parse(uriInfo, context)
        def listResult = results[0]
        def countResult = results[1]
        def listCountResult = results[2]

        then:
        listResult.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.APPLY,
                OlingoOperatorType.FILTER,
                OlingoOperatorType.ORDERBY,
                OlingoOperatorType.TOP
        ]
        ((Document) listResult.getStageObjects()[0]).containsKey('$search')

        and:
        countResult.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.APPLY,
                OlingoOperatorType.FILTER,
                OlingoOperatorType.COUNT
        ]
        ((Document) countResult.getStageObjects()[0]).containsKey('$search')
        ((Document) countResult.getStageObjects()[1]).containsKey('$match')
        countResult.getStageObjects()[2] == new Document('$count', 'count')

        and:
        listCountResult.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.APPLY,
                OlingoOperatorType.FILTER,
                OlingoOperatorType.URL_LIST_COUNT
        ]
        ((Document) listCountResult.getStageObjects()[0]).containsKey('$search')
        ((Document) listCountResult.getStageObjects()[1]).containsKey('$match')
        ((Document) listCountResult.getStageObjects()[2]).containsKey('$facet')
        listCountResult.getFacetOperatorResults().get(UrlResult.FACET_COUNT_KEY).collect { it.getOperatorType() } == [
                OlingoOperatorType.COUNT
        ]
        listCountResult.getFacetOperatorResults().get(UrlResult.FACET_LIST_KEY).collect { it.getOperatorType() } == [
                OlingoOperatorType.ORDERBY,
                OlingoOperatorType.TOP
        ]
    }

    def "should throw UnsupportedOperationException when \$apply=search(...) is parsed with no search parser configured"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$apply=search(database)", null, null)
        def tested = new UrlParser()

        when:
        tested.parse(uriInfo, DefaultUrlParserContext.builder().addMode(UrlParserMode.LIST).build())

        then:
        thrown(UnsupportedOperationException)
    }

    def "should throw IllegalArgumentException when \$apply=filter(...)/search(...) is parsed with only primary searchParser"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$apply=filter(plainString ne 'x')/search(database)", null, null)
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withSearchParser(createPrimarySearchParser())
                .build()
        def tested = new UrlParser()

        when:
        tested.parse(uriInfo, context)

        then:
        thrown(IllegalArgumentException)
    }

    def "should throw IllegalArgumentException when \$apply=search(...) is first item and only lookupSearchParser is configured"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$apply=search(database)", null, null)
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withLookupSearchParser(createLookupSearchParser())
                .build()
        def tested = new UrlParser()

        when:
        tested.parse(uriInfo, context)

        then:
        thrown(IllegalArgumentException)
    }
}
