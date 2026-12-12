package com.github.starnowski.jamolingo.core.operators.apply

import com.github.starnowski.jamolingo.core.AbstractSpecification
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType
import com.github.starnowski.jamolingo.core.operators.search.DefaultODataSearchToMongoAtlasSearchOptions
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchLookupParser
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchOptions
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchParser
import com.github.starnowski.jamolingo.core.operators.search.SearchDocumentForQueryStringFactory
import com.github.starnowski.jamolingo.core.operators.search.SearchOperatorResultForAtlasSearch
import org.apache.olingo.commons.api.edm.Edm
import org.apache.olingo.server.api.OData
import org.apache.olingo.server.api.uri.UriInfo
import org.apache.olingo.server.api.uri.queryoption.apply.Search
import org.apache.olingo.server.api.uri.queryoption.search.SearchExpression
import org.apache.olingo.server.core.uri.parser.Parser
import org.bson.Document
import org.bson.conversions.Bson
import spock.lang.Unroll

class ODataApplyToMongoAtlasSearchPipelineParserTest extends AbstractSpecification {

    private static SearchDocumentForQueryStringFactory createSearchFactory() {
        return new SearchDocumentForQueryStringFactory() {
            @Override
            Bson build(
                    SearchExpression searchExpression,
                    SearchDocumentForQueryStringFactory.QueryStringParsingResult queryStringParsingResult,
                    ODataSearchToMongoAtlasSearchOptions options) {
                return new Document("index", "atlas_search_index")
                        .append("queryString", new Document("query", queryStringParsingResult.getQuery())
                                .append("defaultPath", "plainString"))
            }
        }
    }

    private static ODataSearchToMongoAtlasSearchParser createPrimarySearchParser() {
        return new ODataSearchToMongoAtlasSearchParser(createSearchFactory())
    }

    private static ODataSearchToMongoAtlasSearchLookupParser createLookupSearchParser() {
        return ODataSearchToMongoAtlasSearchLookupParser.builder()
                .withCollectionName("Items")
                .withAsPropertyName("metaResult")
                .withSearchDocumentFactory(createSearchFactory())
                .build()
    }

    private Search parseSearchApplyItem(String searchExpr) {
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$apply=search(" + searchExpr + ")", null, null)
        return (Search) uriInfo.getApplyOption().getApplyItems().get(0)
    }

    private static SearchApplyItemContext createContext(Search searchItem, boolean firstApplyItem) {
        return new SearchApplyItemContext() {
            @Override
            Search getSearch() {
                return searchItem
            }

            @Override
            boolean isFirstApplyItem() {
                return firstApplyItem
            }
        }
    }

    @Unroll
    def "should delegate to atlasSearchParser when isFirstApplyItem is true: #searchExpr"() {
        given:
        def searchItem = parseSearchApplyItem(searchExpr)
        def primaryParser = createPrimarySearchParser()
        def expectedSearchResult = primaryParser.parse(searchItem.getSearchOption())
        def tested = new ODataApplyToMongoAtlasSearchPipelineParser(primaryParser)
        def context = createContext(searchItem, true)

        when:
        def result = tested.parse(context)

        then:
        result.getOperatorType() == OlingoOperatorType.APPLY
        result.getStageObjects() == expectedSearchResult.getStageObjects()
        result.getNestedOperatorResults().size() == 1
        result.getNestedOperatorResults()[0] instanceof SearchOperatorResultForAtlasSearch
        result.getNestedOperatorResults()[0].getOperatorType() == OlingoOperatorType.SEARCH
        result.getNestedOperatorResults()[0].getStageObjects() == expectedSearchResult.getStageObjects()

        where:
        searchExpr << [
                "database",
                "search",
                "database AND search",
                "database OR \"only search\""
        ]
    }

    def "should forward options to atlasSearchParser when isFirstApplyItem is true"() {
        given:
        def searchItem = parseSearchApplyItem("search")
        def primaryParser = createPrimarySearchParser()
        def options = DefaultODataSearchToMongoAtlasSearchOptions.builder()
                .withDefaultTextScore(0.01d)
                .withScoreFieldName("custom_score")
                .build()
        def expectedSearchResult = primaryParser.parse(searchItem.getSearchOption(), options)
        def tested = new ODataApplyToMongoAtlasSearchPipelineParser(primaryParser, options)
        def context = createContext(searchItem, true)

        when:
        def result = tested.parse(context)

        then:
        result.getStageObjects() == expectedSearchResult.getStageObjects()
        result.getStageObjects().size() == 3
        result.getNestedOperatorResults().size() == 1
        result.getNestedOperatorResults()[0] instanceof SearchOperatorResultForAtlasSearch
        result.getNestedOperatorResults()[0].getOperatorType() == OlingoOperatorType.SEARCH
        result.getNestedOperatorResults()[0].getStageObjects() == expectedSearchResult.getStageObjects()
    }

