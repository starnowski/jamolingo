package com.github.starnowski.jamolingo.core.operators.apply

import com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType
import com.github.starnowski.jamolingo.core.operators.UsedNavigationProperty
import org.bson.Document
import spock.lang.Specification

class DefaultApplyNestedStageResultTest extends Specification {

    def "should build DefaultApplyNestedStageResult and verify getters, operator type, immutability, equals, hashCode, and toString"() {
        given:
        def stage = new Document('$group', new Document('_id', null))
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
        def result1 = DefaultApplyNestedStageResult.builder()
                .withStageObjects(mutableStages)
                .withUsedMongoDocumentProperties(["price"])
                .withWrittenMongoDocumentProperties(["totalPrice"])
                .withAddedMongoDocumentProperties(["totalPrice"])
                .withRemovedMongoDocumentProperties(["tmp"])
                .withDocumentShapeRedefined(true)
                .withUsedNavigationProperties([navProp])
                .withNestedOperatorResults(mutableNested)
                .build()
        mutableStages.add(new Document('$project', new Document('_id', 0)))
        mutableNested.clear()

        def resultCopy = DefaultApplyNestedStageResult.builder()
                .withDefaultApplyNestedStageResult(result1)
                .build()
        def resultDifferent = DefaultApplyNestedStageResult.builder()
                .withDefaultApplyNestedStageResult(result1)
                .withNestedOperatorResults([])
                .build()

        then:
        result1.getOperatorType() == OlingoOperatorType.APPLY_ITEM
        result1.getStageObjects() == [stage]
        result1.getUsedMongoDocumentProperties() == ["price"]
        result1.getWrittenMongoDocumentProperties() == ["totalPrice"]
        result1.getAddedMongoDocumentProperties() == ["totalPrice"]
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
        def defaultBuilt = DefaultApplyNestedStageResult.builder().build()
        def nullBuilt = new DefaultApplyNestedStageResult(null, null, null, null, null, false, null, null)

        then:
        defaultBuilt.getOperatorType() == OlingoOperatorType.APPLY_ITEM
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
