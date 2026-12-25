package com.github.starnowski.jamolingo.core.operators

import com.github.starnowski.jamolingo.core.api.EdmMongoContextFacade
import com.github.starnowski.jamolingo.core.operators.url.UrlParserMode
import org.bson.Document
import org.bson.conversions.Bson
import spock.lang.Specification

class DefaultCustomAggregationPipelineEnricherContextTest extends Specification {

    def "should build with defaults and one-argument constructor"() {
        when:
        def defaultBuilt = DefaultCustomAggregationPipelineEnricherContext.builder().build()
        def oneArg = new DefaultCustomAggregationPipelineEnricherContext(OlingoOperatorType.FILTER)
        def twoArg = new DefaultCustomAggregationPipelineEnricherContext(
                OlingoOperatorType.FILTER,
                CustomAggregationPipelineEnricherPosition.AFTER)

        then:
        defaultBuilt.getOperatorType() == null
        defaultBuilt.getPosition() == null
        defaultBuilt.getCurrentStages().isEmpty()
        defaultBuilt.getPrecedingOperatorResults().isEmpty()
        defaultBuilt.getCurrentOperatorResult().isEmpty()
        defaultBuilt.getUrlParserMode().isEmpty()
        defaultBuilt.getEdmMongoContextFacade().isEmpty()

        oneArg.getOperatorType() == OlingoOperatorType.FILTER
        oneArg.getPosition() == null
        oneArg.getCurrentStages().isEmpty()
        oneArg.getPrecedingOperatorResults().isEmpty()
        oneArg.getCurrentOperatorResult().isEmpty()
        oneArg.getUrlParserMode().isEmpty()
        oneArg.getEdmMongoContextFacade().isEmpty()

        twoArg.getOperatorType() == OlingoOperatorType.FILTER
        twoArg.getPosition() == CustomAggregationPipelineEnricherPosition.AFTER
        twoArg.getCurrentStages().isEmpty()
        twoArg.getPrecedingOperatorResults().isEmpty()
        twoArg.getCurrentOperatorResult().isEmpty()
        twoArg.getUrlParserMode().isEmpty()
        twoArg.getEdmMongoContextFacade().isEmpty()
    }

