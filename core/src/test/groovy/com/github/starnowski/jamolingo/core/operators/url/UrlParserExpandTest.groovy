package com.github.starnowski.jamolingo.core.operators.url

import com.github.starnowski.jamolingo.common.beans.KeyValue
import com.github.starnowski.jamolingo.core.AbstractSpecification
import com.github.starnowski.jamolingo.core.context.DefaultEdmMongoContextFacade
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType
import com.github.starnowski.jamolingo.core.operators.apply.ODataApplyToMongoAggregationPipelineParser
import com.github.starnowski.jamolingo.core.operators.expand.ODataExpandToMongoAggregationPipelineParser
import com.github.starnowski.jamolingo.core.operators.select.DefaultOdataSelectToMongoProjectParserContext
import com.github.starnowski.jamolingo.core.utils.DefaultNavigationPropertyLookupContext
import org.apache.olingo.commons.api.edm.Edm
import org.apache.olingo.server.api.OData
import org.apache.olingo.server.api.uri.UriInfo
import org.apache.olingo.server.core.uri.parser.Parser
import org.bson.Document
import spock.lang.Unroll

class UrlParserExpandTest extends AbstractSpecification {

    @Unroll
    def "should parse \$expand query matching ODataExpandToMongoAggregationPipelineParser in LIST mode: #expandQuery"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", expandQuery, null, null)
        def expectedExpandResult = new ODataExpandToMongoAggregationPipelineParser()
                .parse(uriInfo.getExpandOption(),
                        ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder().build())
        def context = DefaultUrlParserContext.builder().addMode(UrlParserMode.LIST).build()
        def tested = new UrlParser()

        when:
        def results = tested.parse(uriInfo, context)

        then:
        results.size() == 1
        def result = results.get(0)
        result.getOperatorType() == OlingoOperatorType.URL_LIST
        result.getMode() == UrlParserMode.LIST
        result.getStageObjects() == expectedExpandResult.getStageObjects()
        result.getUsedMongoDocumentProperties() == expectedExpandResult.getUsedMongoDocumentProperties()
        result.getAddedMongoDocumentProperties() == expectedExpandResult.getAddedMongoDocumentProperties()
        result.getUsedNavigationProperties() == expectedExpandResult.getUsedNavigationProperties()
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [OlingoOperatorType.EXPAND]
        result.getFacetOperatorResults().isEmpty()

