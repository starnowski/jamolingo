package com.github.starnowski.jamolingo.core.operators.url

import com.github.starnowski.jamolingo.common.beans.KeyValue
import com.github.starnowski.jamolingo.core.AbstractSpecification
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType
import com.github.starnowski.jamolingo.core.operators.expand.ODataExpandToMongoAggregationPipelineParser
import com.github.starnowski.jamolingo.core.utils.DefaultNavigationPropertyLookupContext
import com.github.starnowski.jamolingo.core.utils.NavigationPropertyLookupContext
import org.apache.olingo.commons.api.edm.Edm
import org.apache.olingo.server.api.OData
import org.apache.olingo.server.api.uri.UriInfo
import org.apache.olingo.server.core.uri.parser.Parser
import org.bson.Document
import org.bson.conversions.Bson

class UrlParserAutoNavigationLookupsTest extends AbstractSpecification {

    private static final String COMBINED_QUERY =
            "\$apply=filter(applyRef/region eq 'EU')&\$filter=filterRef/status eq 'ACTIVE'&\$orderby=orderRef/priority desc&\$select=title,selectRef"

    private static NavigationPropertyLookupContext createFiveCollectionLookupContext() {
        return DefaultNavigationPropertyLookupContext.builder()
                .withRootEdmEntityTypeName("MyService.MainItem")
                .withEdmTablesToMongoDBCollections([
                        (new KeyValue<>("MyService", "MainItem")) : "mainItems",
                        (new KeyValue<>("MyService", "SelectRef")): "selectRefs",
                        (new KeyValue<>("MyService", "FilterRef")): "filterRefs",
                        (new KeyValue<>("MyService", "OrderRef")) : "orderRefs",
                        (new KeyValue<>("MyService", "ApplyRef")) : "applyRefs"
                ])
                .build()
    }

    private static Document expectedLookupStage(String fromCollection, String asField) {
        return new Document('$lookup', new Document()
                .append('from', fromCollection)
                .append('localField', '_id')
                .append('foreignField', 'mainItemId')
                .append('as', asField))
    }

    private static Document expectedUnwindStage(String field) {
        return new Document('$unwind', new Document()
                .append('path', '$' + field)
                .append('preserveNullAndEmptyArrays', true))
    }

    private static List<String> stageOperators(List<Bson> stages) {
        return stages.collect { ((Document) it).keySet().iterator().next() }
    }

