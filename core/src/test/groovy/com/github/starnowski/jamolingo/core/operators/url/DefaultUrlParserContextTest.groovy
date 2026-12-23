package com.github.starnowski.jamolingo.core.operators.url

import com.github.starnowski.jamolingo.core.api.EdmMongoContextFacade
import com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnricher
import com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnricherPosition
import com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnrichers
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType
import com.github.starnowski.jamolingo.core.operators.apply.ApplySearchToMongoPipelineParser
import com.github.starnowski.jamolingo.core.operators.expand.ExpandParserContext
import com.github.starnowski.jamolingo.core.operators.filter.MongoFilterVisitorCommonContext
import com.github.starnowski.jamolingo.core.operators.orderby.OdataOrderByToMongoSortParserContext
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchLookupParser
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchOptions
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoTextSearchParser
import com.github.starnowski.jamolingo.core.operators.select.OdataSelectToMongoProjectParserContext
import com.github.starnowski.jamolingo.core.utils.NavigationPropertyLookupContext
import spock.lang.Specification

class DefaultUrlParserContextTest extends Specification {

    def "should default to LIST mode and count field name when built with defaults"() {
        when:
        def context = DefaultUrlParserContext.builder().build()

        then:
        context.getModes() == [UrlParserMode.LIST] as Set
        context.getCountFieldName() == UrlParserContext.DEFAULT_COUNT_FIELD_NAME
        context.getEdmMongoContextFacade() == null
        context.getFilterVisitorCommonContext() == null
        context.getOrderByParserContext() == null
        context.getSelectParserContext() == null
        context.getExpandParserContext() == null
        context.getSearchParser() == null
        context.getLookupSearchParser() == null
        context.getSearchOptions() == null
        context.getApplySearchToMongoPipelineParser() == null
        context.getNavigationPropertyLookupContext() == null
        context.getAutoNavigationLookupsStageBuilderConfig() != null
        context.getAutoNavigationLookupsStageBuilderConfig() == DefaultAutoNavigationLookupsStageBuilderConfig.builder().build()
        !context.getAutoNavigationLookupsStageBuilderConfig().isSelect()
        !context.getAutoNavigationLookupsStageBuilderConfig().isFilter()
        !context.getAutoNavigationLookupsStageBuilderConfig().isOrder()
        !context.getAutoNavigationLookupsStageBuilderConfig().isApply()
        context.getGlobalCustomAggregationPipelineEnrichers().isEmpty()
        context.getRootCustomAggregationPipelineEnrichers().isEmpty()
        context.getExpandCustomAggregationPipelineEnrichers().isEmpty()
        !context.isIncludeKeyPredicates()
    }