        where:
        expandQuery << [
                "\$expand=category",
                "\$expand=category,children",
                "\$expand=category,children,treeType2s",
                "\$expand=children(\$levels=5)",
                "\$expand=children(\$levels=max)",
                "\$expand=treeType2s(\$levels=5;\$filter=index in (1, 2))",
                "\$expand=children(\$levels=3;\$filter=index in (2, 3, 4))",
                "\$expand=children(\$levels=3;\$filter=index in (2, 4))",
                "\$expand=children(\$levels=3;\$filter=index in (3, 4))",
                "\$expand=children(\$levels=max;\$orderby=index asc)",
                "\$expand=treeType2s(\$orderby=index asc)",
                "\$expand=treeType2s(\$orderby=index desc)",
                "\$expand=children(\$levels=max;\$top=2;\$orderby=index asc)",
                "\$expand=treeType2s(\$apply=concat(filter(categoryId eq 2),groupby((categoryId)));\$orderby=categoryId asc)",
                "\$expand=treeType2s(\$apply=groupby((categoryId),aggregate(\$count as totalCount))/filter(totalCount eq 1))",
                "\$expand=children(\$expand=treeType2s)"
        ]
    }

    def "should propagate custom ExpandParserContext collection mapping through UrlParserContext"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_expand.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$filter=_id eq 100&\$expand=children(\$filter=parentId eq 100;\$levels=2)", null, null)
        def expandContext = ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .withEdmTablesToMongoDBCollections([(new KeyValue<>("MyService", "Example2")): "examples"])
                .build()
        def expectedExpandResult = new ODataExpandToMongoAggregationPipelineParser()
                .parse(uriInfo.getExpandOption(), expandContext)
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withExpandParserContext(expandContext)
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)

        then:
        result.getOperatorType() == OlingoOperatorType.URL_LIST
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.FILTER,
                OlingoOperatorType.EXPAND
        ]
        result.getNestedOperatorResults()[1].getStageObjects() == expectedExpandResult.getStageObjects()
        def graphLookupStage = (Document) result.getNestedOperatorResults()[1].getStageObjects()[0]
        graphLookupStage.get('$graphLookup', Document.class).getString("from") == "examples"
    }

    def "should propagate custom ExpandParserContext useLookupForLevelGreaterThanOne and maxLevel"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", "\$expand=children(\$levels=max)", null, null)
        def expandContext = ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .withUseLookupForLevelGreaterThanOne(true)
                .withMaxLevel(3)
                .build()
        def expectedExpandResult = new ODataExpandToMongoAggregationPipelineParser()
                .parse(uriInfo.getExpandOption(), expandContext)
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withExpandParserContext(expandContext)
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)

        then:
        result.getStageObjects() == expectedExpandResult.getStageObjects()
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [OlingoOperatorType.EXPAND]
        // Lookup strategy uses $lookup rather than $graphLookup
        ((Document) result.getStageObjects()[0]).containsKey('$lookup')
        !((Document) result.getStageObjects()[0]).containsKey('$graphLookup')
    }

    def "should exclude \$expand in COUNT mode and include \$expand inside \$facet list branch in LIST_COUNT mode"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s",
                        "\$filter=_id eq 1&\$count=true&\$orderby=index asc&\$skip=1&\$top=5&\$expand=category,children&\$select=index",
                        null, null)
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.COUNT, UrlParserMode.LIST_COUNT)
                .build()
        def tested = new UrlParser()

        when:
        def results = tested.parse(uriInfo, context)
        def countResult = results[0]
        def listCountResult = results[1]

        then: "COUNT mode only includes pre-count FILTER and COUNT, never EXPAND"
        countResult.getOperatorType() == OlingoOperatorType.URL_COUNT
        countResult.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.FILTER,
                OlingoOperatorType.COUNT
        ]
        countResult.getStageObjects().size() == 2
        ((Document) countResult.getStageObjects()[0]).containsKey('$match')
        countResult.getStageObjects()[1] == new Document('$count', 'count')

        and: "LIST_COUNT mode puts FILTER before \$facet and EXPAND inside list branch between TOP and SELECT"
        listCountResult.getOperatorType() == OlingoOperatorType.URL_LIST_COUNT
        listCountResult.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.FILTER,
                OlingoOperatorType.URL_LIST_COUNT
        ]
        listCountResult.getFacetOperatorResults().get(UrlResult.FACET_COUNT_KEY).collect { it.getOperatorType() } == [
                OlingoOperatorType.COUNT
        ]
        listCountResult.getFacetOperatorResults().get(UrlResult.FACET_LIST_KEY).collect { it.getOperatorType() } == [
                OlingoOperatorType.ORDERBY,
                OlingoOperatorType.SKIP,
                OlingoOperatorType.TOP,
                OlingoOperatorType.EXPAND,
                OlingoOperatorType.SELECT
        ]
        def facetDoc = ((Document) listCountResult.getStageObjects().last()).get('$facet', Document.class)
        def listStages = facetDoc.get(UrlResult.FACET_LIST_KEY) as List<Document>
        listStages.any { it.containsKey('$lookup') }
        listStages.last().containsKey('$project')
    }

    def "should preserve multiple expanded properties and custom select additionalFields in \$project"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", "\$expand=category,children&\$select=index", null, null)
        def selectContext = DefaultOdataSelectToMongoProjectParserContext.builder()
                .withAdditionalFields(["_id"] as Set)
                .build()
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withSelectParserContext(selectContext)
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)

        then:
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.EXPAND,
                OlingoOperatorType.SELECT
        ]
        def projectDoc = ((Document) result.getStageObjects().last()).get('$project', Document.class)
        projectDoc.get("index") == 1
        projectDoc.get("_id") == 1
        projectDoc.get("category") == 1
        projectDoc.get("children") == 1
    }

    def "should not convert \$select=* into inclusion projection when combined with multiple \$expand properties"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", "\$expand=category,children&\$select=*", null, null)
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, UrlParserMode.LIST)

        then:
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.EXPAND,
                OlingoOperatorType.SELECT
        ]
        result.getStageObjects().last() == new Document('$project', new Document('_id', 0))
    }

    def "should not unset auto-looked-up filter navigation property when also requested via \$expand"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_url_auto_nav_lookups.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("mainItems", "\$filter=filterRef/status eq 'ACTIVE'&\$expand=filterRef", null, null)
        def navLookupContext = DefaultNavigationPropertyLookupContext.builder()
                .withRootEdmEntityTypeName("MyService.MainItem")
                .build()
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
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
        // Auto lookup ran before $filter, $expand ran for filterRef, and NO $unset was emitted for filterRef
        def stages = result.getStageObjects() as List<Document>
        stages.any { it.containsKey('$lookup') }
        stages.any { it.containsKey('$match') }
        !stages.any { it.containsKey('$unset') }
    }

    def "should not emit duplicate \$lookup when select auto-lookup is enabled for a property already expanded via \$expand"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_url_auto_nav_lookups.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("mainItems", "\$expand=selectRef&\$select=title,selectRef", null, null)
        def navLookupContext = DefaultNavigationPropertyLookupContext.builder()
                .withRootEdmEntityTypeName("MyService.MainItem")
                .build()
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withNavigationPropertyLookupContext(navLookupContext)
                .withAutoNavigationLookupsStageBuilderConfig(
                        DefaultAutoNavigationLookupsStageBuilderConfig.builder()
                                .withSelect(true)
                                .build())
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)

        then:
        def lookupStages = (result.getStageObjects() as List<Document>).findAll { it.containsKey('$lookup') }
        lookupStages.size() == 1
        lookupStages[0].get('$lookup', Document.class).getString("as") == "selectRef"
        !(result.getStageObjects() as List<Document>).any { it.containsKey('$unset') }
    }

    @Unroll
    def "should parse \$apply=expand(...) matching ODataApplyToMongoAggregationPipelineParser across LIST, COUNT, and LIST_COUNT: #applyExpandQuery"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", applyExpandQuery, null, null)
        def expectedApplyResult = new ODataApplyToMongoAggregationPipelineParser()
                .parse(uriInfo.getApplyOption(), DefaultEdmMongoContextFacade.builder().build())
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST, UrlParserMode.COUNT, UrlParserMode.LIST_COUNT)
                .build()
        def tested = new UrlParser()

        when:
        def results = tested.parse(uriInfo, context)
        def listResult = results[0]
        def countResult = results[1]
        def listCountResult = results[2]

        then: "LIST mode matches ODataApplyToMongoAggregationPipelineParser stages"
        listResult.getOperatorType() == OlingoOperatorType.URL_LIST
        listResult.getStageObjects() == expectedApplyResult.getStageObjects()
        listResult.getNestedOperatorResults().collect { it.getOperatorType() } == [OlingoOperatorType.APPLY]
        listResult.getFacetOperatorResults().isEmpty()

        and: "COUNT mode executes \$apply=expand(...) in pre-count pipeline before \$count"
        countResult.getOperatorType() == OlingoOperatorType.URL_COUNT
        countResult.getStageObjects() == expectedApplyResult.getStageObjects() + [new Document('$count', 'count')]
        countResult.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.APPLY,
                OlingoOperatorType.COUNT
        ]

        and: "LIST_COUNT mode executes \$apply=expand(...) in pre-facet pipeline before \$facet"
        listCountResult.getOperatorType() == OlingoOperatorType.URL_LIST_COUNT
        listCountResult.getStageObjects().subList(0, expectedApplyResult.getStageObjects().size()) == expectedApplyResult.getStageObjects()
        ((Document) listCountResult.getStageObjects().last()).containsKey('$facet')
        listCountResult.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.APPLY,
                OlingoOperatorType.URL_LIST_COUNT
        ]

        where:
        applyExpandQuery << [
                "\$apply=expand(parent)",
                "\$apply=expand(treeType2s)",
                "\$apply=expand(treeType2s,filter(index gt 5))",
                "\$apply=expand(children,expand(treeType2s))"
        ]
    }
}
