package com.github.starnowski.jamolingo.core.operators.url

import com.github.starnowski.jamolingo.core.AbstractSpecification
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType
import com.github.starnowski.jamolingo.core.operators.search.DefaultODataSearchToMongoAtlasSearchOptions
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

class UrlParserSearchTest extends AbstractSpecification {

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

    @Unroll
    def "should parse primary \$search query matching ODataSearchToMongoAtlasSearchParser in LIST mode: #search"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$search=" + search, null, null)
        def primaryParser = createPrimarySearchParser()
        def expectedSearchResult = primaryParser.parse(uriInfo.getSearchOption())
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withSearchParser(primaryParser)
                .build()
        def tested = new UrlParser()

        when:
        def results = tested.parse(uriInfo, context)

        then:
        results.size() == 1
        def result = results.get(0)
        result.getOperatorType() == OlingoOperatorType.URL_LIST
        result.getMode() == UrlParserMode.LIST
        result.getStageObjects() == expectedSearchResult.getStageObjects()
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [OlingoOperatorType.SEARCH]
        result.getFacetOperatorResults().isEmpty()

        where:
        search << [
                "database",
                "search",
                "database AND search",
                "database OR \"only search\""
        ]
    }

    def "should parse primary \$search with ODataSearchToMongoAtlasSearchOptions and custom scoreFieldName"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$search=search", null, null)
        def primaryParser = createPrimarySearchParser()
        def options = DefaultODataSearchToMongoAtlasSearchOptions.builder()
                .withDefaultTextScore(0.01d)
                .withScoreFieldName("relevanceScore")
                .build()
        def expectedSearchResult = primaryParser.parse(uriInfo.getSearchOption(), options)
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withSearchParser(primaryParser)
                .withSearchOptions(options)
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)

        then:
        result.getStageObjects() == expectedSearchResult.getStageObjects()
        result.getStageObjects().size() == 3
        ((Document) result.getStageObjects()[0]).containsKey('$search')
        ((Document) result.getStageObjects()[1]).containsKey('$set')
        ((Document) result.getStageObjects()[2]).containsKey('$match')
        result.getAddedMongoDocumentProperties() == ["relevanceScore"]
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [OlingoOperatorType.SEARCH]
    }

    @Unroll
    def "should switch to lookupSearchParser when stage-producing \$apply precedes \$search: #search"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$apply=filter(contains(plainString,'search'))&\$search=" + search, null, null)
        def primaryParser = createPrimarySearchParser()
        def lookupParser = createLookupSearchParser()
        def expectedLookupResult = lookupParser.parse(uriInfo.getSearchOption())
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
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.APPLY,
                OlingoOperatorType.SEARCH
        ]
        result.getNestedOperatorResults()[1].getStageObjects() == expectedLookupResult.getStageObjects()
        ((Document) result.getStageObjects()[0]).containsKey('$match')
        ((Document) result.getStageObjects()[1]).containsKey('$lookup')
        ((Document) result.getStageObjects()[2]).containsKey('$match')

        where:
        search << [
                "database",
                "search",
                "database AND search",
                "database OR \"only search\""
        ]
    }

    def "should forward searchOptions to lookupSearchParser when \$search follows \$apply"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$apply=filter(contains(plainString,'search'))&\$search=search", null, null)
        def primaryParser = createPrimarySearchParser()
        def lookupParser = createLookupSearchParser()
        def options = DefaultODataSearchToMongoAtlasSearchOptions.builder()
                .withDefaultTextScore(0.01d)
                .build()
        def expectedLookupResult = lookupParser.parse(uriInfo.getSearchOption(), options)
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withSearchParser(primaryParser)
                .withLookupSearchParser(lookupParser)
                .withSearchOptions(options)
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)

        then:
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.APPLY,
                OlingoOperatorType.SEARCH
        ]
        result.getNestedOperatorResults()[1].getStageObjects() == expectedLookupResult.getStageObjects()
    }

    def "should fall back to searchParser when it is an ODataSearchToMongoAtlasSearchLookupParser and lookupSearchParser is null"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$apply=filter(contains(plainString,'search'))&\$search=database", null, null)
        def lookupParser = createLookupSearchParser()
        def expectedLookupResult = lookupParser.parse(uriInfo.getSearchOption())
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withSearchParser(lookupParser)
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)

        then:
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.APPLY,
                OlingoOperatorType.SEARCH
        ]
        result.getNestedOperatorResults()[1].getStageObjects() == expectedLookupResult.getStageObjects()
    }

    def "should use primary searchParser as first stage when preceding \$apply=identity produces zero stages"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$apply=identity&\$search=database", null, null)
        def primaryParser = createPrimarySearchParser()
        def expectedSearchResult = primaryParser.parse(uriInfo.getSearchOption())
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withSearchParser(primaryParser)
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)

        then:
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [OlingoOperatorType.SEARCH]
        result.getStageObjects() == expectedSearchResult.getStageObjects()
        ((Document) result.getStageObjects()[0]).containsKey('$search')
    }

    def "should include \$search in pre-count pipeline for COUNT and pre-facet pipeline for LIST_COUNT"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2",
                        "\$search=search&\$filter=plainString eq 'only search'&\$orderby=plainString desc&\$top=1",
                        null, null)
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.COUNT, UrlParserMode.LIST_COUNT)
                .withSearchParser(createPrimarySearchParser())
                .build()
        def tested = new UrlParser()

        when:
        def results = tested.parse(uriInfo, context)
        def countResult = results[0]
        def listCountResult = results[1]

        then: "COUNT mode places \$search before \$filter and \$count"
        countResult.getOperatorType() == OlingoOperatorType.URL_COUNT
        countResult.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.SEARCH,
                OlingoOperatorType.FILTER,
                OlingoOperatorType.COUNT
        ]
        ((Document) countResult.getStageObjects()[0]).containsKey('$search')
        ((Document) countResult.getStageObjects()[1]).containsKey('$match')
        countResult.getStageObjects()[2] == new Document('$count', 'count')

        and: "LIST_COUNT mode places \$search before \$facet and never inside \$facet"
        listCountResult.getOperatorType() == OlingoOperatorType.URL_LIST_COUNT
        listCountResult.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.SEARCH,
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

    def "should include lookup \$search after \$apply in pre-count pipeline for COUNT and pre-facet pipeline for LIST_COUNT"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2",
                        "\$apply=filter(contains(plainString,'search'))&\$search=database&\$top=1",
                        null, null)
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.COUNT, UrlParserMode.LIST_COUNT)
                .withSearchParser(createPrimarySearchParser())
                .withLookupSearchParser(createLookupSearchParser())
                .build()
        def tested = new UrlParser()

        when:
        def results = tested.parse(uriInfo, context)
        def countResult = results[0]
        def listCountResult = results[1]

        then:
        countResult.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.APPLY,
                OlingoOperatorType.SEARCH,
                OlingoOperatorType.COUNT
        ]
        ((Document) countResult.getStageObjects()[0]).containsKey('$match')
        ((Document) countResult.getStageObjects()[1]).containsKey('$lookup')
        ((Document) countResult.getStageObjects()[2]).containsKey('$match')
        countResult.getStageObjects()[3] == new Document('$count', 'count')

        and:
        listCountResult.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.APPLY,
                OlingoOperatorType.SEARCH,
                OlingoOperatorType.URL_LIST_COUNT
        ]
        ((Document) listCountResult.getStageObjects()[3]).containsKey('$facet')
    }

    def "should keep \$search as first stage when auto navigation lookup is enabled for \$filter"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_url_auto_nav_lookups.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("mainItems", "\$search=hello&\$filter=filterRef/status eq 'ACTIVE'", null, null)
        def navLookupContext = DefaultNavigationPropertyLookupContext.builder()
                .withRootEdmEntityTypeName("MyService.MainItem")
                .build()
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withSearchParser(createPrimarySearchParser())
                .withNavigationPropertyLookupContext(navLookupContext)
                .withAutoNavigationLookupsStageBuilderConfig(
                        DefaultAutoNavigationLookupsStageBuilderConfig.builder()
                                .withFilter(true)
                                .build())
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)

        then:
        def stages = result.getStageObjects() as List<Document>
        stages.size() == 5
        stages[0].containsKey('$search')
        stages[1].containsKey('$lookup')
        stages[1].get('$lookup', Document.class).getString("as") == "filterRef"
        stages[2].containsKey('$unwind')
        stages[3].containsKey('$match')
        stages[4] == new Document('$unset', ['filterRef'])
    }

    def "should use lookupSearchParser when auto navigation lookup precedes \$apply before \$search"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_url_auto_nav_lookups.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("mainItems", "\$apply=filter(applyRef/region eq 'EU')&\$search=hello", null, null)
        def navLookupContext = DefaultNavigationPropertyLookupContext.builder()
                .withRootEdmEntityTypeName("MyService.MainItem")
                .build()
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withSearchParser(createPrimarySearchParser())
                .withLookupSearchParser(createLookupSearchParser())
                .withNavigationPropertyLookupContext(navLookupContext)
                .withAutoNavigationLookupsStageBuilderConfig(
                        DefaultAutoNavigationLookupsStageBuilderConfig.builder()
                                .withApply(true)
                                .build())
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)

        then:
        def stages = result.getStageObjects() as List<Document>
        stages.size() == 6
        // 0: applyRef $lookup, 1: applyRef $unwind, 2: $apply $match, 3: search $lookup, 4: search $match, 5: $unset applyRef
        stages[0].containsKey('$lookup')
        stages[0].get('$lookup', Document.class).getString("as") == "applyRef"
        stages[1].containsKey('$unwind')
        stages[2].containsKey('$match')
        stages[3].containsKey('$lookup')
        stages[3].get('$lookup', Document.class).getString("as") == "metaResult"
        stages[4].containsKey('$match')
        stages[5] == new Document('$unset', ['applyRef'])
    }

    def "should throw IllegalArgumentException when \$search is present without searchParser"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$search=database", null, null)
        def tested = new UrlParser()

        when:
        tested.parse(uriInfo, DefaultUrlParserContext.builder().addMode(UrlParserMode.LIST).build())

        then:
        thrown(IllegalArgumentException)
    }

    def "should throw IllegalArgumentException when \$search follows stage-producing \$apply without lookupSearchParser"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$apply=filter(contains(plainString,'search'))&\$search=database", null, null)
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
}