    def "should build with all properties, enforce defensive copies and immutability, and support copy builder, equals, hashCode, and toString"() {
        given:
        Bson stage1 = new Document('$match', new Document('active', true))
        Bson stage2 = new Document('$sort', new Document('price', -1))
        OlingoOperatorResult precedingResult = DefaultCustomOperatorResult.builder()
                .withOperatorType(OlingoOperatorType.FILTER)
                .withStageObjects([stage1])
                .build()
        OlingoOperatorResult currentResult = DefaultCustomOperatorResult.builder()
                .withOperatorType(OlingoOperatorType.ORDERBY)
                .withStageObjects([stage2])
                .build()
        EdmMongoContextFacade facade = Mock(EdmMongoContextFacade)
        EdmMongoContextFacade otherFacade = Mock(EdmMongoContextFacade)

        List<Bson> mutableStages = new ArrayList<>([stage1, stage2])
        List<OlingoOperatorResult> mutablePreceding = new ArrayList<>([precedingResult, currentResult])

        when:
        def ctx1 = DefaultCustomAggregationPipelineEnricherContext.builder()
                .withOperatorType(OlingoOperatorType.ORDERBY)
                .withPosition(CustomAggregationPipelineEnricherPosition.AFTER)
                .withCurrentStages(mutableStages)
                .withPrecedingOperatorResults(mutablePreceding)
                .withCurrentOperatorResult(currentResult)
                .withUrlParserMode(UrlParserMode.LIST_COUNT)
                .withEdmMongoContextFacade(facade)
                .build()

        mutableStages.clear()
        mutablePreceding.clear()

        def ctxCopy = DefaultCustomAggregationPipelineEnricherContext.builder()
                .withDefaultCustomAggregationPipelineEnricherContext(ctx1)
                .build()
        def ctxDirect = new DefaultCustomAggregationPipelineEnricherContext(
                OlingoOperatorType.ORDERBY,
                CustomAggregationPipelineEnricherPosition.AFTER,
                [stage1, stage2],
                [precedingResult, currentResult],
                currentResult,
                UrlParserMode.LIST_COUNT,
                facade)
        def ctxNullLists = new DefaultCustomAggregationPipelineEnricherContext(
                OlingoOperatorType.ORDERBY,
                CustomAggregationPipelineEnricherPosition.AFTER,
                null,
                null,
                null,
                null,
                null)

        def ctxDiffType = DefaultCustomAggregationPipelineEnricherContext.builder()
                .withDefaultCustomAggregationPipelineEnricherContext(ctx1)
                .withOperatorType(OlingoOperatorType.FILTER)
                .build()
        def ctxDiffPos = DefaultCustomAggregationPipelineEnricherContext.builder()
                .withDefaultCustomAggregationPipelineEnricherContext(ctx1)
                .withPosition(CustomAggregationPipelineEnricherPosition.BEFORE)
                .build()
        def ctxDiffStages = DefaultCustomAggregationPipelineEnricherContext.builder()
                .withDefaultCustomAggregationPipelineEnricherContext(ctx1)
                .withCurrentStages([stage1])
                .build()
        def ctxDiffPreceding = DefaultCustomAggregationPipelineEnricherContext.builder()
                .withDefaultCustomAggregationPipelineEnricherContext(ctx1)
                .withPrecedingOperatorResults([precedingResult])
                .build()
        def ctxDiffCurrent = DefaultCustomAggregationPipelineEnricherContext.builder()
                .withDefaultCustomAggregationPipelineEnricherContext(ctx1)
                .withCurrentOperatorResult(precedingResult)
                .build()
        def ctxDiffMode = DefaultCustomAggregationPipelineEnricherContext.builder()
                .withDefaultCustomAggregationPipelineEnricherContext(ctx1)
                .withUrlParserMode(UrlParserMode.LIST)
                .build()
        def ctxDiffFacade = DefaultCustomAggregationPipelineEnricherContext.builder()
                .withDefaultCustomAggregationPipelineEnricherContext(ctx1)
                .withEdmMongoContextFacade(otherFacade)
                .build()

        then:
        ctx1.getOperatorType() == OlingoOperatorType.ORDERBY
        ctx1.getPosition() == CustomAggregationPipelineEnricherPosition.AFTER
        ctx1.getCurrentStages() == [stage1, stage2]
        ctx1.getPrecedingOperatorResults() == [precedingResult, currentResult]
        ctx1.getCurrentOperatorResult() == Optional.of(currentResult)
        ctx1.getUrlParserMode() == Optional.of(UrlParserMode.LIST_COUNT)
        ctx1.getEdmMongoContextFacade() == Optional.of(facade)

        ctxNullLists.getCurrentStages().isEmpty()
        ctxNullLists.getPrecedingOperatorResults().isEmpty()
        ctxNullLists.getCurrentOperatorResult().isEmpty()
        ctxNullLists.getUrlParserMode().isEmpty()
        ctxNullLists.getEdmMongoContextFacade().isEmpty()

        ctx1 == ctx1
        ctx1 == ctxCopy
        ctx1 == ctxDirect
        ctx1.hashCode() == ctxCopy.hashCode()
        ctx1.hashCode() == ctxDirect.hashCode()
        ctx1 != ctxDiffType
        ctx1 != ctxDiffPos
        ctx1 != ctxDiffStages
        ctx1 != ctxDiffPreceding
        ctx1 != ctxDiffCurrent
        ctx1 != ctxDiffMode
        ctx1 != ctxDiffFacade
        ctx1 != null
        ctx1 != "other"

        def str = ctx1.toString()
        str.contains("operatorType=ORDERBY")
        str.contains("position=AFTER")
        str.contains("currentStages=")
        str.contains("precedingOperatorResults=")
        str.contains("currentOperatorResult=")
        str.contains("urlParserMode=LIST_COUNT")
        str.contains("edmMongoContextFacade=")

        when:
        ctx1.getCurrentStages().add(stage1)
        then:
        thrown(UnsupportedOperationException)

        when:
        ctx1.getPrecedingOperatorResults().add(precedingResult)
        then:
        thrown(UnsupportedOperationException)
    }

    def "should expose backward-compatible default methods on CustomAggregationPipelineEnricherContext interface"() {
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
        minimal.getCurrentStages().isEmpty()
        minimal.getPrecedingOperatorResults().isEmpty()
        minimal.getCurrentOperatorResult().isEmpty()
        minimal.getUrlParserMode().isEmpty()
        minimal.getEdmMongoContextFacade().isEmpty()
    }
}
