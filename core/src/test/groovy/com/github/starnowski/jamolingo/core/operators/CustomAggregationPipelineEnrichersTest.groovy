package com.github.starnowski.jamolingo.core.operators

import spock.lang.Specification

class CustomAggregationPipelineEnrichersTest extends Specification {

    private static CustomAggregationPipelineEnricher enricher(String marker) {
        return { uriInfo, ctx -> null } as CustomAggregationPipelineEnricher
    }

    def "should preserve registration order, defensive copies, immutability, equals, hashCode, and toString"() {
        given:
        def b1 = enricher("b1")
        def b2 = enricher("b2")
        def a1 = enricher("a1")
        def a2 = enricher("a2")
        def mutableBefore = new ArrayList<CustomAggregationPipelineEnricher>([b1, b2])
        def mutableAfter = new ArrayList<CustomAggregationPipelineEnricher>([a1])

        when:
        def c1 = CustomAggregationPipelineEnrichers.builder()
                .withBefore(mutableBefore)
                .withAfter(mutableAfter)
                .addAfter(a2)
                .build()
        mutableBefore.clear()
        mutableAfter.clear()

        def cCopy = CustomAggregationPipelineEnrichers.builder()
                .withCustomAggregationPipelineEnrichers(c1)
                .build()
        def cViaAdd = CustomAggregationPipelineEnrichers.builder()
                .add(CustomAggregationPipelineEnricherPosition.BEFORE, b1)
                .addBefore(b2)
                .add(CustomAggregationPipelineEnricherPosition.AFTER, a1)
                .addAfter(a2)
                .build()
        def cDiffBefore = CustomAggregationPipelineEnrichers.builder()
                .withCustomAggregationPipelineEnrichers(c1)
                .withBefore([b1])
                .build()
        def cDiffAfter = CustomAggregationPipelineEnrichers.builder()
                .withCustomAggregationPipelineEnrichers(c1)
                .withAfter([a1])
                .build()

        then:
        !c1.isEmpty()
        c1.getBefore() == [b1, b2]
        c1.getAfter() == [a1, a2]
        c1.getByPosition(CustomAggregationPipelineEnricherPosition.BEFORE) == [b1, b2]
        c1.getByPosition(CustomAggregationPipelineEnricherPosition.AFTER) == [a1, a2]

        c1 == c1
        c1 == cCopy
        c1 == cViaAdd
        c1.hashCode() == cCopy.hashCode()
        c1.hashCode() == cViaAdd.hashCode()
        c1 != cDiffBefore
        c1 != cDiffAfter
        c1 != null
        c1 != "other"

        c1.toString().contains("before=")
        c1.toString().contains("after=")

        when:
        c1.getBefore().add(b1)

        then:
        thrown(UnsupportedOperationException)

        when:
        c1.getAfter().add(a1)

        then:
        thrown(UnsupportedOperationException)
    }

    def "should handle empty container and null lists cleanly"() {
        when:
        def emptyBuilt = CustomAggregationPipelineEnrichers.builder().build()
        def nullLists = new CustomAggregationPipelineEnrichers(null, null)
        def cleared = CustomAggregationPipelineEnrichers.builder()
                .addBefore(enricher("b"))
                .withCustomAggregationPipelineEnrichers(null)
                .build()

        then:
        CustomAggregationPipelineEnrichers.EMPTY.isEmpty()
        emptyBuilt.isEmpty()
        nullLists.isEmpty()
        cleared.isEmpty()
        emptyBuilt == CustomAggregationPipelineEnrichers.EMPTY
        nullLists == CustomAggregationPipelineEnrichers.EMPTY
        cleared == CustomAggregationPipelineEnrichers.EMPTY
    }

    def "should validate null inputs and throw IllegalArgumentException"() {
        when:
        new CustomAggregationPipelineEnrichers([null], null)
        then:
        thrown(IllegalArgumentException)

        when:
        new CustomAggregationPipelineEnrichers(null, [null])
        then:
        thrown(IllegalArgumentException)

        when:
        CustomAggregationPipelineEnrichers.builder().addBefore(null)
        then:
        thrown(IllegalArgumentException)

        when:
        CustomAggregationPipelineEnrichers.builder().addAfter(null)
        then:
        thrown(IllegalArgumentException)

        when:
        CustomAggregationPipelineEnrichers.builder().add(null, enricher("x"))
        then:
        thrown(IllegalArgumentException)

        when:
        CustomAggregationPipelineEnrichers.EMPTY.getByPosition(null)
        then:
        thrown(IllegalArgumentException)

        when:
        CustomAggregationPipelineEnrichers.copyMap([(null): CustomAggregationPipelineEnrichers.EMPTY])
        then:
        thrown(IllegalArgumentException)

        when:
        CustomAggregationPipelineEnrichers.mergeMaps([(null): CustomAggregationPipelineEnrichers.EMPTY], [:])
        then:
        thrown(IllegalArgumentException)

        when:
        CustomAggregationPipelineEnrichers.mergeMaps([:], [(null): CustomAggregationPipelineEnrichers.EMPTY])
        then:
        thrown(IllegalArgumentException)
    }

    def "should merge containers and maps in order and omit empty entries"() {
        given:
        def b1 = enricher("b1")
        def b2 = enricher("b2")
        def a1 = enricher("a1")
        def a2 = enricher("a2")
        def first = CustomAggregationPipelineEnrichers.builder().addBefore(b1).addAfter(a1).build()
        def second = CustomAggregationPipelineEnrichers.builder().addBefore(b2).addAfter(a2).build()

        when:
        def merged = CustomAggregationPipelineEnrichers.merge(first, second)
        def mergedLeftNull = CustomAggregationPipelineEnrichers.merge(null, second)
        def mergedRightEmpty = CustomAggregationPipelineEnrichers.merge(first, CustomAggregationPipelineEnrichers.EMPTY)
        def mergedBothNull = CustomAggregationPipelineEnrichers.merge(null, null)

        def map1 = [
                (OlingoOperatorType.FILTER): first,
                (OlingoOperatorType.TOP)   : CustomAggregationPipelineEnrichers.EMPTY
        ]
        def map2 = [
                (OlingoOperatorType.FILTER): second,
                (OlingoOperatorType.SELECT): second
        ]
        def copiedMap = CustomAggregationPipelineEnrichers.copyMap(map1)
        def mergedMap = CustomAggregationPipelineEnrichers.mergeMaps(map1, map2)

        then:
        merged.getBefore() == [b1, b2]
        merged.getAfter() == [a1, a2]
        mergedLeftNull == second
        mergedRightEmpty == first
        mergedBothNull == CustomAggregationPipelineEnrichers.EMPTY

        copiedMap == [(OlingoOperatorType.FILTER): first]
        !copiedMap.containsKey(OlingoOperatorType.TOP)
        mergedMap.keySet() == [OlingoOperatorType.FILTER, OlingoOperatorType.SELECT] as Set
        mergedMap.get(OlingoOperatorType.FILTER) == merged
        mergedMap.get(OlingoOperatorType.SELECT) == second
        CustomAggregationPipelineEnrichers.copyMap(null).isEmpty()
        CustomAggregationPipelineEnrichers.mergeMaps(null, [:]).isEmpty()

        when:
        mergedMap.put(OlingoOperatorType.SKIP, first)

        then:
        thrown(UnsupportedOperationException)
    }
}
