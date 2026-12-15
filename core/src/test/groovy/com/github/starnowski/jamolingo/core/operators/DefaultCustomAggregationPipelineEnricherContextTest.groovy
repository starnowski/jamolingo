package com.github.starnowski.jamolingo.core.operators

import spock.lang.Specification

class DefaultCustomAggregationPipelineEnricherContextTest extends Specification {

    def "should build with defaults and one-argument constructor"() {
        when:
        def defaultBuilt = DefaultCustomAggregationPipelineEnricherContext.builder().build()
        def oneArg = new DefaultCustomAggregationPipelineEnricherContext(OlingoOperatorType.FILTER)

        then:
        defaultBuilt.getOperatorType() == null
        defaultBuilt.getPosition() == null
        oneArg.getOperatorType() == OlingoOperatorType.FILTER
        oneArg.getPosition() == null
    }

    def "should build with operatorType and position, support copy builder, equals, hashCode, and toString"() {
        when:
        def ctx1 = DefaultCustomAggregationPipelineEnricherContext.builder()
                .withOperatorType(OlingoOperatorType.FILTER)
                .withPosition(CustomAggregationPipelineEnricherPosition.BEFORE)
                .build()
        def ctxCopy = DefaultCustomAggregationPipelineEnricherContext.builder()
                .withDefaultCustomAggregationPipelineEnricherContext(ctx1)
                .build()
        def ctxDirect = new DefaultCustomAggregationPipelineEnricherContext(
                OlingoOperatorType.FILTER,
                CustomAggregationPipelineEnricherPosition.BEFORE)
        def ctxDifferentType = DefaultCustomAggregationPipelineEnricherContext.builder()
                .withDefaultCustomAggregationPipelineEnricherContext(ctx1)
                .withOperatorType(OlingoOperatorType.ORDERBY)
                .build()
        def ctxDifferentPos = DefaultCustomAggregationPipelineEnricherContext.builder()
                .withDefaultCustomAggregationPipelineEnricherContext(ctx1)
                .withPosition(CustomAggregationPipelineEnricherPosition.AFTER)
                .build()

        then:
        ctx1.getOperatorType() == OlingoOperatorType.FILTER
        ctx1.getPosition() == CustomAggregationPipelineEnricherPosition.BEFORE
        ctx1 == ctx1
        ctx1 == ctxCopy
        ctx1 == ctxDirect
        ctx1.hashCode() == ctxCopy.hashCode()
        ctx1.hashCode() == ctxDirect.hashCode()
        ctx1 != ctxDifferentType
        ctx1 != ctxDifferentPos
        ctx1 != null
        ctx1 != "other"

        ctx1.toString().contains("operatorType=FILTER")
        ctx1.toString().contains("position=BEFORE")
    }

    def "should expose default null getPosition on interface"() {
        given:
        CustomAggregationPipelineEnricherContext minimal = new CustomAggregationPipelineEnricherContext() {
            @Override
            OlingoOperatorType getOperatorType() {
                return OlingoOperatorType.SELECT
            }
        }

        expect:
        minimal.getOperatorType() == OlingoOperatorType.SELECT
        minimal.getPosition() == null
    }
}