    def "should not generate any automatic navigation lookups or unsets by default across all 5 collections"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_url_auto_nav_lookups.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("mainItems", COMBINED_QUERY, null, null)
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withNavigationPropertyLookupContext(createFiveCollectionLookupContext())
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)

        then:
        result.getOperatorType() == OlingoOperatorType.URL_LIST
        stageOperators(result.getStageObjects()) == ['$match', '$match', '$sort', '$project']
    }

    def "should generate navigation lookup and unset only for \$apply when only apply flag is enabled"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_url_auto_nav_lookups.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("mainItems", COMBINED_QUERY, null, null)
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withNavigationPropertyLookupContext(createFiveCollectionLookupContext())
                .withAutoNavigationLookupsStageBuilderConfig(
                        DefaultAutoNavigationLookupsStageBuilderConfig.builder()
                                .withApply(true)
                                .build())
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)
        def stages = result.getStageObjects()

        then:
        stageOperators(stages) == ['$lookup', '$unwind', '$match', '$match', '$sort', '$unset', '$project']
        stages[0] == expectedLookupStage("applyRefs", "applyRef")
        stages[1] == expectedUnwindStage("applyRef")
        stages[5] == new Document('$unset', ['applyRef'])
    }

    def "should generate navigation lookup and unset only for \$filter when only filter flag is enabled"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_url_auto_nav_lookups.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("mainItems", COMBINED_QUERY, null, null)
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withNavigationPropertyLookupContext(createFiveCollectionLookupContext())
                .withAutoNavigationLookupsStageBuilderConfig(
                        DefaultAutoNavigationLookupsStageBuilderConfig.builder()
                                .withFilter(true)
                                .build())
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)
        def stages = result.getStageObjects()

        then:
        stageOperators(stages) == ['$match', '$lookup', '$unwind', '$match', '$sort', '$unset', '$project']
        stages[1] == expectedLookupStage("filterRefs", "filterRef")
        stages[2] == expectedUnwindStage("filterRef")
        stages[5] == new Document('$unset', ['filterRef'])
    }

    def "should generate navigation lookup and unset only for \$orderby when only order flag is enabled"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_url_auto_nav_lookups.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("mainItems", COMBINED_QUERY, null, null)
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withNavigationPropertyLookupContext(createFiveCollectionLookupContext())
                .withAutoNavigationLookupsStageBuilderConfig(
                        DefaultAutoNavigationLookupsStageBuilderConfig.builder()
                                .withOrder(true)
                                .build())
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)
        def stages = result.getStageObjects()

        then:
        stageOperators(stages) == ['$match', '$match', '$lookup', '$unwind', '$sort', '$unset', '$project']
        stages[2] == expectedLookupStage("orderRefs", "orderRef")
        stages[3] == expectedUnwindStage("orderRef")
        stages[5] == new Document('$unset', ['orderRef'])
    }

    def "should generate navigation lookup only for \$select without unset when only select flag is enabled"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_url_auto_nav_lookups.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("mainItems", COMBINED_QUERY, null, null)
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withNavigationPropertyLookupContext(createFiveCollectionLookupContext())
                .withAutoNavigationLookupsStageBuilderConfig(
                        DefaultAutoNavigationLookupsStageBuilderConfig.builder()
                                .withSelect(true)
                                .build())
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)
        def stages = result.getStageObjects()

        then:
        stageOperators(stages) == ['$match', '$match', '$sort', '$lookup', '$unwind', '$project']
        stages[3] == expectedLookupStage("selectRefs", "selectRef")
        stages[4] == expectedUnwindStage("selectRef")
    }

    def "should support partial combinations of enabled flags (apply+order and filter+select)"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_url_auto_nav_lookups.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("mainItems", COMBINED_QUERY, null, null)
        def applyAndOrderContext = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withNavigationPropertyLookupContext(createFiveCollectionLookupContext())
                .withAutoNavigationLookupsStageBuilderConfig(
                        DefaultAutoNavigationLookupsStageBuilderConfig.builder()
                                .withApply(true)
                                .withOrder(true)
                                .build())
                .build()
        def filterAndSelectContext = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withNavigationPropertyLookupContext(createFiveCollectionLookupContext())
                .withAutoNavigationLookupsStageBuilderConfig(
                        DefaultAutoNavigationLookupsStageBuilderConfig.builder()
                                .withFilter(true)
                                .withSelect(true)
                                .build())
                .build()
        def tested = new UrlParser()

        when:
        def applyOrderStages = tested.parse(uriInfo, applyAndOrderContext).get(0).getStageObjects()
        def filterSelectStages = tested.parse(uriInfo, filterAndSelectContext).get(0).getStageObjects()

        then:
        stageOperators(applyOrderStages) == [
                '$lookup', '$unwind', '$match',
                '$match',
                '$lookup', '$unwind', '$sort',
                '$unset', '$project'
        ]
        applyOrderStages[0] == expectedLookupStage("applyRefs", "applyRef")
        applyOrderStages[4] == expectedLookupStage("orderRefs", "orderRef")
        applyOrderStages[7] == new Document('$unset', ['applyRef', 'orderRef'])

        stageOperators(filterSelectStages) == [
                '$match',
                '$lookup', '$unwind', '$match',
                '$sort',
                '$lookup', '$unwind',
                '$unset', '$project'
        ]
        filterSelectStages[1] == expectedLookupStage("filterRefs", "filterRef")
        filterSelectStages[5] == expectedLookupStage("selectRefs", "selectRef")
        filterSelectStages[7] == new Document('$unset', ['filterRef'])
    }

    def "should generate navigation lookups for all four collections and unset temporary ones when all flags are enabled"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_url_auto_nav_lookups.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("mainItems", COMBINED_QUERY, null, null)
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withNavigationPropertyLookupContext(createFiveCollectionLookupContext())
                .withAutoNavigationLookupsStageBuilderConfig(
                        DefaultAutoNavigationLookupsStageBuilderConfig.builder()
                                .withApply(true)
                                .withFilter(true)
                                .withOrder(true)
                                .withSelect(true)
                                .build())
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)
        def stages = result.getStageObjects()

        then:
        stageOperators(stages) == [
                '$lookup', '$unwind', '$match',
                '$lookup', '$unwind', '$match',
                '$lookup', '$unwind', '$sort',
                '$lookup', '$unwind',
                '$unset',
                '$project'
        ]
        stages[0] == expectedLookupStage("applyRefs", "applyRef")
        stages[1] == expectedUnwindStage("applyRef")
        stages[3] == expectedLookupStage("filterRefs", "filterRef")
        stages[4] == expectedUnwindStage("filterRef")
        stages[6] == expectedLookupStage("orderRefs", "orderRef")
        stages[7] == expectedUnwindStage("orderRef")
        stages[9] == expectedLookupStage("selectRefs", "selectRef")
        stages[10] == expectedUnwindStage("selectRef")
        stages[11] == new Document('$unset', ['applyRef', 'filterRef', 'orderRef'])
    }

    def "should deduplicate lookups for a shared navigation property and respect per-operator flags"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_url_auto_nav_lookups.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("mainItems", "\$filter=filterRef/status eq 'ACTIVE'&\$orderby=filterRef/status asc", null, null)
        def bothEnabledContext = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withNavigationPropertyLookupContext(createFiveCollectionLookupContext())
                .withAutoNavigationLookupsStageBuilderConfig(
                        DefaultAutoNavigationLookupsStageBuilderConfig.builder()
                                .withFilter(true)
                                .withOrder(true)
                                .build())
                .build()
        def onlyOrderEnabledContext = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withNavigationPropertyLookupContext(createFiveCollectionLookupContext())
                .withAutoNavigationLookupsStageBuilderConfig(
                        DefaultAutoNavigationLookupsStageBuilderConfig.builder()
                                .withFilter(false)
                                .withOrder(true)
                                .build())
                .build()
        def tested = new UrlParser()

        when:
        def bothStages = tested.parse(uriInfo, bothEnabledContext).get(0).getStageObjects()
        def orderOnlyStages = tested.parse(uriInfo, onlyOrderEnabledContext).get(0).getStageObjects()

        then:
        // Both enabled: single $lookup before $match, no duplicate before $sort
        stageOperators(bothStages) == ['$lookup', '$unwind', '$match', '$sort', '$unset']
        bothStages[0] == expectedLookupStage("filterRefs", "filterRef")
        bothStages[4] == new Document('$unset', ['filterRef'])

        // Only order enabled: $match runs without lookup, then $lookup runs right before $sort
        stageOperators(orderOnlyStages) == ['$match', '$lookup', '$unwind', '$sort', '$unset']
        orderOnlyStages[1] == expectedLookupStage("filterRefs", "filterRef")
        orderOnlyStages[4] == new Document('$unset', ['filterRef'])
    }

    def "should not emit duplicate \$lookup for \$select when the same navigation property is already expanded"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_url_auto_nav_lookups.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("mainItems", "\$expand=selectRef&\$select=title,selectRef", null, null)
        def expandContext = ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .withEdmTablesToMongoDBCollections([
                        (new KeyValue<>("MyService", "SelectRef")): "selectRefs"
                ])
                .build()
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withExpandParserContext(expandContext)
                .withNavigationPropertyLookupContext(createFiveCollectionLookupContext())
                .withAutoNavigationLookupsStageBuilderConfig(
                        DefaultAutoNavigationLookupsStageBuilderConfig.builder()
                                .withSelect(true)
                                .build())
                .build()
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, context).get(0)
        def stages = result.getStageObjects()

        then:
        // Only the $expand $lookup/$unwind should be present, followed by $project (no duplicate $lookup)
        stages.count { ((Document) it).containsKey('$lookup') } == 1
        stageOperators(stages).last() == '$project'
    }

    def "should respect auto navigation lookup config in COUNT and LIST_COUNT modes"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_url_auto_nav_lookups.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("mainItems", COMBINED_QUERY, null, null)
        def defaultContext = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.COUNT, UrlParserMode.LIST_COUNT)
                .withNavigationPropertyLookupContext(createFiveCollectionLookupContext())
                .build()
        def allEnabledContext = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.COUNT, UrlParserMode.LIST_COUNT)
                .withNavigationPropertyLookupContext(createFiveCollectionLookupContext())
                .withAutoNavigationLookupsStageBuilderConfig(
                        DefaultAutoNavigationLookupsStageBuilderConfig.builder()
                                .withApply(true)
                                .withFilter(true)
                                .withOrder(true)
                                .withSelect(true)
                                .build())
                .build()
        def tested = new UrlParser()

        when:
        def defaultResults = tested.parse(uriInfo, defaultContext)
        def enabledResults = tested.parse(uriInfo, allEnabledContext)

        then:
        // Default COUNT: only $apply $match, $filter $match, $count
        stageOperators(defaultResults[0].getStageObjects()) == ['$match', '$match', '$count']

        // Default LIST_COUNT: pre-facet has no lookups, facet list branch has only $sort and $project
        stageOperators(defaultResults[1].getStageObjects()) == ['$match', '$match', '$facet']
        def defaultFacet = ((Document) defaultResults[1].getStageObjects()[2]).get('$facet', Document.class)
        stageOperators(defaultFacet.getList(UrlResult.FACET_COUNT_KEY, Bson.class)) == ['$count']
        stageOperators(defaultFacet.getList(UrlResult.FACET_LIST_KEY, Bson.class)) == ['$sort', '$project']

        // Enabled COUNT: pre-count lookups for applyRefs and filterRefs, followed by $count (no order/select/unset)
        def enabledCountStages = enabledResults[0].getStageObjects()
        stageOperators(enabledCountStages) == [
                '$lookup', '$unwind', '$match',
                '$lookup', '$unwind', '$match',
                '$count'
        ]
        enabledCountStages[0] == expectedLookupStage("applyRefs", "applyRef")
        enabledCountStages[3] == expectedLookupStage("filterRefs", "filterRef")

        // Enabled LIST_COUNT: pre-facet has applyRefs + filterRefs lookups; list branch has orderRefs + selectRefs lookups + $unset
        def enabledFacetStages = enabledResults[1].getStageObjects()
        stageOperators(enabledFacetStages) == [
                '$lookup', '$unwind', '$match',
                '$lookup', '$unwind', '$match',
                '$facet'
        ]
        def enabledFacet = ((Document) enabledFacetStages[6]).get('$facet', Document.class)
        stageOperators(enabledFacet.getList(UrlResult.FACET_COUNT_KEY, Bson.class)) == ['$count']
        def enabledListBranch = enabledFacet.getList(UrlResult.FACET_LIST_KEY, Bson.class)
        stageOperators(enabledListBranch) == [
                '$lookup', '$unwind', '$sort',
                '$lookup', '$unwind',
                '$unset',
                '$project'
        ]
        enabledListBranch[0] == expectedLookupStage("orderRefs", "orderRef")
        enabledListBranch[3] == expectedLookupStage("selectRefs", "selectRef")
        enabledListBranch[5] == new Document('$unset', ['applyRef', 'filterRef', 'orderRef'])
    }

    def "should fallback to default NavigationPropertyLookupContext when auto lookup flag is enabled without explicit lookup context"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_url_auto_nav_lookups.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("mainItems", "\$filter=filterRef/status eq 'ACTIVE'", null, null)
        def context = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.LIST)
                .withAutoNavigationLookupsStageBuilderConfig(
                        DefaultAutoNavigationLookupsStageBuilderConfig.builder()
                                .withFilter(true)
                                .build())
                .build()
        def tested = new UrlParser()

        when:
        def stages = tested.parse(uriInfo, context).get(0).getStageObjects()

        then:
        stageOperators(stages) == ['$lookup', '$unwind', '$match', '$unset']
        stages[0] == expectedLookupStage("MyService.FilterRef", "filterRef")
        stages[1] == expectedUnwindStage("filterRef")
        stages[3] == new Document('$unset', ['filterRef'])
    }

    def "should treat null AutoNavigationLookupsStageBuilderConfig from custom UrlParserContext as all flags false"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_url_auto_nav_lookups.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("mainItems", COMBINED_QUERY, null, null)
        def customContext = new UrlParserContext() {
            @Override
            NavigationPropertyLookupContext getNavigationPropertyLookupContext() {
                return createFiveCollectionLookupContext()
            }

            @Override
            AutoNavigationLookupsStageBuilderConfig getAutoNavigationLookupsStageBuilderConfig() {
                return null
            }
        }
        def tested = new UrlParser()

        when:
        def result = tested.parse(uriInfo, customContext).get(0)

        then:
        stageOperators(result.getStageObjects()) == ['$match', '$match', '$sort', '$project']
    }
}
