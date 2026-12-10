package com.github.starnowski.jamolingo.core.operators.apply

import com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType
import com.github.starnowski.jamolingo.core.operators.UsedNavigationProperty
import org.bson.Document
import spock.lang.Specification

class DefaultApplyOperatorResultTest extends Specification {

    def "should build DefaultApplyOperatorResult with usedNavigationProperties, nestedOperatorResults, and facetOperatorResults and verify getters, immutability, equals, hashCode, and toString"() {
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
        def facetResult1 = Mock(OlingoOperatorResult)
        def facetResult2 = Mock(OlingoOperatorResult)
        def mutableBranchList1 = new ArrayList<OlingoOperatorResult>([facetResult1])
        def mutableBranchList2 = new ArrayList<OlingoOperatorResult>([facetResult2])
        def mutableFacets = new LinkedHashMap<String, List<OlingoOperatorResult>>()
        mutableFacets.put("branch_b", mutableBranchList1)
        mutableFacets.put("branch_a", mutableBranchList2)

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
                .withFacetOperatorResults(mutableFacets)
                .build()
        mutableBranchList1.clear()
        mutableFacets.put("branch_c", [facetResult2])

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
        def resultDifferentFacet = DefaultApplyOperatorResult.builder()
                .withDefaultApplyOperatorResult(result1)
                .withFacetOperatorResults([:])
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
        result1.getFacetOperatorResults() == [branch_b: [facetResult1], branch_a: [facetResult2]]
        new ArrayList<>(result1.getFacetOperatorResults().keySet()) == ["branch_b", "branch_a"]

        result1 == result1
        result1 == resultCopy
        result1.hashCode() == resultCopy.hashCode()
        result1 != resultDifferentNav
        result1 != resultDifferentNested
        result1 != resultDifferentFacet
        result1 != null

        result1.toString().contains("usedNavigationProperties=")
        result1.toString().contains("edmPath='category'")
        result1.toString().contains("nestedOperatorResults=")
        result1.toString().contains("facetOperatorResults=")

        when:
        result1.getFacetOperatorResults().put("branch_extra", [])

        then:
        thrown(UnsupportedOperationException)

        when:
        result1.getFacetOperatorResults().get("branch_b").add(facetResult2)

        then:
        thrown(UnsupportedOperationException)
    }

    def "should default facetOperatorResults to empty map for builder and legacy constructors"() {
        when:
        def defaultBuilt = DefaultApplyOperatorResult.builder().build()
        def sixArgBuilt = new DefaultApplyOperatorResult(null, null, null, null, null, false)
        def sevenArgBuilt = new DefaultApplyOperatorResult(null, null, null, null, null, false, null)
        def eightArgBuilt = new DefaultApplyOperatorResult(null, null, null, null, null, false, null, null)
        def nineArgNullBuilt = new DefaultApplyOperatorResult(null, null, null, null, null, false, null, null, null)
        def mapWithNullList = new LinkedHashMap<String, List<OlingoOperatorResult>>()
        mapWithNullList.put("concat_0", null)
        def nullFacetValueBuilt = DefaultApplyOperatorResult.builder()
                .withFacetOperatorResults(mapWithNullList)
                .build()

        then:
        defaultBuilt.getFacetOperatorResults().isEmpty()
        sixArgBuilt.getFacetOperatorResults().isEmpty()
        sevenArgBuilt.getFacetOperatorResults().isEmpty()
        eightArgBuilt.getFacetOperatorResults().isEmpty()
        nineArgNullBuilt.getFacetOperatorResults().isEmpty()
        defaultBuilt == sixArgBuilt
        defaultBuilt == sevenArgBuilt
        defaultBuilt == eightArgBuilt
        defaultBuilt == nineArgNullBuilt
        defaultBuilt.hashCode() == sixArgBuilt.hashCode()
        defaultBuilt.hashCode() == sevenArgBuilt.hashCode()
        defaultBuilt.hashCode() == eightArgBuilt.hashCode()
        defaultBuilt.hashCode() == nineArgNullBuilt.hashCode()
        nullFacetValueBuilt.getFacetOperatorResults() == [concat_0: []]

        when:
        nullFacetValueBuilt.getFacetOperatorResults().get("concat_0").add(Mock(OlingoOperatorResult))

        then:
        thrown(UnsupportedOperationException)
    }
}
