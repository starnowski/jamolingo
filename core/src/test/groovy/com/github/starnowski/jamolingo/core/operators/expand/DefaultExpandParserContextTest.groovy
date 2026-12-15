package com.github.starnowski.jamolingo.core.operators.expand

import com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnricher
import com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnricherPosition
import com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnrichers
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType
import spock.lang.Specification

class DefaultExpandParserContextTest extends Specification {

    def "should default enricher maps to empty"() {
        when:
        def context = ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder().build()

        then:
        context.getGlobalCustomAggregationPipelineEnrichers().isEmpty()
        context.getExpandCustomAggregationPipelineEnrichers().isEmpty()
    }

    def "should support Global and Expand enricher builder methods, copy builder, immutability, equals, hashCode, and toString"() {
        given:
        CustomAggregationPipelineEnricher gBefore = { uri, ctx -> null }
        CustomAggregationPipelineEnricher gAfter1 = { uri, ctx -> null }
        CustomAggregationPipelineEnricher gAfter2 = { uri, ctx -> null }
        CustomAggregationPipelineEnricher gPosBefore = { uri, ctx -> null }
        CustomAggregationPipelineEnricher eBefore = { uri, ctx -> null }
        CustomAggregationPipelineEnricher eAfter1 = { uri, ctx -> null }
        CustomAggregationPipelineEnricher eAfter2 = { uri, ctx -> null }
        CustomAggregationPipelineEnricher ePosBefore = { uri, ctx -> null }

        when:
        def context1 = ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .withUseLookupForLevelGreaterThanOne(true)
                .addGlobalCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER, gBefore)
                .addGlobalCustomAggregationPipelineEnricher(OlingoOperatorType.FILTER, gAfter1)
                .addGlobalCustomAggregationPipelineEnricherAfter(OlingoOperatorType.FILTER, gAfter2)
                .addGlobalCustomAggregationPipelineEnricher(OlingoOperatorType.ORDERBY, CustomAggregationPipelineEnricherPosition.BEFORE, gPosBefore)
                .addExpandCustomAggregationPipelineEnricherBefore(OlingoOperatorType.FILTER, eBefore)
                .addExpandCustomAggregationPipelineEnricher(OlingoOperatorType.FILTER, eAfter1)
                .addExpandCustomAggregationPipelineEnricherAfter(OlingoOperatorType.FILTER, eAfter2)
                .addExpandCustomAggregationPipelineEnricher(OlingoOperatorType.SELECT, CustomAggregationPipelineEnricherPosition.BEFORE, ePosBefore)
                .build()

        def contextCopy = ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .withDefaultExpandParserContext(context1)
                .build()

        def contextMutatedCopy = ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .withDefaultExpandParserContext(context1)
                .addExpandCustomAggregationPipelineEnricherAfter(OlingoOperatorType.TOP, eAfter1)
                .build()

        def contextDifferentGlobal = ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .withDefaultExpandParserContext(context1)
                .withGlobalCustomAggregationPipelineEnrichers(null)
                .build()

        def contextDifferentExpand = ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .withDefaultExpandParserContext(context1)
                .withExpandCustomAggregationPipelineEnrichers([:])
                .build()

        then:
        context1.getGlobalCustomAggregationPipelineEnrichers().get(OlingoOperatorType.FILTER).getBefore() == [gBefore]
        context1.getGlobalCustomAggregationPipelineEnrichers().get(OlingoOperatorType.FILTER).getAfter() == [gAfter1, gAfter2]
        context1.getGlobalCustomAggregationPipelineEnrichers().get(OlingoOperatorType.ORDERBY).getBefore() == [gPosBefore]

        context1.getExpandCustomAggregationPipelineEnrichers().get(OlingoOperatorType.FILTER).getBefore() == [eBefore]
        context1.getExpandCustomAggregationPipelineEnrichers().get(OlingoOperatorType.FILTER).getAfter() == [eAfter1, eAfter2]
        context1.getExpandCustomAggregationPipelineEnrichers().get(OlingoOperatorType.SELECT).getBefore() == [ePosBefore]

        !context1.getExpandCustomAggregationPipelineEnrichers().containsKey(OlingoOperatorType.TOP)
        contextMutatedCopy.getExpandCustomAggregationPipelineEnrichers().containsKey(OlingoOperatorType.TOP)

        context1 == context1
        context1 == contextCopy
        context1.hashCode() == contextCopy.hashCode()
        context1 != contextMutatedCopy
        context1 != contextDifferentGlobal
        context1 != contextDifferentExpand
        context1 != null

        context1.toString().contains("globalCustomAggregationPipelineEnrichers=")
        context1.toString().contains("expandCustomAggregationPipelineEnrichers=")

        when:
        context1.getGlobalCustomAggregationPipelineEnrichers().put(OlingoOperatorType.APPLY, CustomAggregationPipelineEnrichers.EMPTY)
        then:
        thrown(UnsupportedOperationException)

        when:
        context1.getExpandCustomAggregationPipelineEnrichers().put(OlingoOperatorType.APPLY, CustomAggregationPipelineEnrichers.EMPTY)
        then:
        thrown(UnsupportedOperationException)
    }

    def "should throw IllegalArgumentException for null enricher arguments in DefaultExpandParserContext builder"() {
        given:
        CustomAggregationPipelineEnricher enricher = { uri, ctx -> null }

        when:
        ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .addGlobalCustomAggregationPipelineEnricher(null, enricher)
        then:
        thrown(IllegalArgumentException)

        when:
        ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .addGlobalCustomAggregationPipelineEnricher(OlingoOperatorType.FILTER, null, enricher)
        then:
        thrown(IllegalArgumentException)

        when:
        ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .addGlobalCustomAggregationPipelineEnricher(OlingoOperatorType.FILTER, CustomAggregationPipelineEnricherPosition.BEFORE, null)
        then:
        thrown(IllegalArgumentException)

        when:
        ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .addExpandCustomAggregationPipelineEnricherBefore(null, enricher)
        then:
        thrown(IllegalArgumentException)

        when:
        ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .addExpandCustomAggregationPipelineEnricherAfter(OlingoOperatorType.FILTER, null)
        then:
        thrown(IllegalArgumentException)

        when:
        ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .withGlobalCustomAggregationPipelineEnrichers([(null): CustomAggregationPipelineEnrichers.EMPTY])
        then:
        thrown(IllegalArgumentException)

        when:
        ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .withExpandCustomAggregationPipelineEnrichers([(null): CustomAggregationPipelineEnrichers.EMPTY])
        then:
        thrown(IllegalArgumentException)
    }
}