    def "should preserve mode order, support copy builder, enforce immutability, and verify equals, hashCode, and toString"() {
        given:
        def facade = Mock(EdmMongoContextFacade)
        def filterCtx = Mock(MongoFilterVisitorCommonContext)
        def orderByCtx = Mock(OdataOrderByToMongoSortParserContext)
        def selectCtx = Mock(OdataSelectToMongoProjectParserContext)
        def expandCtx = Mock(ExpandParserContext)
        def searchParser = Mock(ODataSearchToMongoTextSearchParser)
        def lookupSearchParser = new ODataSearchToMongoAtlasSearchLookupParser("items", searchParser)
        def searchOptions = Mock(ODataSearchToMongoAtlasSearchOptions)
        def applySearchParser = Mock(ApplySearchToMongoPipelineParser)
        def navLookupCtx = Mock(NavigationPropertyLookupContext)
        def autoNavConfig = DefaultAutoNavigationLookupsStageBuilderConfig.builder()
                .withSelect(true)
                .withFilter(true)
                .withOrder(false)
                .withApply(true)
                .build()

        when:
        def context1 = DefaultUrlParserContext.builder()
                .addMode(UrlParserMode.COUNT, UrlParserMode.LIST, UrlParserMode.LIST_COUNT)
                .withEdmMongoContextFacade(facade)
                .withCountFieldName("totalCount")
                .withFilterVisitorCommonContext(filterCtx)
                .withOrderByParserContext(orderByCtx)
                .withSelectParserContext(selectCtx)
                .withExpandParserContext(expandCtx)
                .withSearchParser(searchParser)
                .withLookupSearchParser(lookupSearchParser)
                .withSearchOptions(searchOptions)
                .withApplySearchToMongoPipelineParser(applySearchParser)
                .withNavigationPropertyLookupContext(navLookupCtx)
                .withAutoNavigationLookupsStageBuilderConfig(autoNavConfig)
                .build()

        def contextCopy = DefaultUrlParserContext.builder()
                .withDefaultUrlParserContext(context1)
                .build()

        def contextDifferentModes = DefaultUrlParserContext.builder()
                .withDefaultUrlParserContext(context1)
                .withModes([UrlParserMode.LIST])
                .build()

        def contextDifferentCountField = DefaultUrlParserContext.builder()
                .withDefaultUrlParserContext(context1)
                .withCountFieldName("otherCount")
                .build()

        def contextDifferentAutoNavConfig = DefaultUrlParserContext.builder()
                .withDefaultUrlParserContext(context1)
                .withAutoNavigationLookupsStageBuilderConfig(DefaultAutoNavigationLookupsStageBuilderConfig.builder().build())
                .build()

        then:
        new ArrayList<>(context1.getModes()) == [UrlParserMode.COUNT, UrlParserMode.LIST, UrlParserMode.LIST_COUNT]
        context1.getEdmMongoContextFacade() == facade
        context1.getCountFieldName() == "totalCount"
        context1.getFilterVisitorCommonContext() == filterCtx
        context1.getOrderByParserContext() == orderByCtx
        context1.getSelectParserContext() == selectCtx
        context1.getExpandParserContext() == expandCtx
        context1.getSearchParser() == searchParser
        context1.getLookupSearchParser() == lookupSearchParser
        context1.getSearchOptions() == searchOptions
        context1.getApplySearchToMongoPipelineParser() == applySearchParser
        context1.getNavigationPropertyLookupContext() == navLookupCtx
        context1.getAutoNavigationLookupsStageBuilderConfig() == autoNavConfig

        context1 == context1
        context1 == contextCopy
        context1.hashCode() == contextCopy.hashCode()
        context1 != contextDifferentModes
        context1 != contextDifferentCountField
        context1 != contextDifferentAutoNavConfig
        context1 != null

        context1.toString().contains("modes=")
        context1.toString().contains("countFieldName='totalCount'")
        context1.toString().contains("navigationPropertyLookupContext=")
        context1.toString().contains("autoNavigationLookupsStageBuilderConfig=")

        when:
        context1.getModes().add(UrlParserMode.LIST)

        then:
        thrown(UnsupportedOperationException)
    }

    def "should fallback to default modes, countFieldName, and autoNavigationLookupsStageBuilderConfig when null or empty values are supplied"() {
        when:
        def context = DefaultUrlParserContext.builder()
                .withModes([])
                .withCountFieldName("")
                .withAutoNavigationLookupsStageBuilderConfig(null)
                .build()
        def contextNull = new DefaultUrlParserContext(null, null, null, null, null, null, null, null, null, null, null, null)
        def contextNull13 = new DefaultUrlParserContext(null, null, null, null, null, null, null, null, null, null, null, null, null)

        then:
        context.getModes() == [UrlParserMode.LIST] as Set
        context.getCountFieldName() == "count"
        context.getAutoNavigationLookupsStageBuilderConfig() == DefaultAutoNavigationLookupsStageBuilderConfig.builder().build()
        contextNull.getModes() == [UrlParserMode.LIST] as Set
        contextNull.getCountFieldName() == "count"
        contextNull.getAutoNavigationLookupsStageBuilderConfig() == DefaultAutoNavigationLookupsStageBuilderConfig.builder().build()
        contextNull13.getAutoNavigationLookupsStageBuilderConfig() == DefaultAutoNavigationLookupsStageBuilderConfig.builder().build()
    }

    def "should throw IllegalArgumentException when null mode is provided"() {
        when:
        DefaultUrlParserContext.builder().addMode(UrlParserMode.LIST, null)

        then:
        thrown(IllegalArgumentException)

        when:
        DefaultUrlParserContext.builder().withModes([UrlParserMode.LIST, null])

        then:
        thrown(IllegalArgumentException)

        when:
        new DefaultUrlParserContext([null], null, null, null, null, null, null, null, null, null, null, null)

        then:
        thrown(IllegalArgumentException)
    }

