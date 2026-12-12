package com.github.starnowski.jamolingo.core.operators.url

import com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType
import com.github.starnowski.jamolingo.core.operators.UsedNavigationProperty
import org.bson.Document
import spock.lang.Specification
import spock.lang.Unroll

class DefaultUrlResultTest extends Specification {

    def "should build DefaultUrlResult with defensive copies, immutability, equals, hashCode, and toString"() {
        given:
        def stage = new Document('$match', new Document('plainString', 'test'))
        def navProp = UsedNavigationProperty.builder()
                .withEdmPath("parent")
                .withMongoPath("parent")
                .withEdmPropertyName("parent")
                .withEdmEntityFullName("MyService.Example2")
                .withCollection(false)
                .withLocalKeyProperty("parentId")
                .withForeignKeyProperty("_id")
                .build()
        def nestedResult = Mock(OlingoOperatorResult)
        def countBranchResult = Mock(OlingoOperatorResult)
        def listBranchResult = Mock(OlingoOperatorResult)

        def mutableStages = new ArrayList([stage])
        def mutableNested = new ArrayList([nestedResult])
        def mutableCountList = new ArrayList<OlingoOperatorResult>([countBranchResult])
        def mutableListList = new ArrayList<OlingoOperatorResult>([listBranchResult])
        def mutableFacets = new LinkedHashMap<String, List<OlingoOperatorResult>>()
        mutableFacets.put(UrlResult.FACET_COUNT_KEY, mutableCountList)
        mutableFacets.put(UrlResult.FACET_LIST_KEY, mutableListList)

        when:
        def result1 = DefaultUrlResult.builder()
                .withMode(UrlParserMode.LIST_COUNT)
                .withStageObjects(mutableStages)
                .withUsedMongoDocumentProperties(["plainString"])
                .withWrittenMongoDocumentProperties(["count"])
                .withAddedMongoDocumentProperties(["count"])
                .withRemovedMongoDocumentProperties(["tempField"])
                .withDocumentShapeRedefined(true)
                .withUsedNavigationProperties([navProp])
                .withNestedOperatorResults(mutableNested)
                .withFacetOperatorResults(mutableFacets)
                .build()

        mutableStages.clear()
        mutableNested.clear()
        mutableCountList.clear()
        mutableFacets.put("extra", [listBranchResult])

        def resultCopy = DefaultUrlResult.builder()
                .withDefaultUrlResult(result1)
                .build()

        def resultDifferentMode = DefaultUrlResult.builder()
                .withDefaultUrlResult(result1)
                .withOperatorType(OlingoOperatorType.URL_LIST)
                .build()

        def resultDifferentFacet = DefaultUrlResult.builder()
                .withDefaultUrlResult(result1)
                .withFacetOperatorResults([:])
                .build()

        then:
        result1.getOperatorType() == OlingoOperatorType.URL_LIST_COUNT
        result1.getMode() == UrlParserMode.LIST_COUNT
        result1.getStageObjects() == [stage]
        result1.getUsedMongoDocumentProperties() == ["plainString"]
        result1.getWrittenMongoDocumentProperties() == ["count"]
        result1.getAddedMongoDocumentProperties() == ["count"]
        result1.getRemovedMongoDocumentProperties() == ["tempField"]
        result1.isDocumentShapeRedefined()
        result1.getUsedNavigationProperties() == [navProp]
        result1.getNestedOperatorResults() == [nestedResult]
        result1.getFacetOperatorResults() == [
                (UrlResult.FACET_COUNT_KEY): [countBranchResult],
                (UrlResult.FACET_LIST_KEY) : [listBranchResult]
        ]
        new ArrayList<>(result1.getFacetOperatorResults().keySet()) == [UrlResult.FACET_COUNT_KEY, UrlResult.FACET_LIST_KEY]

        result1 == result1
        result1 == resultCopy
        result1.hashCode() == resultCopy.hashCode()
        result1 != resultDifferentMode
        result1 != resultDifferentFacet
        result1 != null

        result1.toString().contains("operatorType=URL_LIST_COUNT")
        result1.toString().contains("nestedOperatorResults=")
        result1.toString().contains("facetOperatorResults=")

        when:
        result1.getStageObjects().add(stage)

        then:
        thrown(UnsupportedOperationException)

        when:
        result1.getFacetOperatorResults().put("other", [])

        then:
        thrown(UnsupportedOperationException)

        when:
        result1.getFacetOperatorResults().get(UrlResult.FACET_COUNT_KEY).add(listBranchResult)

        then:
        thrown(UnsupportedOperationException)
    }

    def "should default collections to empty and operatorType to URL_LIST"() {
        when:
        def defaultBuilt = DefaultUrlResult.builder().build()
        def nullArgsBuilt = new DefaultUrlResult(OlingoOperatorType.URL_COUNT, null, null, null, null, null, false, null, null, null)
        def mapWithNullBranch = new LinkedHashMap<String, List<OlingoOperatorResult>>()
        mapWithNullBranch.put(UrlResult.FACET_COUNT_KEY, null)
        def nullFacetBranchBuilt = DefaultUrlResult.builder()
                .withOperatorType(OlingoOperatorType.URL_LIST_COUNT)
                .withFacetOperatorResults(mapWithNullBranch)
                .build()

        then:
        defaultBuilt.getOperatorType() == OlingoOperatorType.URL_LIST
        defaultBuilt.getMode() == UrlParserMode.LIST
        defaultBuilt.getStageObjects().isEmpty()
        defaultBuilt.getNestedOperatorResults().isEmpty()
        defaultBuilt.getFacetOperatorResults().isEmpty()

        nullArgsBuilt.getOperatorType() == OlingoOperatorType.URL_COUNT
        nullArgsBuilt.getMode() == UrlParserMode.COUNT
        nullArgsBuilt.getStageObjects().isEmpty()
        nullArgsBuilt.getFacetOperatorResults().isEmpty()

        nullFacetBranchBuilt.getFacetOperatorResults() == [(UrlResult.FACET_COUNT_KEY): []]
    }

    @Unroll
    def "should throw IllegalArgumentException for invalid operatorType: #invalidType"() {
        when:
        DefaultUrlResult.builder().withOperatorType(invalidType).build()

        then:
        thrown(IllegalArgumentException)

        where:
        invalidType << [null, OlingoOperatorType.FILTER, OlingoOperatorType.APPLY, OlingoOperatorType.EXPAND]
    }
}
