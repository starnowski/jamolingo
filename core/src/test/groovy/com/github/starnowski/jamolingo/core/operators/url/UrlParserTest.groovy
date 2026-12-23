package com.github.starnowski.jamolingo.core.operators.url

import com.github.starnowski.jamolingo.common.beans.KeyValue
import com.github.starnowski.jamolingo.core.AbstractSpecification
import com.github.starnowski.jamolingo.core.context.DefaultEdmMongoContextFacade
import com.github.starnowski.jamolingo.core.context.EntityPropertiesMongoPathContextBuilder
import com.github.starnowski.jamolingo.core.mapping.ODataMongoMappingFactory
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType
import com.github.starnowski.jamolingo.core.operators.apply.ODataApplyToMongoAggregationPipelineParser
import com.github.starnowski.jamolingo.core.operators.expand.ODataExpandToMongoAggregationPipelineParser
import com.github.starnowski.jamolingo.core.operators.filter.ODataFilterToMongoMatchParser
import com.github.starnowski.jamolingo.core.operators.orderby.DefaultOdataOrderByToMongoSortParserContext
import com.github.starnowski.jamolingo.core.operators.orderby.SortProperty
import com.github.starnowski.jamolingo.core.operators.search.DefaultODataSearchToMongoAtlasSearchOptions
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchLookupParser
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchOptions
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchParser
import com.github.starnowski.jamolingo.core.operators.search.SearchDocumentForQueryStringFactory
import com.github.starnowski.jamolingo.core.operators.select.DefaultOdataSelectToMongoProjectParserContext
import com.github.starnowski.jamolingo.core.operators.select.OdataSelectToMongoProjectParser
import com.github.starnowski.jamolingo.core.utils.DefaultNavigationPropertyLookupContext
import org.apache.olingo.commons.api.edm.Edm
import org.apache.olingo.server.api.OData
import org.apache.olingo.server.api.uri.UriInfo
import org.apache.olingo.server.api.uri.queryoption.search.SearchExpression
import org.apache.olingo.server.core.uri.parser.Parser
import org.bson.Document
import org.bson.conversions.Bson
import spock.lang.Unroll

class UrlParserTest extends AbstractSpecification {

    private static SearchDocumentForQueryStringFactory createSearchFactory() {
        return new SearchDocumentForQueryStringFactory() {
            @Override
            Bson build(
                    SearchExpression searchExpression,
                    SearchDocumentForQueryStringFactory.QueryStringParsingResult queryStringParsingResult,
                    ODataSearchToMongoAtlasSearchOptions options) {
                return new Document()
                        .append("index", "default")
                        .append("queryString", new Document()
                                .append("query", queryStringParsingResult.getQuery())
                                .append("path", ["plainString"]))
            }
        }
    }

    // -------------------------------------------------------------------------
    // Ported integration test cases (UrlParserMode.LIST)
    // -------------------------------------------------------------------------

    @Unroll
    def "should parse \$filter query matching ODataFilterToMongoMatchParser in LIST mode: #filter"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$filter=" + filter, null, null)
        def expectedFilterResult = new ODataFilterToMongoMatchParser().parse(uriInfo.getFilterOption())
        def context = DefaultUrlParserContext.builder().addMode(UrlParserMode.LIST).build()
        def tested = new UrlParser()

        when:
        def results = tested.parse(uriInfo, context)

        then:
        results.size() == 1
        def result = results.get(0)
        result.getOperatorType() == OlingoOperatorType.URL_LIST
        result.getMode() == UrlParserMode.LIST
        result.getStageObjects() == expectedFilterResult.getStageObjects()
        result.getUsedMongoDocumentProperties() == expectedFilterResult.getUsedMongoDocumentProperties()
        result.getNestedOperatorResults().size() == 1
        result.getNestedOperatorResults().get(0).getOperatorType() == OlingoOperatorType.FILTER
        result.getFacetOperatorResults().isEmpty()

