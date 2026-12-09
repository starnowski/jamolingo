package com.github.starnowski.jamolingo.core.operators.expand

import com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType
import com.github.starnowski.jamolingo.core.operators.UsedNavigationProperty
import org.bson.Document
import spock.lang.Specification

class DefaultExpandNestedStageResultTest extends Specification {

    def "should build DefaultExpandNestedStageResult and verify getters, operator type, immutability, equals, hashCode, and toString"() {
        given:
        def stage = new Document('$lookup', new Document('from', 'items'))
        def navProp = UsedNavigationProperty.builder()
                .withEdmPath("category")
                .withMongoPath("category")
                .withEdmPropertyName("category")
                .withEdmEntityFullName("MyService.Category")
                .withCollection(false)
                .withLocalKeyProperty("categoryId")
                .withForeignKeyProperty("_id")
                .build()
        def nestedResult = Mock(OlingoOperatorResult)
        def mutableStages = [stage]
        def mutableNested = [nestedResult]

        when:
        def result1 = DefaultExpandNestedStageResult.builder()
                .withStageObjects(mutableStages)
                .withUsedMongoDocumentProperties(["categoryId"])
                .withWrittenMongoDocumentProperties(["category"])
                .withAddedMongoDocumentProperties(["category"])
                .withRemovedMongoDocumentProperties(["tmp"])
                .withDocumentShapeRedefined(true)
                .withUsedNavigationProperties([navProp])
                .withNestedOperatorResults(mutableNested)
                .build()
        mutableStages.add(new Document('$unset', 'other'))
        mutableNested.clear()

        def resultCopy = DefaultExpandNestedStageResult.builder()
                .withDefaultExpandNestedStageResult(result1)
                .build()
        def resultDifferent = DefaultExpandNestedStageResult.builder()
                .withDefaultExpandNestedStageResult(result1)
                .withNestedOperatorResults([])
                .build()

        then:
        result1.getOperatorType() == OlingoOperatorType.EXPAND_NESTED_STAGE
        result1.getStageObjects() == [stage]
        result1.getUsedMongoDocumentProperties() == ["categoryId"]
        result1.getWrittenMongoDocumentProperties() == ["category"]
        result1.getAddedMongoDocumentProperties() == ["category"]
        result1.getRemovedMongoDocumentProperties() == ["tmp"]
        result1.isDocumentShapeRedefined()
        result1.getUsedNavigationProperties() == [navProp]
        result1.getNestedOperatorResults() == [nestedResult]

        result1 == result1
        result1 == resultCopy
        result1.hashCode() == resultCopy.hashCode()
        result1 != resultDifferent
        result1 != null

        result1.toString().contains("nestedOperatorResults=")
        result1.toString().contains("usedNavigationProperties=")

        when:
        result1.getStageObjects().add(new Document())

        then:
        thrown(UnsupportedOperationException)

        when:
        result1.getNestedOperatorResults().add(nestedResult)

        then:
        thrown(UnsupportedOperationException)
    }

    def "should default collections to empty lists when built with defaults or nulls"() {
        when:
        def defaultBuilt = DefaultExpandNestedStageResult.builder().build()
        def nullBuilt = new DefaultExpandNestedStageResult(null, null, null, null, null, false, null, null)

        then:
        defaultBuilt.getOperatorType() == OlingoOperatorType.EXPAND_NESTED_STAGE
        defaultBuilt.getStageObjects().isEmpty()
        defaultBuilt.getUsedMongoDocumentProperties().isEmpty()
        defaultBuilt.getWrittenMongoDocumentProperties().isEmpty()
        defaultBuilt.getAddedMongoDocumentProperties().isEmpty()
        defaultBuilt.getRemovedMongoDocumentProperties().isEmpty()
        !defaultBuilt.isDocumentShapeRedefined()
        defaultBuilt.getUsedNavigationProperties().isEmpty()
        defaultBuilt.getNestedOperatorResults().isEmpty()
        defaultBuilt == nullBuilt
        defaultBuilt.hashCode() == nullBuilt.hashCode()
    }
}
