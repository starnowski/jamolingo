package com.github.starnowski.jamolingo.core.operators.url

import com.github.starnowski.jamolingo.core.api.EdmMongoContextFacade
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
}
