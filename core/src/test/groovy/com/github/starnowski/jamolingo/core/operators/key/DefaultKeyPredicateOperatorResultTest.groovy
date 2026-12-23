package com.github.starnowski.jamolingo.core.operators.key

import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType
import org.bson.Document
import spock.lang.Specification

class DefaultKeyPredicateOperatorResultTest extends Specification {

    def "should create empty result with expected defaults"() {
        when:
        def empty = DefaultKeyPredicateOperatorResult.empty()

        then:
        empty.getOperatorType() == OlingoOperatorType.KEY_PREDICATE
        empty.getQueryObject() == null
        empty.getStageObject() == null
        empty.getStageObjects().isEmpty()
        empty.getUsedMongoDocumentProperties().isEmpty()
        empty.getWrittenMongoDocumentProperties().isEmpty()
        empty.getAddedMongoDocumentProperties().isEmpty()
        empty.getRemovedMongoDocumentProperties().isEmpty()
        !empty.isDocumentShapeRedefined()
        empty.getUsedNavigationProperties().isEmpty()
        empty.getNestedOperatorResults().isEmpty()
        empty.getFacetOperatorResults().isEmpty()
    }

    def "should support builder, copy builder, immutability, equals, hashCode, and toString"() {
        given:
        def queryDoc = new Document("_id", 42)
        def stageDoc = new Document('$match', queryDoc)
        def mutableProps = ["_id"]

        when:
        def result1 = DefaultKeyPredicateOperatorResult.builder()
                .withQueryObject(queryDoc)
                .withStageObject(stageDoc)
                .withUsedMongoDocumentProperties(mutableProps)
                .build()
        mutableProps.add("mutated")

        def resultCopy = DefaultKeyPredicateOperatorResult.builder()
                .withDefaultKeyPredicateOperatorResult(result1)
                .build()

        def resultDifferentQuery = DefaultKeyPredicateOperatorResult.builder()
                .withDefaultKeyPredicateOperatorResult(result1)
                .withQueryObject(new Document("_id", 99))
                .build()

        def resultDifferentStage = DefaultKeyPredicateOperatorResult.builder()
                .withDefaultKeyPredicateOperatorResult(result1)
                .withStageObject(new Document('$match', new Document("_id", 99)))
                .build()

        def resultDifferentProps = DefaultKeyPredicateOperatorResult.builder()
                .withDefaultKeyPredicateOperatorResult(result1)
                .withUsedMongoDocumentProperties(["other"])
                .build()

        then:
        result1.getOperatorType() == OlingoOperatorType.KEY_PREDICATE
        result1.getQueryObject() == queryDoc
        result1.getStageObject() == stageDoc
        result1.getStageObjects() == [stageDoc]
        result1.getUsedMongoDocumentProperties() == ["_id"]

        result1 == result1
        result1 == resultCopy
        result1.hashCode() == resultCopy.hashCode()
        result1 != resultDifferentQuery
        result1 != resultDifferentStage
        result1 != resultDifferentProps
        result1 != null
        result1 != "not-a-result"

        result1.toString().contains("queryObject=")
        result1.toString().contains("stageObject=")
        result1.toString().contains("stageObjects=")
        result1.toString().contains("usedMongoDocumentProperties=")

        when:
        result1.getStageObjects().add(stageDoc)

        then:
        thrown(UnsupportedOperationException)

        when:
        result1.getUsedMongoDocumentProperties().add("another")

        then:
        thrown(UnsupportedOperationException)
    }
}
