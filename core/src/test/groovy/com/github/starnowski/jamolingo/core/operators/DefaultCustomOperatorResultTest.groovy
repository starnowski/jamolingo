package com.github.starnowski.jamolingo.core.operators

import org.bson.Document
import spock.lang.Specification

class DefaultCustomOperatorResultTest extends Specification {

    def "should default operatorType to CUSTOM and collections to empty"() {
        when:
        def defaultBuilt = DefaultCustomOperatorResult.builder().build()
        def nullArgsBuilt = new DefaultCustomOperatorResult(null, null, null, null, null, null, false, null, null, null)

        then:
        defaultBuilt.getOperatorType() == OlingoOperatorType.CUSTOM
        defaultBuilt.getStageObjects().isEmpty()
        defaultBuilt.getUsedMongoDocumentProperties().isEmpty()
        defaultBuilt.getWrittenMongoDocumentProperties().isEmpty()
        defaultBuilt.getAddedMongoDocumentProperties().isEmpty()
        defaultBuilt.getRemovedMongoDocumentProperties().isEmpty()
        !defaultBuilt.isDocumentShapeRedefined()
        defaultBuilt.getUsedNavigationProperties().isEmpty()
        defaultBuilt.getNestedOperatorResults().isEmpty()
        defaultBuilt.getFacetOperatorResults().isEmpty()
        !defaultBuilt.isReplaceTargetOperatorResult()

        nullArgsBuilt == defaultBuilt
        nullArgsBuilt.hashCode() == defaultBuilt.hashCode()
    }

    def "should default isReplaceTargetOperatorResult to false on OlingoOperatorResult interface"() {
        given:
        OlingoOperatorResult minimal = new OlingoOperatorResult() {
            @Override
            List getStageObjects() { return [] }
            @Override
            List getUsedMongoDocumentProperties() { return [] }
            @Override
            List getWrittenMongoDocumentProperties() { return [] }
            @Override
            List getAddedMongoDocumentProperties() { return [] }
            @Override
            List getRemovedMongoDocumentProperties() { return [] }
            @Override
            boolean isDocumentShapeRedefined() { return false }
            @Override
            OlingoOperatorType getOperatorType() { return OlingoOperatorType.CUSTOM }
        }

        expect:
        !minimal.isReplaceTargetOperatorResult()
    }

    def "should support custom operatorType, defensive copies, immutability, copy builder, equals, hashCode, and toString"() {
        given:
        def stage = new Document('$match', new Document('tenantId', 't-1'))
        def navProp = UsedNavigationProperty.builder()
                .withEdmPath("category")
                .withMongoPath("category")
                .withEdmPropertyName("category")
                .withEdmEntityFullName("MyService.Category")
                .withCollection(false)
                .withLocalKeyProperty("categoryId")
                .withForeignKeyProperty("_id")
                .build()
        def nested = Mock(OlingoOperatorResult)
        def facetResult = Mock(OlingoOperatorResult)

        def mutableStages = new ArrayList([stage])
        def mutableUsed = new ArrayList(["tenantId"])
        def mutableWritten = new ArrayList(["computedField"])
        def mutableAdded = new ArrayList(["computedField"])
        def mutableRemoved = new ArrayList(["secretField"])
        def mutableNavs = new ArrayList([navProp])
        def mutableNested = new ArrayList([nested])
        def mutableFacetBranch = new ArrayList<OlingoOperatorResult>([facetResult])
        def mutableFacets = new LinkedHashMap<String, List<OlingoOperatorResult>>()
        mutableFacets.put("customFacet", mutableFacetBranch)
        mutableFacets.put("emptyFacet", null)

        when:
        def result1 = DefaultCustomOperatorResult.builder()
                .withOperatorType(OlingoOperatorType.FILTER)
                .withStageObjects(mutableStages)
                .withUsedMongoDocumentProperties(mutableUsed)
                .withWrittenMongoDocumentProperties(mutableWritten)
                .withAddedMongoDocumentProperties(mutableAdded)
                .withRemovedMongoDocumentProperties(mutableRemoved)
                .withDocumentShapeRedefined(true)
                .withUsedNavigationProperties(mutableNavs)
                .withNestedOperatorResults(mutableNested)
                .withFacetOperatorResults(mutableFacets)
                .withReplaceTargetOperatorResult(true)
                .build()

        def result11Arg = new DefaultCustomOperatorResult(
                OlingoOperatorType.FILTER,
                [stage],
                ["tenantId"],
                ["computedField"],
                ["computedField"],
                ["secretField"],
                true,
                [navProp],
                [nested],
                ["customFacet": [facetResult], "emptyFacet": []],
                true)

        mutableStages.clear()
        mutableUsed.clear()
        mutableWritten.clear()
        mutableAdded.clear()
        mutableRemoved.clear()
        mutableNavs.clear()
        mutableNested.clear()
        mutableFacetBranch.clear()
        mutableFacets.clear()

        def resultCopy = DefaultCustomOperatorResult.builder()
                .withDefaultCustomOperatorResult(result1)
                .build()
        def resultDifferentType = DefaultCustomOperatorResult.builder()
                .withDefaultCustomOperatorResult(result1)
                .withOperatorType(OlingoOperatorType.CUSTOM)
                .build()
        def resultDifferentShape = DefaultCustomOperatorResult.builder()
                .withDefaultCustomOperatorResult(result1)
                .withDocumentShapeRedefined(false)
                .build()
        def resultDifferentReplace = DefaultCustomOperatorResult.builder()
                .withDefaultCustomOperatorResult(result1)
                .withReplaceTargetOperatorResult(false)
                .build()

        then:
        result1.getOperatorType() == OlingoOperatorType.FILTER
        result1.getStageObjects() == [stage]
        result1.getUsedMongoDocumentProperties() == ["tenantId"]
        result1.getWrittenMongoDocumentProperties() == ["computedField"]
        result1.getAddedMongoDocumentProperties() == ["computedField"]
        result1.getRemovedMongoDocumentProperties() == ["secretField"]
        result1.isDocumentShapeRedefined()
        result1.getUsedNavigationProperties() == [navProp]
        result1.getNestedOperatorResults() == [nested]
        result1.getFacetOperatorResults() == ["customFacet": [facetResult], "emptyFacet": []]
        result1.isReplaceTargetOperatorResult()

        result1 == result1
        result1 == resultCopy
        result1 == result11Arg
        result1.hashCode() == resultCopy.hashCode()
        result1.hashCode() == result11Arg.hashCode()
        result1 != resultDifferentType
        result1 != resultDifferentShape
        result1 != resultDifferentReplace
        result1 != null
        result1 != "other"

        result1.toString().contains("operatorType=FILTER")
        result1.toString().contains("documentShapeRedefined=true")
        result1.toString().contains("facetOperatorResults=")
        result1.toString().contains("replaceTargetOperatorResult=true")

        when:
        result1.getStageObjects().add(stage)
        then:
        thrown(UnsupportedOperationException)

        when:
        result1.getUsedMongoDocumentProperties().add("x")
        then:
        thrown(UnsupportedOperationException)

        when:
        result1.getFacetOperatorResults().put("other", [])
        then:
        thrown(UnsupportedOperationException)

        when:
        result1.getFacetOperatorResults().get("customFacet").add(nested)
        then:
        thrown(UnsupportedOperationException)
    }
}