        where:
        filter << [
                "plainString eq 'eOMtThyhVNLWUZNRcBaQKxI'",
                "plainString ne 'eOMtThyhVNLWUZNRcBaQKxI'",
                "smallInteger gt -1188957731",
                "smallInteger ge -1188957731",
                "smallInteger lt -113",
                "smallInteger le -113",
                "smallInteger eq -113 and plainString eq 'Poem'",
                "plainString eq 'Mario' or plainString eq 'Poem'",
                "not (plainString eq 'Mario')",
                "plainString in ('Mario', 'Poem')",
                "contains(password, 'Secret')",
                "contains(password, 'secret')",
                "contains(password, 'WORD')",
                "startswith(password, 'My')",
                "startswith(password, 'my')",
                "endswith(password, '123')",
                "endswith(password, 'Secret123')",
                "endswith(password, 'secret123')",
                "tolower(plainString) eq 'mario'",
                "toupper(plainString) eq 'MARIO'",
                "length(plainString) eq 5"
        ]
    }

    @Unroll
    def "should parse \$apply query matching ODataApplyToMongoAggregationPipelineParser in LIST mode: #applyQuery"() {
        given:
        Edm edm = loadEmdProvider(edmFile)
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$apply=" + applyQuery, null, null)
        def expectedApplyResult = new ODataApplyToMongoAggregationPipelineParser()
                .parse(uriInfo.getApplyOption(), DefaultEdmMongoContextFacade.builder().build())
        def context = DefaultUrlParserContext.builder().addMode(UrlParserMode.LIST).build()
        def tested = new UrlParser()

        when:
        def results = tested.parse(uriInfo, context)

        then:
        results.size() == 1
        def result = results.get(0)
        result.getOperatorType() == OlingoOperatorType.URL_LIST
        result.getMode() == UrlParserMode.LIST
        result.getStageObjects() == expectedApplyResult.getStageObjects()
        result.getFacetOperatorResults().isEmpty()
        if (expectStages) {
            assert result.getNestedOperatorResults().size() == 1
            assert result.getNestedOperatorResults().get(0).getOperatorType() == OlingoOperatorType.APPLY
        } else {
            assert result.getStageObjects().isEmpty()
            assert result.getNestedOperatorResults().isEmpty()
        }

        where:
        edmFile                      | applyQuery                                                                                                                                      | expectStages
        "edm/edm6_filter_main.xml"   | "filter(plainString eq 'eOMtThyhVNLWUZNRcBaQKxI')"                                                                                              | true
        "edm/edm6_filter_main.xml"   | "filter(plainString eq 'Some text')"                                                                                                            | true
        "edm/edm6_filter_main.xml"   | "identity"                                                                                                                                      | false
        "edm/edm6_filter_main.xml"   | "groupby((plainString))"                                                                                                                        | true
        "edm/edm6_filter_main.xml"   | "orderby(smallInteger,plainString)/top(2)"                                                                                                      | true
        "edm/edm6_filter_main.xml"   | "orderby(smallInteger desc,plainString)/top(1)"                                                                                                 | true
        "edm/edm6_filter_main.xml"   | "orderby(smallInteger,plainString)/skip(1)/top(1)"                                                                                              | true
        "edm/edm6_filter_main.xml"   | "filter(plainString eq 'Mario')/groupby((plainString))"                                                                                         | true
        "edm/edm6_filter_main.xml"   | "filter(plainString eq 'Poem')/groupby((plainString,smallInteger))"                                                                             | true
        "edm/edm6_filter_main.xml"   | "topcount(2,smallInteger)"                                                                                                                      | true
        "edm/edm6_filter_main.xml"   | "bottomcount(2,smallInteger)"                                                                                                                   | true
        "edm/edm8_apply_aggregate.xml" | "topsum(800,genericInteger)"                                                                                                                  | true
        "edm/edm8_apply_aggregate.xml" | "bottomsum(160,genericInteger)"                                                                                                               | true
        "edm/edm8_apply_aggregate.xml" | "toppercent(50,genericInteger)"                                                                                                               | true
        "edm/edm8_apply_aggregate.xml" | "bottompercent(15,genericInteger)"                                                                                                            | true
        "edm/edm8_apply_aggregate.xml" | "aggregate(\$count as totalCount)"                                                                                                            | true
        "edm/edm8_apply_aggregate.xml" | "groupby((plainString2),aggregate(genericInteger with sum as genericIntegerSum))"                                                             | true
        "edm/edm8_apply_aggregate.xml" | "groupby((plainString2),aggregate(genericInteger with max as genericIntegerMax))"                                                             | true
        "edm/edm8_apply_aggregate.xml" | "groupby((plainString2),aggregate(genericInteger with min as genericIntegerMin))"                                                             | true
        "edm/edm8_apply_aggregate.xml" | "groupby((plainString2),aggregate(genericInteger with average as genericIntegerAvg))"                                                         | true
        "edm/edm8_apply_aggregate.xml" | "groupby((plainString2),aggregate(smallInteger1 with countdistinct as smallInteger1Countdistinct))"                                           | true
        "edm/edm8_apply_aggregate.xml" | "groupby((plainString2),aggregate(\$count as plainString2Count))"                                                                             | true
        "edm/edm8_apply_aggregate.xml" | "groupby((plainString2),aggregate(genericInteger with average as genericIntegerAvg,smallInteger1 with countdistinct as smallInteger1Countdistinct))" | true
        "edm/edm8_apply_aggregate.xml" | "compute(genericInteger add 10 as genericIntegerPlus10)"                                                                                      | true
        "edm/edm8_apply_aggregate.xml" | "compute(genericInteger mul 2 add 5 as calcValue)"                                                                                            | true
        "edm/edm8_apply_aggregate.xml" | "filter(plainString2 eq 'Electronics')/compute(genericInteger sub 5 as calcValue)/groupby((plainString2),aggregate(calcValue with sum as calcValueSum))" | true
        "edm/edm8_apply_aggregate.xml" | "concat(filter(plainString1 eq 'Laptop'),filter(plainString1 eq 'Tablet'))"                                                                   | true
        "edm/edm8_apply_aggregate.xml" | "concat(filter(plainString1 eq 'Laptop'),groupby((plainString2),aggregate(genericInteger with sum as calcValueSum)))"                         | true
    }

    @Unroll
    def "should parse \$orderby query in LIST mode: #orderByClause"() {
        given:
        Edm edm = loadEmdProvider("edm/edm1.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("Items", "\$orderby=" + orderByClause, null, null)
        def context = DefaultUrlParserContext.builder().addMode(UrlParserMode.LIST).build()
        def tested = new UrlParser()

        when:
        def results = tested.parse(uriInfo, context)

        then:
        results.size() == 1
        def result = results.get(0)
        result.getOperatorType() == OlingoOperatorType.URL_LIST
        result.getStageObjects() == [new Document('$sort', new Document('plainString', expectedDirection))]
        result.getUsedMongoDocumentProperties() == ["plainString"]
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [OlingoOperatorType.ORDERBY]
        result.getFacetOperatorResults().isEmpty()

        where:
        orderByClause      | expectedDirection
        "plainString asc"  | 1
        "plainString desc" | -1
    }

    @Unroll
    def "should parse \$select query matching OdataSelectToMongoProjectParser in LIST mode: #selectFields"() {
        given:
        Edm edm = loadEmdProvider(edmPath)
        def factory = new ODataMongoMappingFactory()
        def odataMapping = factory.build(edm.getSchema(schema))
        def entityMapping = odataMapping.getEntities().get(entityType)
        def pathContext = new EntityPropertiesMongoPathContextBuilder().build(entityMapping)
        def facade = DefaultEdmMongoContextFacade.builder()
                .withEntityPropertiesMongoPathContext(pathContext)
                .build()
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri(entitySet, "\$select=" + selectFields.join(","), null, null)
        def expectedSelectResult = new OdataSelectToMongoProjectParser()
                .parse(uriInfo.getSelectOption(), facade)
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withEdmMongoContextFacade(facade)
                .build()
        def tested = new UrlParser()

        when:
        def results = tested.parse(uriInfo, context)

        then:
        results.size() == 1
        def result = results.get(0)
        result.getOperatorType() == OlingoOperatorType.URL_LIST
        result.getStageObjects() == expectedSelectResult.getStageObjects()
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [OlingoOperatorType.SELECT]
        result.getFacetOperatorResults().isEmpty()

        where:
        edmPath                                                                | selectFields                                                                            | schema           | entityType         | entitySet
        "edm/edm1.xml"                                                         | ["plainString"]                                                                         | "Demo"           | "Item"             | "Items"
        "edm/edm3_complextype_with_circular_reference_collection.xml"          | ["Addresses"]                                                                           | "Demo"           | "Item"             | "Items"
        "edm/edm4_complextype_with_long_circular_reference.xml"                | ["Definition/ExecutionContext/TriggeredBy", "Definition/WorkflowKey", "Definition/Steps"] | "Workflow.Model" | "WorkflowInstance" | "WorkflowInstances"
        "edm/edm3_complextype_with_circular_reference_collection.xml"          | ["plainString", "Name"]                                                                 | "Demo"           | "Item"             | "Items"
        "edm/edm3_complextype_with_circular_reference_collection.xml"          | ["Addresses/City"]                                                                      | "Demo"           | "Item"             | "Items"
        "edm/edm4_complextype_with_long_circular_reference.xml"                | ["InstanceId"]                                                                          | "Workflow.Model" | "WorkflowInstance" | "WorkflowInstances"
        "edm/edm4_complextype_with_long_circular_reference.xml"                | ["Definition/Version"]                                                                  | "Workflow.Model" | "WorkflowInstance" | "WorkflowInstances"
    }

    @Unroll
    def "should parse \$skip=#skipValue in LIST mode"() {
        given:
        Edm edm = loadEmdProvider("edm/edm1.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("Items", "\$skip=" + skipValue, null, null)
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, UrlParserMode.LIST)

        then:
        result.getOperatorType() == OlingoOperatorType.URL_LIST
        result.getStageObjects() == [new Document('$skip', skipValue)]
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [OlingoOperatorType.SKIP]
        result.getFacetOperatorResults().isEmpty()

        where:
        skipValue << [1, 2, 3]
    }

    @Unroll
    def "should parse \$top=#topValue in LIST mode"() {
        given:
        Edm edm = loadEmdProvider("edm/edm1.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("Items", "\$top=" + topValue, null, null)
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, UrlParserMode.LIST)

        then:
        result.getOperatorType() == OlingoOperatorType.URL_LIST
        result.getStageObjects() == [new Document('$limit', topValue)]
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [OlingoOperatorType.TOP]
        result.getFacetOperatorResults().isEmpty()

        where:
        topValue << [1, 2, 3]
    }

    // -------------------------------------------------------------------------
    // COUNT mode tests
    // -------------------------------------------------------------------------

    def "should parse COUNT mode including only pre-count stages and ignoring orderby, skip, top, and select"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2",
                        "\$filter=plainString eq 'Mario'&\$count=true&\$orderby=plainString desc&\$skip=5&\$top=10&\$select=plainString",
                        null, null)
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.COUNT)
                .withCountFieldName("total")
                .build()
        def tested = new UrlParser()

        when:
        def results = tested.parse(uriInfo, context)

        then:
        results.size() == 1
        def result = results.get(0)
        result.getOperatorType() == OlingoOperatorType.URL_COUNT
        result.getMode() == UrlParserMode.COUNT
        result.getStageObjects().size() == 2
        ((Document) result.getStageObjects().get(0)).containsKey('$match')
        result.getStageObjects().get(1) == new Document('$count', 'total')
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.FILTER,
                OlingoOperatorType.COUNT
        ]
        result.isDocumentShapeRedefined()
        result.getAddedMongoDocumentProperties() == ["total"]
        result.getWrittenMongoDocumentProperties() == ["total"]
        result.getUsedMongoDocumentProperties() == ["plainString"]
        result.getFacetOperatorResults().isEmpty()
    }

    def "should synthesize count stage in COUNT mode when \$count is omitted from URI"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$filter=plainString eq 'Mario'&\$top=2", null, null)
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, UrlParserMode.COUNT)

        then:
        result.getOperatorType() == OlingoOperatorType.URL_COUNT
        result.getStageObjects().size() == 2
        result.getStageObjects().get(1) == new Document('$count', 'count')
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.FILTER,
                OlingoOperatorType.COUNT
        ]
    }

    def "should omit \$count stage in COUNT mode when \$count=false is explicitly set"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$filter=plainString eq 'Mario'&\$count=false", null, null)
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, UrlParserMode.COUNT)

        then:
        result.getOperatorType() == OlingoOperatorType.URL_COUNT
        result.getStageObjects().size() == 1
        ((Document) result.getStageObjects().get(0)).containsKey('$match')
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [OlingoOperatorType.FILTER]
    }

    // -------------------------------------------------------------------------
    // LIST_COUNT mode tests ($facet with count and list branches)
    // -------------------------------------------------------------------------

    def "should parse LIST_COUNT mode with pre-facet stages and \$facet containing count and list branches"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2",
                        "\$apply=compute(smallInteger add 1 as nextInt)&\$filter=plainString eq 'Mario'&\$count=true&\$orderby=plainString asc&\$skip=1&\$top=5&\$select=plainString",
                        null, null)
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, UrlParserMode.LIST_COUNT)

        then:
        result.getOperatorType() == OlingoOperatorType.URL_LIST_COUNT
        result.getMode() == UrlParserMode.LIST_COUNT
        result.isDocumentShapeRedefined()

        // Pre-facet stages: $apply ($addFields), $filter ($match), then $facet
        result.getStageObjects().size() == 3
        ((Document) result.getStageObjects().get(0)).containsKey('$addFields')
        ((Document) result.getStageObjects().get(1)).containsKey('$match')
        ((Document) result.getStageObjects().get(2)).containsKey('$facet')

        def facetDoc = ((Document) result.getStageObjects().get(2)).get('$facet', Document.class)
        facetDoc.keySet() as List == [UrlResult.FACET_COUNT_KEY, UrlResult.FACET_LIST_KEY]
        facetDoc.get(UrlResult.FACET_COUNT_KEY) == [new Document('$count', 'count')]
        def listBranchStages = facetDoc.get(UrlResult.FACET_LIST_KEY) as List<Document>
        listBranchStages.size() == 4
        listBranchStages[0] == new Document('$sort', new Document('plainString', 1))
        listBranchStages[1] == new Document('$skip', 1)
        listBranchStages[2] == new Document('$limit', 5)
        listBranchStages[3].containsKey('$project')

        // Nested operator results: APPLY, FILTER, URL_LIST_COUNT ($facet stage)
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.APPLY,
                OlingoOperatorType.FILTER,
                OlingoOperatorType.URL_LIST_COUNT
        ]

        // Facet operator results directly on URL_LIST_COUNT result
        new ArrayList<>(result.getFacetOperatorResults().keySet()) == [UrlResult.FACET_COUNT_KEY, UrlResult.FACET_LIST_KEY]
        result.getFacetOperatorResults().get(UrlResult.FACET_COUNT_KEY).collect { it.getOperatorType() } == [
                OlingoOperatorType.COUNT
        ]
        result.getFacetOperatorResults().get(UrlResult.FACET_LIST_KEY).collect { it.getOperatorType() } == [
                OlingoOperatorType.ORDERBY,
                OlingoOperatorType.SKIP,
                OlingoOperatorType.TOP,
                OlingoOperatorType.SELECT
        ]

        // Facet nested stage result also carries the same facetOperatorResults
        result.getNestedOperatorResults().last().getFacetOperatorResults() == result.getFacetOperatorResults()
    }

    def "should parse LIST_COUNT mode with empty list branch when no post-count options exist"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$filter=plainString eq 'Mario'&\$count=true", null, null)
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, UrlParserMode.LIST_COUNT)

        then:
        result.getOperatorType() == OlingoOperatorType.URL_LIST_COUNT
        result.getStageObjects().size() == 2
        def facetDoc = ((Document) result.getStageObjects().get(1)).get('$facet', Document.class)
        facetDoc.get(UrlResult.FACET_COUNT_KEY) == [new Document('$count', 'count')]
        facetDoc.get(UrlResult.FACET_LIST_KEY) == []
        result.getFacetOperatorResults().get(UrlResult.FACET_COUNT_KEY).collect { it.getOperatorType() } == [OlingoOperatorType.COUNT]
        result.getFacetOperatorResults().get(UrlResult.FACET_LIST_KEY).isEmpty()
    }

    // -------------------------------------------------------------------------
    // Multi-mode tests
    // -------------------------------------------------------------------------

    def "should return multiple UrlResult instances in exact requested mode order"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2",
                        "\$filter=plainString eq 'Mario'&\$count=true&\$orderby=plainString asc&\$top=5",
                        null, null)
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST, UrlParserMode.COUNT, UrlParserMode.LIST_COUNT)
                .build()
        def tested = new UrlParser()

        when:
        def results = tested.parse(uriInfo, context)

        then:
        results.size() == 3
        results.collect { it.getOperatorType() } == [
                OlingoOperatorType.URL_LIST,
                OlingoOperatorType.URL_COUNT,
                OlingoOperatorType.URL_LIST_COUNT
        ]
        results.collect { it.getMode() } == [
                UrlParserMode.LIST,
                UrlParserMode.COUNT,
                UrlParserMode.LIST_COUNT
        ]

        // LIST ignores $count
        results[0].getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.FILTER,
                OlingoOperatorType.ORDERBY,
                OlingoOperatorType.TOP
        ]
        results[0].getFacetOperatorResults().isEmpty()

        // COUNT ignores $orderby and $top
        results[1].getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.FILTER,
                OlingoOperatorType.COUNT
        ]
        results[1].getFacetOperatorResults().isEmpty()

        // LIST_COUNT has pre-facet FILTER and $facet with count + list
        results[2].getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.FILTER,
                OlingoOperatorType.URL_LIST_COUNT
        ]
        results[2].getFacetOperatorResults().get(UrlResult.FACET_COUNT_KEY).collect { it.getOperatorType() } == [
                OlingoOperatorType.COUNT
        ]
        results[2].getFacetOperatorResults().get(UrlResult.FACET_LIST_KEY).collect { it.getOperatorType() } == [
                OlingoOperatorType.ORDERBY,
                OlingoOperatorType.TOP
        ]
    }

    // -------------------------------------------------------------------------
    // Complete OData v4.01 evaluation order, $search, $expand + $select, $format
    // -------------------------------------------------------------------------

    def "should evaluate all system query options in exact OData v4.01 order including lookup search after \$apply, \$expand + \$select preservation, and \$format no-op"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_expand.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2",
                        "\$apply=filter(parentId gt 0)&\$search=hello&\$filter=_id gt 1&\$count=true&\$orderby=_id desc&\$skip=2&\$top=5&\$expand=parent&\$select=parentId&\$format=json",
                        null, null)
        def primarySearchParser = new ODataSearchToMongoAtlasSearchParser(createSearchFactory())
        def lookupSearchParser = new ODataSearchToMongoAtlasSearchLookupParser("examples2", primarySearchParser)
        def expandContext = ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .withEdmTablesToMongoDBCollections([(new KeyValue<>("MyService", "Example2")): "examples2"])
                .build()
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withSearchParser(primarySearchParser)
                .withLookupSearchParser(lookupSearchParser)
                .withExpandParserContext(expandContext)
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)

        then:
        result.getOperatorType() == OlingoOperatorType.URL_LIST
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.APPLY,
                OlingoOperatorType.SEARCH,
                OlingoOperatorType.FILTER,
                OlingoOperatorType.ORDERBY,
                OlingoOperatorType.SKIP,
                OlingoOperatorType.TOP,
                OlingoOperatorType.EXPAND,
                OlingoOperatorType.SELECT
        ]

        // Verify $search used lookupSearchParser ($lookup + $match) because $apply produced an earlier stage
        def searchStages = result.getNestedOperatorResults()[1].getStageObjects()
        searchStages.size() == 2
        ((Document) searchStages[0]).containsKey('$lookup')
        ((Document) searchStages[1]).containsKey('$match')

        // Verify $select preserved both requested "parentId" and expanded "parent"
        def selectStage = (Document) result.getNestedOperatorResults().last().getStageObjects().get(0)
        def projectDoc = selectStage.get('$project', Document.class)
        projectDoc.get("parentId") == 1
        projectDoc.get("parent") == 1
        projectDoc.get("_id") == 0
    }

    def "should use primary Atlas search parser as first stage when no earlier stages precede \$search"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$search=database&\$filter=plainString eq 'Mario'", null, null)
        def primarySearchParser = new ODataSearchToMongoAtlasSearchParser(createSearchFactory())
        def searchOptions = DefaultODataSearchToMongoAtlasSearchOptions.builder()
                .withDefaultTextScore(0.5d)
                .withScoreFieldName("custom_score")
                .build()
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withSearchParser(primarySearchParser)
                .withSearchOptions(searchOptions)
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)

        then:
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.SEARCH,
                OlingoOperatorType.FILTER
        ]
        // First stage is $search, followed by score $set + $match, then $filter $match
        result.getStageObjects().size() == 4
        ((Document) result.getStageObjects()[0]).containsKey('$search')
        ((Document) result.getStageObjects()[1]).containsKey('$set')
        ((Document) result.getStageObjects()[2]).containsKey('$match')
        ((Document) result.getStageObjects()[3]).containsKey('$match')
        result.getAddedMongoDocumentProperties() == ["custom_score"]
    }

    def "should throw IllegalArgumentException when \$search is present without searchParser"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$search=database", null, null)
        def tested = new UrlParser()

        when:
        tested.parse(uriInfo)

        then:
        thrown(IllegalArgumentException)
    }

    def "should throw IllegalArgumentException when \$search follows \$apply without lookupSearchParser"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$apply=filter(plainString eq 'Mario')&\$search=database", null, null)
        def primarySearchParser = new ODataSearchToMongoAtlasSearchParser(createSearchFactory())
        def context = DefaultUrlParserContext.builder()
                .withSearchParser(primarySearchParser)
                .build()
        def tested = new UrlParser()

        when:
        tested.parse(uriInfo, context)

        then:
        thrown(IllegalArgumentException)
    }

    def "should not turn \$select=* into inclusion projection when combined with \$expand"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_expand.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$expand=parent&\$select=*", null, null)
        def expandContext = ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .withEdmTablesToMongoDBCollections([(new KeyValue<>("MyService", "Example2")): "examples2"])
                .build()
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withExpandParserContext(expandContext)
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)

        then:
        def selectStage = (Document) result.getNestedOperatorResults().last().getStageObjects().get(0)
        selectStage == new Document('$project', new Document('_id', 0))
    }

    // -------------------------------------------------------------------------
    // Navigation property lookup/unset and custom operator contexts
    // -------------------------------------------------------------------------

    def "should not inject navigation property \$lookup and \$unset stages by default even when NavigationPropertyLookupContext is configured"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_expand.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$filter=parent/parentId eq 1", null, null)
        def navLookupContext = DefaultNavigationPropertyLookupContext.builder()
                .withRootEdmEntityTypeName("MyService.Example2")
                .withEdmTablesToMongoDBCollections([(new KeyValue<>("MyService", "Example2")): "examples2"])
                .build()
        def defaultContext = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withNavigationPropertyLookupContext(navLookupContext)
                .build()
        def enabledContext = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withNavigationPropertyLookupContext(navLookupContext)
                .withAutoNavigationLookupsStageBuilderConfig(
                        DefaultAutoNavigationLookupsStageBuilderConfig.builder()
                                .withFilter(true)
                                .build())
                .build()
        def tested = new UrlParser()

        when:
        def defaultResult = tested.parse(uriInfo, defaultContext).get(0)
        def enabledResult = tested.parse(uriInfo, enabledContext).get(0)

        then:
        // Default: only $match stage, no $lookup/$unwind/$unset
        defaultResult.getStageObjects().size() == 1
        ((Document) defaultResult.getStageObjects()[0]).containsKey('$match')

        // Opt-in enabled for $filter: $lookup -> $unwind -> $match -> $unset
        enabledResult.getStageObjects().size() == 4
        ((Document) enabledResult.getStageObjects()[0]).containsKey('$lookup')
        ((Document) enabledResult.getStageObjects()[1]).containsKey('$unwind')
        ((Document) enabledResult.getStageObjects()[2]).containsKey('$match')
        enabledResult.getStageObjects()[3] == new Document('$unset', ['parent'])
    }

    def "should apply custom orderByParserContext prepended sort properties and selectParserContext additionalFields"() {
        given:
        Edm edm = loadEmdProvider("edm/edm1.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("Items", "\$select=plainString", null, null)
        def orderByContext = DefaultOdataOrderByToMongoSortParserContext.builder()
                .withPrependedSortProperties([new SortProperty("_id", false)])
                .build()
        def selectContext = DefaultOdataSelectToMongoProjectParserContext.builder()
                .withAdditionalFields(["_id"] as Set)
                .build()
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withOrderByParserContext(orderByContext)
                .withSelectParserContext(selectContext)
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)

        then:
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.ORDERBY,
                OlingoOperatorType.SELECT
        ]
        result.getStageObjects()[0] == new Document('$sort', new Document('_id', 1))
        def projectDoc = ((Document) result.getStageObjects()[1]).get('$project', Document.class)
        projectDoc.get("plainString") == 1
        projectDoc.get("_id") == 1
    }

    // -------------------------------------------------------------------------
    // Edge cases
    // -------------------------------------------------------------------------

    def "should handle null UriInfo, null UrlParserMode, null context, and empty query options"() {
        given:
        Edm edm = loadEmdProvider("edm/edm1.xml")
        UriInfo emptyUriInfo = new Parser(edm, OData.newInstance())
                .parseUri("Items", "", null, null)
        def tested = new UrlParser()

        when:
        tested.parse(null)

        then:
        thrown(IllegalArgumentException)

        when:
        tested.parse(emptyUriInfo, (UrlParserMode) null)

        then:
        thrown(IllegalArgumentException)

        when:
        def defaultListResults = tested.parse(emptyUriInfo, (UrlParserContext) null)
        def defaultSingleResult = tested.parse(emptyUriInfo)
        def emptyCountResult = tested.parse(emptyUriInfo, UrlParserMode.COUNT)
        def emptyListCountResult = tested.parse(emptyUriInfo, UrlParserMode.LIST_COUNT)

        then:
        defaultListResults.size() == 1
        defaultListResults[0] == defaultSingleResult
        defaultSingleResult.getOperatorType() == OlingoOperatorType.URL_LIST
        defaultSingleResult.getStageObjects().isEmpty()
        defaultSingleResult.getNestedOperatorResults().isEmpty()

        emptyCountResult.getOperatorType() == OlingoOperatorType.URL_COUNT
        emptyCountResult.getStageObjects() == [new Document('$count', 'count')]
        emptyCountResult.getNestedOperatorResults().collect { it.getOperatorType() } == [OlingoOperatorType.COUNT]

        emptyListCountResult.getOperatorType() == OlingoOperatorType.URL_LIST_COUNT
        emptyListCountResult.getStageObjects() == [
                new Document('$facet', new Document('count', [new Document('$count', 'count')]).append('list', []))
        ]
        emptyListCountResult.getNestedOperatorResults().size() == 1
        emptyListCountResult.getFacetOperatorResults().get(UrlResult.FACET_COUNT_KEY).collect { it.getOperatorType() } == [OlingoOperatorType.COUNT]
        emptyListCountResult.getFacetOperatorResults().get(UrlResult.FACET_LIST_KEY).isEmpty()
    }

    // -------------------------------------------------------------------------
    // Key predicate integration (opt-in)
    // -------------------------------------------------------------------------

    def "should ignore key predicates by default for backward compatibility and include them when enabled"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_key_predicates.xml")
        def mapping = new ODataMongoMappingFactory().build(edm.getSchema("MyService"))
        def productMapping = mapping.getEntities().get("Product")
        productMapping.getProperties().get("id").withMongoName("_id").withType("objectId")
        def facade = DefaultEdmMongoContextFacade.builder()
                .withEntityPropertiesMongoPathContext(new EntityPropertiesMongoPathContextBuilder().build(productMapping))
                .build()
        def oidHex = "507f1f77bcf86cd799439011"
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("Products('${oidHex}')", "\$select=name,price", null, null)
        def tested = new UrlParser()

        when: "default context (includeKeyPredicates = false)"
        def defaultResult = tested.parse(uriInfo, DefaultUrlParserContext.builder()
                .withEdmMongoContextFacade(facade)
                .build()).get(0)

        and: "opt-in context (includeKeyPredicates = true)"
        def enabledResults = tested.parse(uriInfo, DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST, UrlParserMode.COUNT, UrlParserMode.LIST_COUNT)
                .withEdmMongoContextFacade(facade)
                .withIncludeKeyPredicates(true)
                .build())

        then: "default context keeps existing behavior (only \$project)"
        defaultResult.getNestedOperatorResults().collect { it.getOperatorType() } == [OlingoOperatorType.SELECT]
        defaultResult.getStageObjects().size() == 1
        ((Document) defaultResult.getStageObjects().get(0)).containsKey('$project')

        and: "enabled context prepends key predicate \$match across LIST, COUNT, and LIST_COUNT"
        def listResult = enabledResults.get(0)
        listResult.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.KEY_PREDICATE,
                OlingoOperatorType.SELECT
        ]
        listResult.getStageObjects().size() == 2
        listResult.getStageObjects().get(0) == new Document('$match', new Document("_id", new org.bson.types.ObjectId(oidHex)))
        listResult.getUsedMongoDocumentProperties().contains("_id")

        def countResult = enabledResults.get(1)
        countResult.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.KEY_PREDICATE,
                OlingoOperatorType.COUNT
        ]
        countResult.getStageObjects().get(0) == new Document('$match', new Document("_id", new org.bson.types.ObjectId(oidHex)))

        def listCountResult = enabledResults.get(2)
        listCountResult.getStageObjects().get(0) == new Document('$match', new Document("_id", new org.bson.types.ObjectId(oidHex)))
        ((Document) listCountResult.getStageObjects().get(1)).containsKey('$facet')
    }

    def "should include composite key predicate before \$expand when includeKeyPredicates is enabled"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_key_predicates.xml")
        def mapping = new ODataMongoMappingFactory().build(edm.getSchema("MyService"))
        def orderItemMapping = mapping.getEntities().get("OrderItem")
        orderItemMapping.getProperties().get("OrderId").withMongoPath("_id.orderId")
        orderItemMapping.getProperties().get("Line").withMongoPath("_id.line")
        def facade = DefaultEdmMongoContextFacade.builder()
                .withEntityPropertiesMongoPathContext(new EntityPropertiesMongoPathContextBuilder().build(orderItemMapping))
                .build()
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("OrderItems(OrderId=101,Line=2)", "\$expand=Product", null, null)
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, DefaultUrlParserContext.builder()
                .withEdmMongoContextFacade(facade)
                .withIncludeKeyPredicates(true)
                .build()).get(0)

        then:
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.KEY_PREDICATE,
                OlingoOperatorType.EXPAND
        ]
        result.getStageObjects().get(0) == new Document('$match', new Document('$and', [
                new Document("_id.orderId", 101),
                new Document("_id.line", 2)
        ]))
        ((Document) result.getStageObjects().get(1)).containsKey('$lookup')
    }

    def "should preserve MongoDB \$search-first rule when includeKeyPredicates and \$search are both present"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_key_predicates.xml")
        def oidHex = "507f1f77bcf86cd799439011"
        def searchParser = new ODataSearchToMongoAtlasSearchParser(createSearchFactory())
        def lookupSearchParser = new ODataSearchToMongoAtlasSearchLookupParser("Products", searchParser)
        def searchOptions = DefaultODataSearchToMongoAtlasSearchOptions.builder().build()
        def tested = new UrlParser()

        UriInfo searchAndKeyUri = new Parser(edm, OData.newInstance())
                .parseUri("Products('${oidHex}')", "\$search=widget&\$filter=price gt 10", null, null)
        UriInfo applySearchAndKeyUri = new Parser(edm, OData.newInstance())
                .parseUri("Products('${oidHex}')", "\$apply=compute(price mul 2 as doublePrice)&\$search=widget", null, null)

        when: "primary searchParser without \$apply -> \$search runs at stage 0, key \$match runs right after"
        def searchFirstResult = tested.parse(searchAndKeyUri, DefaultUrlParserContext.builder()
                .withIncludeKeyPredicates(true)
                .withSearchParser(searchParser)
                .withSearchOptions(searchOptions)
                .build()).get(0)

        and: "\$apply + \$search with lookupSearchParser -> key \$match runs at stage 0, \$apply next, lookup search after"
        def applyAndSearchResult = tested.parse(applySearchAndKeyUri, DefaultUrlParserContext.builder()
                .withIncludeKeyPredicates(true)
                .withSearchParser(searchParser)
                .withLookupSearchParser(lookupSearchParser)
                .withSearchOptions(searchOptions)
                .build()).get(0)

        then:
        searchFirstResult.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.SEARCH,
                OlingoOperatorType.KEY_PREDICATE,
                OlingoOperatorType.FILTER
        ]
        ((Document) searchFirstResult.getStageObjects().get(0)).containsKey('$search')
        searchFirstResult.getStageObjects().get(1) == new Document('$match', new Document("id", oidHex))

        applyAndSearchResult.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.KEY_PREDICATE,
                OlingoOperatorType.APPLY,
                OlingoOperatorType.SEARCH
        ]
        applyAndSearchResult.getStageObjects().get(0) == new Document('$match', new Document("id", oidHex))
    }

    def "should execute BEFORE and AFTER custom enrichers for KEY_PREDICATE when includeKeyPredicates is enabled"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_key_predicates.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("Products('abc')", null, null, null)
        def beforeStage = new Document('$match', new Document("tenantId", "t1"))
        def afterStage = new Document('$addFields', new Document("fromKey", true))
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, DefaultUrlParserContext.builder()
                .withIncludeKeyPredicates(true)
                .addRootCustomAggregationPipelineEnricherBefore(
                        OlingoOperatorType.KEY_PREDICATE,
                        { uri, ctx ->
                            com.github.starnowski.jamolingo.core.operators.DefaultCustomOperatorResult.builder()
                                    .withStageObjects([beforeStage])
                                    .build()
                        })
                .addRootCustomAggregationPipelineEnricherAfter(
                        OlingoOperatorType.KEY_PREDICATE,
                        { uri, ctx ->
                            com.github.starnowski.jamolingo.core.operators.DefaultCustomOperatorResult.builder()
                                    .withStageObjects([afterStage])
                                    .build()
                        })
                .build()).get(0)

        then:
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.CUSTOM,
                OlingoOperatorType.KEY_PREDICATE,
                OlingoOperatorType.CUSTOM
        ]
        result.getStageObjects() == [
                beforeStage,
                new Document('$match', new Document("id", "abc")),
                afterStage
        ]
    }
}
