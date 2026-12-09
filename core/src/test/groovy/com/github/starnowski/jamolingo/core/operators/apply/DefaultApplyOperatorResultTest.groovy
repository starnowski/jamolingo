package com.github.starnowski.jamolingo.core.operators.apply

import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType
import com.github.starnowski.jamolingo.core.operators.UsedNavigationProperty
import org.bson.Document
import spock.lang.Specification

class DefaultApplyOperatorResultTest extends Specification {

    def "should build DefaultApplyOperatorResult with usedNavigationProperties and nestedOperatorResults and verify getters, equals, hashCode, and toString"() {
        given:
        def stage = new Document('$match', new Document('name', 'Test'))
        def navProp = UsedNavigationProperty.builder()
                .withEdmPath("category")
                .withMongoPath("category")
                .withEdmPropertyName("category")
                .withEdmEntityFullName("MyService.Category")
                .withCollection(false)
                .withLocalKeyProperty("categoryId")
                .withForeignKeyProperty("_id")
                .build()
        def nestedStage = DefaultApplyNestedStageResult.builder()
                .withStageObjects([stage])
                .build()

        when:
        def result1 = DefaultApplyOperatorResult.builder()
                .withStageObjects([stage])
                .withUsedMongoDocumentProperties(["category.name"])
                .withWrittenMongoDocumentProperties(["writtenProp"])
                .withAddedMongoDocumentProperties(["addedProp"])
                .withRemovedMongoDocumentProperties(["removedProp"])
                .withDocumentShapeRedefined(true)
                .withUsedNavigationProperties([navProp])
                .withNestedOperatorResults([nestedStage])
                .build()
        def resultCopy = DefaultApplyOperatorResult.builder()
                .withDefaultApplyOperatorResult(result1)
                .build()
        def resultDifferentNav = DefaultApplyOperatorResult.builder()
                .withDefaultApplyOperatorResult(result1)
                .withUsedNavigationProperties([])
                .build()
        def resultDifferentNested = DefaultApplyOperatorResult.builder()
                .withDefaultApplyOperatorResult(result1)
                .withNestedOperatorResults([])
                .build()

        then:
        result1.getOperatorType() == OlingoOperatorType.APPLY
        result1.getStageObjects() == [stage]
        result1.getUsedMongoDocumentProperties() == ["category.name"]
        result1.getWrittenMongoDocumentProperties() == ["writtenProp"]
        result1.getAddedMongoDocumentProperties() == ["addedProp"]
        result1.getRemovedMongoDocumentProperties() == ["removedProp"]
        result1.isDocumentShapeRedefined()
        result1.getUsedNavigationProperties() == [navProp]
        result1.getNestedOperatorResults() == [nestedStage]

        result1 == result1
        result1 == resultCopy
        result1.hashCode() == resultCopy.hashCode()
        result1 != resultDifferentNav
        result1 != resultDifferentNested
        result1 != null

        result1.toString().contains("usedNavigationProperties=")
        result1.toString().contains("edmPath='category'")
        result1.toString().contains("nestedOperatorResults=")
    }
}