    def "should support all Global, Root, and Expand enricher builder methods, copy builder, immutability, equals, hashCode, and toString"() {
        given:
        CustomAggregationPipelineEnricher gBefore = { uri, ctx -> null }
        CustomAggregationPipelineEnricher gAfter1 = { uri, ctx -> null }
        CustomAggregationPipelineEnricher gAfter2 = { uri, ctx -> null }
        CustomAggregationPipelineEnricher gPosBefore = { uri, ctx -> null }
        CustomAggregationPipelineEnricher rBefore = { uri, ctx -> null }
        CustomAggregationPipelineEnricher rAfter1 = { uri, ctx -> null }
        CustomAggregationPipelineEnricher rAfter2 = { uri, ctx -> null }
        CustomAggregationPipelineEnricher rPosBefore = { uri, ctx -> null }
        CustomAggregationPipelineEnricher eBefore = { uri, ctx -> null }
        CustomAggregationPipelineEnricher eAfter1 = { uri, ctx -> null }
        CustomAggregationPipelineEnricher eAfter2 = { uri, ctx -> null }
        CustomAggregationPipelineEnricher ePosBefore = { uri, ctx -> null }

        when:
        def context1 = DefaultUrlParserContext.builder()
                .addGlobalCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER, gBefore)
                .addGlobalCustomAggregationPipelineEnricher(OlingoOperatorType.FILTER, gAfter1)
                .addGlobalCustomAggregationPipelineEnricherAfter(OlingoOperatorType.FILTER, gAfter2)
                .addGlobalCustomAggregationPipelineEnricher(OlingoOperatorType.ORDERBY, CustomAggregationPipelineEnricherPosition.BEFORE, gPosBefore)
                .addRootCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER, rBefore)
                .addRootCustomAggregationPipelineEnricher(OlingoOperatorType.FILTER, rAfter1)
                .addRootCustomAggregationPipelineEnricherAfter(OlingoOperatorType.FILTER, rAfter2)
                .addRootCustomAggregationPipelineEnricher(OlingoOperatorType.SELECT, CustomAggregationPipelineEnricherPosition.BEFORE, rPosBefore)
                .addExpandCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER, eBefore)
                .addExpandCustomAggregationPipelineEnricher(OlingoOperatorType.FILTER, eAfter1)
                .addExpandCustomAggregationPipelineEnricherAfter(OlingoOperatorType.FILTER, eAfter2)
                .addExpandCustomAggregationPipelineEnricher(OlingoOperatorType.TOP, CustomAggregationPipelineEnricherPosition.BEFORE, ePosBefore)
                .build()

        def contextCopy = DefaultUrlParserContext.builder()
                .withDefaultUrlParserContext(context1)
                .build()

        def contextMutatedCopy = DefaultUrlParserContext.builder()
                .withDefaultUrlParserContext(context1)
                .addRootCustomAggregationPipelineEnricherAfter(OlingoOperatorType.SKIP, gAfter1)
                .build()

        def contextDifferentGlobal = DefaultUrlParserContext.builder()
                .withDefaultUrlParserContext(context1)
                .withGlobalCustomAggregationPipelineEnrichers(null)
                .build()

        def contextDifferentRoot = DefaultUrlParserContext.builder()
                .withDefaultUrlParserContext(context1)
                .withRootCustomAggregationPipelineEnrichers([:])
                .build()

        def contextDifferentExpand = DefaultUrlParserContext.builder()
                .withDefaultUrlParserContext(context1)
                .withExpandCustomAggregationPipelineEnrichers([:])
                .build()

        then:
        context1.getGlobalCustomAggregationPipelineEnrichers().get(OlingoOperatorType.FILTER).getBefore() == [gBefore]
        context1.getGlobalCustomAggregationPipelineEnrichers().get(OlingoOperatorType.FILTER).getAfter() == [gAfter1, gAfter2]
        context1.getGlobalCustomAggregationPipelineEnrichers().get(OlingoOperatorType.ORDERBY).getBefore() == [gPosBefore]

        context1.getRootCustomAggregationPipelineEnrichers().get(OlingoOperatorType.FILTER).getBefore() == [rBefore]
        context1.getRootCustomAggregationPipelineEnrichers().get(OlingoOperatorType.FILTER).getAfter() == [rAfter1, rAfter2]
        context1.getRootCustomAggregationPipelineEnrichers().get(OlingoOperatorType.SELECT).getBefore() == [rPosBefore]

        context1.getExpandCustomAggregationPipelineEnrichers().get(OlingoOperatorType.FILTER).getBefore() == [eBefore]
        context1.getExpandCustomAggregationPipelineEnrichers().get(OlingoOperatorType.FILTER).getAfter() == [eAfter1, eAfter2]
        context1.getExpandCustomAggregationPipelineEnrichers().get(OlingoOperatorType.TOP).getBefore() == [ePosBefore]

        // Mutating copy builder does not affect original context
        !context1.getRootCustomAggregationPipelineEnrichers().containsKey(OlingoOperatorType.SKIP)
        contextMutatedCopy.getRootCustomAggregationPipelineEnrichers().containsKey(OlingoOperatorType.SKIP)

        context1 == contextCopy
        context1.hashCode() == contextCopy.hashCode()
        context1 != contextMutatedCopy
        context1 != contextDifferentGlobal
        context1 != contextDifferentRoot
        context1 != contextDifferentExpand

        context1.toString().contains("globalCustomAggregationPipelineEnrichers=")
        context1.toString().contains("rootCustomAggregationPipelineEnrichers=")
        context1.toString().contains("expandCustomAggregationPipelineEnrichers=")

        when:
        context1.getGlobalCustomAggregationPipelineEnrichers().put(OlingoOperatorType.APPLY, CustomAggregationPipelineEnrichers.EMPTY)
        then:
        thrown(UnsupportedOperationException)

        when:
        context1.getRootCustomAggregationPipelineEnrichers().put(OlingoOperatorType.APPLY, CustomAggregationPipelineEnrichers.EMPTY)
        then:
        thrown(UnsupportedOperationException)

        when:
        context1.getExpandCustomAggregationPipelineEnrichers().put(OlingoOperatorType.APPLY, CustomAggregationPipelineEnrichers.EMPTY)
        then:
        thrown(UnsupportedOperationException)
    }

    def "should throw IllegalArgumentException for null enricher arguments in DefaultUrlParserContext builder"() {
        given:
        CustomAggregationPipelineEnricher enricher = { uri, ctx -> null }

        when:
        DefaultUrlParserContext.builder().addGlobalCustomAggregationPipelineEnricher(null, enricher)
        then:
        thrown(IllegalArgumentException)

        when:
        DefaultUrlParserContext.builder().addGlobalCustomAggregationPipelineEnricher(OlingoOperatorType.FILTER, null, enricher)
        then:
        thrown(IllegalArgumentException)

        when:
        DefaultUrlParserContext.builder().addGlobalCustomAggregationPipelineEnricher(OlingoOperatorType.FILTER, CustomAggregationPipelineEnricherPosition.BEFORE, null)
        then:
        thrown(IllegalArgumentException)

        when:
        DefaultUrlParserContext.builder().addRootCustomAggregationPipelineEnricherBefore(null, enricher)
        then:
        thrown(IllegalArgumentException)

        when:
        DefaultUrlParserContext.builder().addRootCustomAggregationPipelineEnricherAfter(OlingoOperatorType.FILTER, null)
        then:
        thrown(IllegalArgumentException)

        when:
        DefaultUrlParserContext.builder().addExpandCustomAggregationPipelineEnricherBefore(null, enricher)
        then:
        thrown(IllegalArgumentException)

        when:
        DefaultUrlParserContext.builder().addExpandCustomAggregationPipelineEnricherAfter(OlingoOperatorType.FILTER, null)
        then:
        thrown(IllegalArgumentException)

        when:
        DefaultUrlParserContext.builder().withGlobalCustomAggregationPipelineEnrichers([(null): CustomAggregationPipelineEnrichers.EMPTY])
        then:
        thrown(IllegalArgumentException)

        when:
        DefaultUrlParserContext.builder().withRootCustomAggregationPipelineEnrichers([(null): CustomAggregationPipelineEnrichers.EMPTY])
        then:
        thrown(IllegalArgumentException)

        when:
        DefaultUrlParserContext.builder().withExpandCustomAggregationPipelineEnrichers([(null): CustomAggregationPipelineEnrichers.EMPTY])
        then:
        thrown(IllegalArgumentException)
    }

    def "should support includeKeyPredicates flag in builder, copy builder, equals, hashCode, and toString"() {
        when:
        def enabled = DefaultUrlParserContext.builder()
                .withIncludeKeyPredicates(true)
                .build()
        def copied = DefaultUrlParserContext.builder()
                .withDefaultUrlParserContext(enabled)
                .build()
        def disabled = DefaultUrlParserContext.builder()
                .withDefaultUrlParserContext(enabled)
                .withIncludeKeyPredicates(false)
                .build()

        then:
        enabled.isIncludeKeyPredicates()
        copied.isIncludeKeyPredicates()
        !disabled.isIncludeKeyPredicates()
        enabled == copied
        enabled.hashCode() == copied.hashCode()
        enabled != disabled
        enabled.toString().contains("includeKeyPredicates=true")
        disabled.toString().contains("includeKeyPredicates=false")
    }
}