    @Unroll
    def "should delegate to lookupSearchParser when isFirstApplyItem is false: #searchExpr"() {
        given:
        def searchItem = parseSearchApplyItem(searchExpr)
        def primaryParser = createPrimarySearchParser()
        def lookupParser = createLookupSearchParser()
        def expectedLookupResult = lookupParser.parse(searchItem.getSearchOption())
        def tested = new ODataApplyToMongoAtlasSearchPipelineParser(primaryParser, lookupParser)
        def context = createContext(searchItem, false)

        when:
        def result = tested.parse(context)

        then:
        result.getOperatorType() == OlingoOperatorType.APPLY
        result.getStageObjects() == expectedLookupResult.getStageObjects()
        result.getNestedOperatorResults().size() == 1
        result.getNestedOperatorResults()[0] instanceof SearchOperatorResultForAtlasSearch
        result.getNestedOperatorResults()[0].getOperatorType() == OlingoOperatorType.SEARCH
        result.getNestedOperatorResults()[0].getStageObjects() == expectedLookupResult.getStageObjects()

        where:
        searchExpr << [
                "database",
                "search",
                "database AND search",
                "database OR \"only search\""
        ]
    }

    def "should forward options to lookupSearchParser when isFirstApplyItem is false"() {
        given:
        def searchItem = parseSearchApplyItem("search")
        def primaryParser = createPrimarySearchParser()
        def lookupParser = createLookupSearchParser()
        def options = DefaultODataSearchToMongoAtlasSearchOptions.builder()
                .withDefaultTextScore(0.01d)
                .withScoreFieldName("lookup_score")
                .build()
        def expectedLookupResult = lookupParser.parse(searchItem.getSearchOption(), options)
        def tested = new ODataApplyToMongoAtlasSearchPipelineParser(primaryParser, lookupParser, options)
        def context = createContext(searchItem, false)

        when:
        def result = tested.parse(context)

        then:
        result.getStageObjects() == expectedLookupResult.getStageObjects()
        result.getNestedOperatorResults().size() == 1
        result.getNestedOperatorResults()[0] instanceof SearchOperatorResultForAtlasSearch
        result.getNestedOperatorResults()[0].getOperatorType() == OlingoOperatorType.SEARCH
        result.getNestedOperatorResults()[0].getStageObjects() == expectedLookupResult.getStageObjects()
    }

    def "should fall back to atlasSearchParser when isFirstApplyItem is false and atlasSearchParser is an ODataSearchToMongoAtlasSearchLookupParser"() {
        given:
        def searchItem = parseSearchApplyItem("database")
        def lookupParser = createLookupSearchParser()
        def expectedLookupResult = lookupParser.parse(searchItem.getSearchOption())
        def tested = new ODataApplyToMongoAtlasSearchPipelineParser(lookupParser)
        def context = createContext(searchItem, false)

        when:
        def result = tested.parse(context)

        then:
        result.getStageObjects() == expectedLookupResult.getStageObjects()
        result.getNestedOperatorResults().size() == 1
        result.getNestedOperatorResults()[0] instanceof SearchOperatorResultForAtlasSearch
        result.getNestedOperatorResults()[0].getOperatorType() == OlingoOperatorType.SEARCH
        result.getNestedOperatorResults()[0].getStageObjects() == expectedLookupResult.getStageObjects()
    }

    def "should throw IllegalArgumentException when isFirstApplyItem is true and atlasSearchParser is null"() {
        given:
        def searchItem = parseSearchApplyItem("database")
        def tested = new ODataApplyToMongoAtlasSearchPipelineParser(null, createLookupSearchParser())
        def context = createContext(searchItem, true)

        when:
        tested.parse(context)

        then:
        def e = thrown(IllegalArgumentException)
        e.message == "Atlas \$search parser is not configured for the first stage in the pipeline."
    }

    def "should throw IllegalArgumentException when isFirstApplyItem is false without lookupSearchParser and non-lookup atlasSearchParser"() {
        given:
        def searchItem = parseSearchApplyItem("database")
        def tested = new ODataApplyToMongoAtlasSearchPipelineParser(createPrimarySearchParser())
        def context = createContext(searchItem, false)

        when:
        tested.parse(context)

        then:
        def e = thrown(IllegalArgumentException)
        e.message == "Atlas \$search must be the first stage in the pipeline."
    }
}
