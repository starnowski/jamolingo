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
        def facetResult1 = Mock(OlingoOperatorResult)
        def facetResult2 = Mock(OlingoOperatorResult)
        def mutableStages = [stage]
        def mutableNested = [nestedResult]
        def mutableBranchList1 = new ArrayList<OlingoOperatorResult>([facetResult1])
        def mutableBranchList2 = new ArrayList<OlingoOperatorResult>([facetResult2])
        def mutableFacets = new LinkedHashMap<String, List<OlingoOperatorResult>>()
        mutableFacets.put("facet_1", mutableBranchList1)
        mutableFacets.put("facet_0", mutableBranchList2)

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
                .withFacetOperatorResults(mutableFacets)
                .build()
        mutableStages.add(new Document('$unset', 'other'))
        mutableNested.clear()
        mutableBranchList1.clear()
        mutableFacets.put("facet_2", [facetResult2])

        def resultCopy = DefaultExpandNestedStageResult.builder()
                .withDefaultExpandNestedStageResult(result1)
                .build()
        def resultDifferent = DefaultExpandNestedStageResult.builder()
                .withDefaultExpandNestedStageResult(result1)
                .withNestedOperatorResults([])
                .build()
        def resultDifferentFacet = DefaultExpandNestedStageResult.builder()
                .withDefaultExpandNestedStageResult(result1)
                .withFacetOperatorResults([:])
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
        result1.getFacetOperatorResults() == [facet_1: [facetResult1], facet_0: [facetResult2]]
        new ArrayList<>(result1.getFacetOperatorResults().keySet()) == ["facet_1", "facet_0"]

        result1 == result1
        result1 == resultCopy
        result1.hashCode() == resultCopy.hashCode()
        result1 != resultDifferent
        result1 != resultDifferentFacet
        result1 != null

        result1.toString().contains("nestedOperatorResults=")
        result1.toString().contains("usedNavigationProperties=")
        result1.toString().contains("facetOperatorResults=")

        when:
        result1.getStageObjects().add(new Document())

        then:
        thrown(UnsupportedOperationException)

        when:
        result1.getNestedOperatorResults().add(nestedResult)

        then:
        thrown(UnsupportedOperationException)

        when:
        result1.getFacetOperatorResults().put("facet_extra", [])

        then:
        thrown(UnsupportedOperationException)

        when:
        result1.getFacetOperatorResults().get("facet_1").add(facetResult2)

        then:
        thrown(UnsupportedOperationException)
    }

    def "should default collections to empty lists and maps when built with defaults, 8-arg constructor, or nulls"() {
        when:
        def defaultBuilt = DefaultExpandNestedStageResult.builder().build()
        def eightArgBuilt = new DefaultExpandNestedStageResult(null, null, null, null, null, false, null, null)
        def nineArgNullBuilt = new DefaultExpandNestedStageResult(null, null, null, null, null, false, null, null, null)
        def mapWithNullList = new LinkedHashMap<String, List<OlingoOperatorResult>>()
        mapWithNullList.put("facet_0", null)
        def nullFacetValueBuilt = DefaultExpandNestedStageResult.builder()
                .withFacetOperatorResults(mapWithNullList)
                .build()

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
        defaultBuilt.getFacetOperatorResults().isEmpty()
        defaultBuilt == eightArgBuilt
        defaultBuilt.hashCode() == eightArgBuilt.hashCode()
        defaultBuilt == nineArgNullBuilt
        defaultBuilt.hashCode() == nineArgNullBuilt.hashCode()
        nullFacetValueBuilt.getFacetOperatorResults() == [facet_0: []]

        when:
        nullFacetValueBuilt.getFacetOperatorResults().get("facet_0").add(Mock(OlingoOperatorResult))

        then:
        thrown(UnsupportedOperationException)
    }
}
