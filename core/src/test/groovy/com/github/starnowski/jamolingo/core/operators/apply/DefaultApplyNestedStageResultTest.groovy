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
        def facetResult1 = Mock(OlingoOperatorResult)
        def facetResult2 = Mock(OlingoOperatorResult)
        def mutableStages = [stage]
        def mutableNested = [nestedResult]
        def mutableBranchList1 = new ArrayList<OlingoOperatorResult>([facetResult1])
        def mutableBranchList2 = new ArrayList<OlingoOperatorResult>([facetResult2])
        def mutableFacets = new LinkedHashMap<String, List<OlingoOperatorResult>>()
        mutableFacets.put("concat_1", mutableBranchList1)
        mutableFacets.put("concat_0", mutableBranchList2)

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
                .withFacetOperatorResults(mutableFacets)
                .build()
        mutableStages.add(new Document('$project', new Document('_id', 0)))
        mutableNested.clear()
        mutableBranchList1.clear()
        mutableFacets.put("concat_2", [facetResult2])

        def resultCopy = DefaultApplyNestedStageResult.builder()
                .withDefaultApplyNestedStageResult(result1)
                .build()
        def resultDifferent = DefaultApplyNestedStageResult.builder()
                .withDefaultApplyNestedStageResult(result1)
                .withNestedOperatorResults([])
                .build()
        def resultDifferentFacet = DefaultApplyNestedStageResult.builder()
                .withDefaultApplyNestedStageResult(result1)
                .withFacetOperatorResults([:])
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
        result1.getFacetOperatorResults() == [concat_1: [facetResult1], concat_0: [facetResult2]]
        new ArrayList<>(result1.getFacetOperatorResults().keySet()) == ["concat_1", "concat_0"]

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
        result1.getFacetOperatorResults().put("concat_extra", [])

        then:
        thrown(UnsupportedOperationException)

        when:
        result1.getFacetOperatorResults().get("concat_1").add(facetResult2)

        then:
        thrown(UnsupportedOperationException)
    }

    def "should default collections to empty lists and maps when built with defaults, 8-arg constructor, or nulls"() {
        when:
        def defaultBuilt = DefaultApplyNestedStageResult.builder().build()
        def eightArgBuilt = new DefaultApplyNestedStageResult(null, null, null, null, null, false, null, null)
        def nineArgNullBuilt = new DefaultApplyNestedStageResult(null, null, null, null, null, false, null, null, null)
        def mapWithNullList = new LinkedHashMap<String, List<OlingoOperatorResult>>()
        mapWithNullList.put("concat_0", null)
        def nullFacetValueBuilt = DefaultApplyNestedStageResult.builder()
                .withFacetOperatorResults(mapWithNullList)
                .build()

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
        defaultBuilt.getFacetOperatorResults().isEmpty()
        defaultBuilt == eightArgBuilt
        defaultBuilt.hashCode() == eightArgBuilt.hashCode()
        defaultBuilt == nineArgNullBuilt
        defaultBuilt.hashCode() == nineArgNullBuilt.hashCode()
        nullFacetValueBuilt.getFacetOperatorResults() == [concat_0: []]

        when:
        nullFacetValueBuilt.getFacetOperatorResults().get("concat_0").add(Mock(OlingoOperatorResult))

        then:
        thrown(UnsupportedOperationException)
    }
}
