package com.github.starnowski.jamolingo.core.operators.apply

import com.github.starnowski.jamolingo.core.AbstractSpecification
import com.github.starnowski.jamolingo.core.api.EdmPropertyMongoPathResolver
import com.github.starnowski.jamolingo.core.context.DefaultEdmMongoContextFacade
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType
import com.github.starnowski.jamolingo.core.operators.UsedNavigationProperty
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchLookupParser
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchOptions
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchParser
import com.github.starnowski.jamolingo.core.operators.search.SearchDocumentForQueryStringFactory
import com.mongodb.MongoClientSettings
import org.apache.olingo.commons.api.edm.Edm
import org.apache.olingo.server.api.OData
import org.apache.olingo.server.api.uri.UriInfo
import org.apache.olingo.server.api.uri.queryoption.ApplyItem
import org.apache.olingo.server.api.uri.queryoption.ApplyOption
import org.apache.olingo.server.api.uri.queryoption.search.SearchExpression
import org.apache.olingo.server.core.uri.parser.Parser
import org.bson.Document
import org.bson.UuidRepresentation
import org.bson.codecs.DocumentCodec
import org.bson.codecs.UuidCodecProvider
import org.bson.codecs.configuration.CodecRegistries
import org.bson.codecs.configuration.CodecRegistry
import org.bson.conversions.Bson
import org.bson.json.JsonWriterSettings
import spock.lang.Unroll
import java.util.stream.Collectors

class ODataApplyToMongoAggregationPipelineParserTest extends AbstractSpecification {

    def "should return empty stage list when applyOption is null"() {
        given:
        def parser = new ODataApplyToMongoAggregationPipelineParser()
        def mockFacade = Mock(EdmPropertyMongoPathResolver)

        when:
        def result = parser.parse(null, mockFacade)

        then:
        result != null
        result.stageObjects.isEmpty()
    }

    def "should return empty stage list when applyOption has no items"() {
        given:
        def parser = new ODataApplyToMongoAggregationPipelineParser()
        def mockApplyOption = Mock(ApplyOption)
        mockApplyOption.getApplyItems() >> []
        def mockFacade = Mock(EdmPropertyMongoPathResolver)

        when:
        def result = parser.parse(mockApplyOption, mockFacade)

        then:
        result != null
        result.stageObjects.isEmpty()
    }
    def "should return facet and related stages when applyOption has concat item"() {
        given:
        def parser = new ODataApplyToMongoAggregationPipelineParser()
        def mockApplyOption = Mock(ApplyOption)
        def mockConcatItem = Mock(org.apache.olingo.server.api.uri.queryoption.apply.Concat)
        def mockConcatOption1 = Mock(ApplyOption)
        def mockConcatOption2 = Mock(ApplyOption)
        def mockConcatItem1 = Mock(ApplyItem)
        def mockConcatItem2 = Mock(ApplyItem)
        
        mockConcatItem.getKind() >> ApplyItem.Kind.CONCAT
        mockConcatItem.getApplyOptions() >> [mockConcatOption1, mockConcatOption2]
        
        mockConcatOption1.getApplyItems() >> [mockConcatItem1]
        mockConcatOption2.getApplyItems() >> [mockConcatItem2]
        
        mockConcatItem1.getKind() >> ApplyItem.Kind.IDENTITY
        mockConcatItem2.getKind() >> ApplyItem.Kind.IDENTITY
        
        mockApplyOption.getApplyItems() >> [mockConcatItem]
        def mockFacade = Mock(EdmPropertyMongoPathResolver)

        when:
        def result = parser.parse(mockApplyOption, mockFacade)

        then:
        result != null
        result.stageObjects.size() == 4
        
        def facetDoc = result.stageObjects.get(0).get('$facet')
        facetDoc != null
        facetDoc.get('concat_0') == []
        facetDoc.get('concat_1') == []
        
        def projectDoc = result.stageObjects.get(1).get('$project')
        projectDoc != null
        projectDoc.get('_combinedResult') != null
        projectDoc.get('_combinedResult').get('$concatArrays') == ['$concat_0', '$concat_1']
        
        def unwindDoc = result.stageObjects.get(2).get('$unwind')
        unwindDoc == '$_combinedResult'
        
        def replaceRootDoc = result.stageObjects.get(3).get('$replaceRoot')
        replaceRootDoc.get('newRoot') == '$_combinedResult'

        and: "result object should contains results nested object with the right order"
        result.getOperatorType() == OlingoOperatorType.APPLY
        result.getFacetOperatorResults().isEmpty()
        result.getStageObjects() == result.getNestedOperatorResults().stream().flatMap(r -> r.getStageObjects().stream()).collect(Collectors.toList())

        and: "facet nested stage result should expose ordered facetOperatorResults matching \$facet document"
        def facetResult = result.getNestedOperatorResults()[0]
        new ArrayList<>(facetResult.getFacetOperatorResults().keySet()) == ['concat_0', 'concat_1']
        new ArrayList<>(facetDoc.keySet()) == new ArrayList<>(facetResult.getFacetOperatorResults().keySet())
        facetResult.getFacetOperatorResults().get('concat_0').size() == 1
        facetResult.getFacetOperatorResults().get('concat_1').size() == 1
        facetResult.getFacetOperatorResults().get('concat_0')[0] instanceof ApplyOperatorResult
        facetResult.getFacetOperatorResults().get('concat_1')[0] instanceof ApplyOperatorResult
        facetResult.getFacetOperatorResults().get('concat_0')[0] == facetResult.getNestedOperatorResults()[0]
        facetResult.getFacetOperatorResults().get('concat_1')[0] == facetResult.getNestedOperatorResults()[1]
        facetDoc.keySet().every { facetName ->
            facetDoc.get(facetName) == facetResult.getFacetOperatorResults().get(facetName).stream()
                    .flatMap(r -> r.getStageObjects().stream())
                    .collect(Collectors.toList())
        }
        result.getNestedOperatorResults()[1..3].every { it.getFacetOperatorResults().isEmpty() }
    }

    def "should return delegated stage when applyOption has search item"() {
        given:
        def mockSearchDelegate = Mock(ApplySearchToMongoPipelineParser)
        def parser = new ODataApplyToMongoAggregationPipelineParser(mockSearchDelegate)
        def mockApplyOption = Mock(ApplyOption)
        def mockSearchItem = Mock(org.apache.olingo.server.api.uri.queryoption.apply.Search)
        
        mockSearchItem.getKind() >> ApplyItem.Kind.SEARCH
        mockApplyOption.getApplyItems() >> [mockSearchItem]
        def mockFacade = Mock(EdmPropertyMongoPathResolver)

        def expectedStage = Mock(org.bson.conversions.Bson)
        def expectedResult = DefaultApplyOperatorResult.builder().withStageObjects([expectedStage]).build()

        when:
        def result = parser.parse(mockApplyOption, mockFacade)

        then:
        1 * mockSearchDelegate.parse({ SearchApplyItemContext ctx -> 
            ctx.isFirstApplyItem() && ctx.getSearch() == mockSearchItem 
        }) >> expectedResult
        
        
        result != null
        result.stageObjects.size() == 1
        result.stageObjects[0] == expectedStage

        and: "result object should contains results nested object with the right order"
        result.getStageObjects() == result.getNestedOperatorResults().stream().flatMap(r -> r.getStageObjects().stream()).collect(Collectors.toList())
    }

    def "should return delegated stage when applyOption has search item nested in groupby"() {
        given:
        def mockSearchDelegate = Mock(ApplySearchToMongoPipelineParser)
        def parser = new ODataApplyToMongoAggregationPipelineParser(mockSearchDelegate)
        def mockApplyOption = Mock(ApplyOption)
        def mockGroupByItem = Mock(org.apache.olingo.server.api.uri.queryoption.apply.GroupBy)
        def mockNestedApplyOption = Mock(ApplyOption)
        def mockSearchItem = Mock(org.apache.olingo.server.api.uri.queryoption.apply.Search)
        
        mockSearchItem.getKind() >> ApplyItem.Kind.SEARCH
        mockNestedApplyOption.getApplyItems() >> [mockSearchItem]
        mockGroupByItem.getKind() >> ApplyItem.Kind.GROUP_BY
        mockGroupByItem.getGroupByItems() >> []
        mockGroupByItem.getApplyOption() >> mockNestedApplyOption
        
        mockApplyOption.getApplyItems() >> [mockGroupByItem]
        def mockFacade = Mock(EdmPropertyMongoPathResolver)

        def expectedStage = Mock(org.bson.conversions.Bson)
        def expectedResult = DefaultApplyOperatorResult.builder().withStageObjects([expectedStage]).build()

        when:
        def result = parser.parse(mockApplyOption, mockFacade)

        then:
        1 * mockSearchDelegate.parse({ SearchApplyItemContext ctx -> 
            ctx.isFirstApplyItem() && ctx.getSearch() == mockSearchItem 
        }) >> expectedResult
        
        result != null
        result.stageObjects.size() == 3 // group, project, and the nested search stage
        result.stageObjects[2] == expectedStage

        and: "result object should contains results nested object with the right order"
        result.getStageObjects() == result.getNestedOperatorResults().stream().flatMap(r -> r.getStageObjects().stream()).collect(Collectors.toList())
    }

    def "should accumulate used properties and shape redefinition across multiple apply items"() {
        given:
        def parser = new ODataApplyToMongoAggregationPipelineParser()
        def mockApplyOption = Mock(ApplyOption)
        def mockFacade = Mock(EdmPropertyMongoPathResolver)

        def mockFilterItem = Mock(ApplyItem)
        mockFilterItem.getKind() >> ApplyItem.Kind.IDENTITY

        def mockSearchDelegate = Mock(ApplySearchToMongoPipelineParser)
        def parserWithSearch = new ODataApplyToMongoAggregationPipelineParser(mockSearchDelegate)
        
        def mockSearchItem1 = Mock(org.apache.olingo.server.api.uri.queryoption.apply.Search)
        mockSearchItem1.getKind() >> ApplyItem.Kind.SEARCH
        
        def mockSearchItem2 = Mock(org.apache.olingo.server.api.uri.queryoption.apply.Search)
        mockSearchItem2.getKind() >> ApplyItem.Kind.SEARCH
        
        mockApplyOption.getApplyItems() >> [mockSearchItem1, mockSearchItem2]

        def expectedStage1 = Mock(org.bson.conversions.Bson)
        def expectedResult1 = DefaultApplyOperatorResult.builder()
            .withStageObjects([expectedStage1])
            .withUsedMongoDocumentProperties(["prop1", "prop2"])
            .withDocumentShapeRedefined(false)
            .build()
            
        def expectedStage2 = Mock(org.bson.conversions.Bson)
        def expectedResult2 = DefaultApplyOperatorResult.builder()
            .withStageObjects([expectedStage2])
            .withUsedMongoDocumentProperties(["prop2", "prop3"])
            .withAddedMongoDocumentProperties(["newProp"])
            .withDocumentShapeRedefined(true)
            .build()

        when:
        def result = parserWithSearch.parse(mockApplyOption, mockFacade)

        then:
        1 * mockSearchDelegate.parse({ SearchApplyItemContext ctx -> ctx.getSearch() == mockSearchItem1 }) >> expectedResult1
        1 * mockSearchDelegate.parse({ SearchApplyItemContext ctx -> ctx.getSearch() == mockSearchItem2 }) >> expectedResult2
        
        result != null
        result.stageObjects.size() == 2
        result.stageObjects[0] == expectedStage1
        result.stageObjects[1] == expectedStage2
        result.usedMongoDocumentProperties == ["prop1", "prop2", "prop3"]
        result.addedMongoDocumentProperties == ["newProp"]
        result.documentShapeRedefined == true

        and: "result object should contains results nested object with the right order"
        result.getStageObjects() == result.getNestedOperatorResults().stream().flatMap(r -> r.getStageObjects().stream()).collect(Collectors.toList())
    }

    @Unroll
    def "should return expected aggregation pipeline stages for apply query #applyQuery"() {
        given:
        System.out.println("Testing apply: " + applyQuery)
        Edm edm = loadEmdProvider(edmFile)
        JsonWriterSettings settings = JsonWriterSettings.builder().build()
        CodecRegistry registry = CodecRegistries.fromRegistries(
                CodecRegistries.fromProviders(new UuidCodecProvider(UuidRepresentation.STANDARD)),
                MongoClientSettings.getDefaultCodecRegistry()
        )
        DocumentCodec codec = new DocumentCodec(registry)

        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri(entitySet, "\$apply=" + applyQuery, null, null)
        ODataApplyToMongoAggregationPipelineParser tested = new ODataApplyToMongoAggregationPipelineParser()

        when:
        def result = tested.parse(uriInfo.getApplyOption(), DefaultEdmMongoContextFacade.builder().build())

        then:
        result.getStageObjects().collect { Document.parse(it.toBsonDocument(Document.class, registry).toJson(settings)).toJson(settings, codec) } ==
                expectedStages.collect { Document.parse(it).toJson(settings, codec) }

        and: "result object should contains results nested object with the right order"
        result.getOperatorType() == OlingoOperatorType.APPLY
        result.getFacetOperatorResults().isEmpty()
        result.getStageObjects() == result.getNestedOperatorResults().stream().flatMap(r -> r.getStageObjects().stream()).collect(Collectors.toList())

        and: "facetOperatorResults should be populated only on \$facet nested stages and satisfy the flattening invariant"
        result.getNestedOperatorResults().every { nested ->
            if (nested.getStageObjects().size() == 1
                    && nested.getStageObjects()[0] instanceof Document
                    && ((Document) nested.getStageObjects()[0]).containsKey('$facet')) {
                Document facetDoc = (Document) ((Document) nested.getStageObjects()[0]).get('$facet')
                new ArrayList<>(facetDoc.keySet()) == new ArrayList<>(nested.getFacetOperatorResults().keySet()) &&
                        facetDoc.keySet().every { facetName ->
                            facetDoc.get(facetName) == nested.getFacetOperatorResults().get(facetName).stream()
                                    .flatMap(r -> r.getStageObjects().stream())
                                    .collect(Collectors.toList())
                        }
            } else {
                nested.getFacetOperatorResults().isEmpty()
            }
        }

        where:
        [edmFile, entitySet, applyQuery, expectedStages, expectedFields] << applyTestCases()
    }

    def "should return expected nestedOperatorResults and operator types for chained apply items"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", "\$apply=filter(index gt 1)/orderby(index desc)/skip(2)/top(5)/compute(index add 1 as nextIndex)/expand(children)", null, null)
        def parser = new ODataApplyToMongoAggregationPipelineParser()

        when:
        def result = parser.parse(uriInfo.getApplyOption(), DefaultEdmMongoContextFacade.builder().build())

        then:
        result.getOperatorType() == OlingoOperatorType.APPLY
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.FILTER,
                OlingoOperatorType.ORDERBY,
                OlingoOperatorType.SKIP,
                OlingoOperatorType.TOP,
                OlingoOperatorType.APPLY_ITEM,
                OlingoOperatorType.EXPAND
        ]
        result.getNestedOperatorResults()[4] instanceof ApplyNestedStageResult

        and: "result object should contains results nested object with the right order"
        result.getFacetOperatorResults().isEmpty()
        result.getNestedOperatorResults().every { it.getFacetOperatorResults().isEmpty() }
        result.getStageObjects() == result.getNestedOperatorResults().stream().flatMap(r -> r.getStageObjects().stream()).collect(Collectors.toList())
    }

    @Unroll
    def "should return expected nestedOperatorResults types for apply query #applyQuery"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", "\$apply=" + applyQuery, null, null)
        def parser = new ODataApplyToMongoAggregationPipelineParser()

        when:
        def result = parser.parse(uriInfo.getApplyOption(), DefaultEdmMongoContextFacade.builder().build())

        then:
        result.getOperatorType() == OlingoOperatorType.APPLY
        result.getNestedOperatorResults().collect { it.getOperatorType() } == expectedTypes

        and: "result object should contains results nested object with the right order"
        result.getStageObjects() == result.getNestedOperatorResults().stream().flatMap(r -> r.getStageObjects().stream()).collect(Collectors.toList())

        where:
        applyQuery                                                                          || expectedTypes
        "identity"                                                                          || []
        "aggregate(index with sum as total)"                                                || [OlingoOperatorType.APPLY_ITEM]
        "topcount(3,index)"                                                                 || [OlingoOperatorType.APPLY_ITEM]
        "groupby((categoryId),aggregate(index with sum as total))"                          || [OlingoOperatorType.APPLY_ITEM]
        "groupby((categoryId),aggregate(index with sum as total)/filter(index gt 0))"       || [OlingoOperatorType.APPLY_ITEM, OlingoOperatorType.APPLY]
        "concat(filter(index gt 1),filter(index lt 10))"                                    || [OlingoOperatorType.APPLY_ITEM, OlingoOperatorType.APPLY_ITEM, OlingoOperatorType.APPLY_ITEM, OlingoOperatorType.APPLY_ITEM]
    }

    def "should preserve branch ApplyOperatorResults inside concat facet nested stage result"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", "\$apply=concat(filter(index gt 1),orderby(index desc))", null, null)
        def parser = new ODataApplyToMongoAggregationPipelineParser()

        when:
        def result = parser.parse(uriInfo.getApplyOption(), DefaultEdmMongoContextFacade.builder().build())

        then:
        result.getOperatorType() == OlingoOperatorType.APPLY
        result.getFacetOperatorResults().isEmpty()
        result.getNestedOperatorResults().size() == 4
        result.getStageObjects() == result.getNestedOperatorResults().stream().flatMap(r -> r.getStageObjects().stream()).collect(Collectors.toList())

        def facetResult = result.getNestedOperatorResults()[0]
        facetResult.getOperatorType() == OlingoOperatorType.APPLY_ITEM
        facetResult.getNestedOperatorResults().size() == 2
        facetResult.getNestedOperatorResults().collect { it.getOperatorType() } == [OlingoOperatorType.APPLY, OlingoOperatorType.APPLY]
        facetResult.getNestedOperatorResults()[0].getNestedOperatorResults().collect { it.getOperatorType() } == [OlingoOperatorType.FILTER]
        facetResult.getNestedOperatorResults()[1].getNestedOperatorResults().collect { it.getOperatorType() } == [OlingoOperatorType.ORDERBY]

        def facetDoc = (Document) ((Document) facetResult.getStageObjects()[0]).get('$facet')
        new ArrayList<>(facetResult.getFacetOperatorResults().keySet()) == ["concat_0", "concat_1"]
        new ArrayList<>(facetDoc.keySet()) == new ArrayList<>(facetResult.getFacetOperatorResults().keySet())
        facetResult.getFacetOperatorResults().get("concat_0") == [facetResult.getNestedOperatorResults()[0]]
        facetResult.getFacetOperatorResults().get("concat_1") == [facetResult.getNestedOperatorResults()[1]]
        facetResult.getFacetOperatorResults().get("concat_0")[0] instanceof ApplyOperatorResult
        facetResult.getFacetOperatorResults().get("concat_1")[0] instanceof ApplyOperatorResult
        facetDoc.keySet().every { facetName ->
            facetDoc.get(facetName) == facetResult.getFacetOperatorResults().get(facetName).stream()
                    .flatMap(r -> r.getStageObjects().stream())
                    .collect(Collectors.toList())
        }
        result.getNestedOperatorResults()[1..3].every { it.getFacetOperatorResults().isEmpty() }
    }

    def "should populate facetOperatorResults for concat with identity branches"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", "\$apply=concat(identity,identity)", null, null)
        def parser = new ODataApplyToMongoAggregationPipelineParser()

        when:
        def result = parser.parse(uriInfo.getApplyOption(), DefaultEdmMongoContextFacade.builder().build())

        then:
        result.getOperatorType() == OlingoOperatorType.APPLY
        result.getFacetOperatorResults().isEmpty()
        result.getNestedOperatorResults().size() == 4

        def facetResult = result.getNestedOperatorResults()[0]
        def facetDoc = (Document) ((Document) facetResult.getStageObjects()[0]).get('$facet')
        new ArrayList<>(facetResult.getFacetOperatorResults().keySet()) == ["concat_0", "concat_1"]
        new ArrayList<>(facetDoc.keySet()) == new ArrayList<>(facetResult.getFacetOperatorResults().keySet())
        facetResult.getFacetOperatorResults().get("concat_0").size() == 1
        facetResult.getFacetOperatorResults().get("concat_1").size() == 1
        facetResult.getFacetOperatorResults().get("concat_0")[0] instanceof ApplyOperatorResult
        facetResult.getFacetOperatorResults().get("concat_1")[0] instanceof ApplyOperatorResult
        facetResult.getFacetOperatorResults().get("concat_0")[0].getStageObjects().isEmpty()
        facetResult.getFacetOperatorResults().get("concat_1")[0].getStageObjects().isEmpty()
        facetDoc.keySet().every { facetName ->
            facetDoc.get(facetName) == facetResult.getFacetOperatorResults().get(facetName).stream()
                    .flatMap(r -> r.getStageObjects().stream())
                    .collect(Collectors.toList())
        }
        result.getNestedOperatorResults()[1..3].every { it.getFacetOperatorResults().isEmpty() }
    }

    def "should populate facetOperatorResults for concat with multi-step branches"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", "\$apply=concat(groupby((categoryId),aggregate(index with sum as total))/filter(index gt 0),filter(index lt 10)/orderby(index desc))", null, null)
        def parser = new ODataApplyToMongoAggregationPipelineParser()

        when:
        def result = parser.parse(uriInfo.getApplyOption(), DefaultEdmMongoContextFacade.builder().build())

        then:
        result.getOperatorType() == OlingoOperatorType.APPLY
        result.getFacetOperatorResults().isEmpty()
        result.getNestedOperatorResults().size() == 4

        def facetResult = result.getNestedOperatorResults()[0]
        def facetDoc = (Document) ((Document) facetResult.getStageObjects()[0]).get('$facet')
        new ArrayList<>(facetResult.getFacetOperatorResults().keySet()) == ["concat_0", "concat_1"]
        new ArrayList<>(facetDoc.keySet()) == new ArrayList<>(facetResult.getFacetOperatorResults().keySet())

        def branch0 = facetResult.getFacetOperatorResults().get("concat_0")[0]
        def branch1 = facetResult.getFacetOperatorResults().get("concat_1")[0]
        branch0 instanceof ApplyOperatorResult
        branch1 instanceof ApplyOperatorResult
        branch0.getNestedOperatorResults().collect { it.getOperatorType() } == [OlingoOperatorType.APPLY_ITEM, OlingoOperatorType.FILTER]
        branch1.getNestedOperatorResults().collect { it.getOperatorType() } == [OlingoOperatorType.FILTER, OlingoOperatorType.ORDERBY]
        facetDoc.keySet().every { facetName ->
            facetDoc.get(facetName) == facetResult.getFacetOperatorResults().get(facetName).stream()
                    .flatMap(r -> r.getStageObjects().stream())
                    .collect(Collectors.toList())
        }
        result.getNestedOperatorResults()[1..3].every { it.getFacetOperatorResults().isEmpty() }
    }

    def "should populate facetOperatorResults for concat with navigation properties"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", "\$apply=concat(filter(category/name eq 'A'),filter(parent/index gt 1))", null, null)
        def parser = new ODataApplyToMongoAggregationPipelineParser()

        when:
        def result = parser.parse(uriInfo.getApplyOption(), DefaultEdmMongoContextFacade.builder().build())

        then:
        result.getOperatorType() == OlingoOperatorType.APPLY
        result.getFacetOperatorResults().isEmpty()
        result.getNestedOperatorResults().size() == 4

        def facetResult = result.getNestedOperatorResults()[0]
        def facetDoc = (Document) ((Document) facetResult.getStageObjects()[0]).get('$facet')
        new ArrayList<>(facetResult.getFacetOperatorResults().keySet()) == ["concat_0", "concat_1"]
        new ArrayList<>(facetDoc.keySet()) == new ArrayList<>(facetResult.getFacetOperatorResults().keySet())

        def branch0 = facetResult.getFacetOperatorResults().get("concat_0")[0]
        def branch1 = facetResult.getFacetOperatorResults().get("concat_1")[0]
        branch0 instanceof ApplyOperatorResult
        branch1 instanceof ApplyOperatorResult
        branch0.getUsedNavigationProperties().collect { it.getEdmPath() } == ["category"]
        branch1.getUsedNavigationProperties().collect { it.getEdmPath() } == ["parent"]
        facetDoc.keySet().every { facetName ->
            facetDoc.get(facetName) == facetResult.getFacetOperatorResults().get(facetName).stream()
                    .flatMap(r -> r.getStageObjects().stream())
                    .collect(Collectors.toList())
        }
        result.getNestedOperatorResults()[1..3].every { it.getFacetOperatorResults().isEmpty() }
    }

    def "should keep facetOperatorResults independent across chained concat items"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", "\$apply=concat(filter(index gt 1),filter(index lt 10))/concat(orderby(index asc),orderby(index desc))", null, null)
        def parser = new ODataApplyToMongoAggregationPipelineParser()

        when:
        def result = parser.parse(uriInfo.getApplyOption(), DefaultEdmMongoContextFacade.builder().build())

        then:
        result.getOperatorType() == OlingoOperatorType.APPLY
        result.getFacetOperatorResults().isEmpty()
        result.getNestedOperatorResults().size() == 8
        result.getStageObjects() == result.getNestedOperatorResults().stream().flatMap(r -> r.getStageObjects().stream()).collect(Collectors.toList())

        def firstFacetResult = result.getNestedOperatorResults()[0]
        def firstFacetDoc = (Document) ((Document) firstFacetResult.getStageObjects()[0]).get('$facet')
        new ArrayList<>(firstFacetResult.getFacetOperatorResults().keySet()) == ["concat_0", "concat_1"]
        new ArrayList<>(firstFacetDoc.keySet()) == new ArrayList<>(firstFacetResult.getFacetOperatorResults().keySet())
        firstFacetResult.getFacetOperatorResults().get("concat_0")[0].getNestedOperatorResults().collect { it.getOperatorType() } == [OlingoOperatorType.FILTER]
        firstFacetResult.getFacetOperatorResults().get("concat_1")[0].getNestedOperatorResults().collect { it.getOperatorType() } == [OlingoOperatorType.FILTER]
        firstFacetDoc.keySet().every { facetName ->
            firstFacetDoc.get(facetName) == firstFacetResult.getFacetOperatorResults().get(facetName).stream()
                    .flatMap(r -> r.getStageObjects().stream())
                    .collect(Collectors.toList())
        }

        def secondFacetResult = result.getNestedOperatorResults()[4]
        def secondFacetDoc = (Document) ((Document) secondFacetResult.getStageObjects()[0]).get('$facet')
        new ArrayList<>(secondFacetResult.getFacetOperatorResults().keySet()) == ["concat_0", "concat_1"]
        new ArrayList<>(secondFacetDoc.keySet()) == new ArrayList<>(secondFacetResult.getFacetOperatorResults().keySet())
        secondFacetResult.getFacetOperatorResults().get("concat_0")[0].getNestedOperatorResults().collect { it.getOperatorType() } == [OlingoOperatorType.ORDERBY]
        secondFacetResult.getFacetOperatorResults().get("concat_1")[0].getNestedOperatorResults().collect { it.getOperatorType() } == [OlingoOperatorType.ORDERBY]
        secondFacetDoc.keySet().every { facetName ->
            secondFacetDoc.get(facetName) == secondFacetResult.getFacetOperatorResults().get(facetName).stream()
                    .flatMap(r -> r.getStageObjects().stream())
                    .collect(Collectors.toList())
        }

        firstFacetResult.getFacetOperatorResults() != secondFacetResult.getFacetOperatorResults()
        result.getNestedOperatorResults()[1..3].every { it.getFacetOperatorResults().isEmpty() }
        result.getNestedOperatorResults()[5..7].every { it.getFacetOperatorResults().isEmpty() }
    }

    def "should return SEARCH nested operator result when search item uses ODataApplyToMongoAtlasSearchPipelineParser"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$apply=search(database)", null, null)
        def atlasSearchParser = new ODataSearchToMongoAtlasSearchParser(new SearchDocumentForQueryStringFactory() {
            @Override
            Bson build(SearchExpression searchExpression, SearchDocumentForQueryStringFactory.QueryStringParsingResult queryStringParsingResult, ODataSearchToMongoAtlasSearchOptions options) {
                return new Document("index", "default")
                        .append("queryString", new Document("query", queryStringParsingResult.getQuery()).append("path", ["name"]))
            }
        })
        def parser = new ODataApplyToMongoAggregationPipelineParser(
                new ODataApplyToMongoAtlasSearchPipelineParser(atlasSearchParser)
        )

        when:
        def result = parser.parse(uriInfo.getApplyOption(), DefaultEdmMongoContextFacade.builder().build())

        then:
        result.getOperatorType() == OlingoOperatorType.APPLY
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [OlingoOperatorType.SEARCH]

        and: "result object should contains results nested object with the right order"
        result.getStageObjects() == result.getNestedOperatorResults().stream().flatMap(r -> r.getStageObjects().stream()).collect(Collectors.toList())
    }

    @Unroll
    def "should parse \$apply=search(#searchExpr) matching ODataSearchToMongoAtlasSearchParser"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$apply=search(" + searchExpr + ")", null, null)
        def factory = new SearchDocumentForQueryStringFactory() {
            @Override
            Bson build(SearchExpression searchExpression, SearchDocumentForQueryStringFactory.QueryStringParsingResult queryStringParsingResult, ODataSearchToMongoAtlasSearchOptions options) {
                return new Document("index", "atlas_search_index")
                        .append("queryString", new Document("query", queryStringParsingResult.getQuery()).append("defaultPath", "plainString"))
            }
        }
        def primaryParser = new ODataSearchToMongoAtlasSearchParser(factory)
        def searchItem = (org.apache.olingo.server.api.uri.queryoption.apply.Search) uriInfo.getApplyOption().getApplyItems()[0]
        def expectedStages = primaryParser.parse(searchItem.getSearchOption()).getStageObjects()
        def parser = new ODataApplyToMongoAggregationPipelineParser(
                new ODataApplyToMongoAtlasSearchPipelineParser(primaryParser)
        )

        when:
        def result = parser.parse(uriInfo.getApplyOption(), DefaultEdmMongoContextFacade.builder().build())

        then:
        result.getOperatorType() == OlingoOperatorType.APPLY
        result.getStageObjects() == expectedStages
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [OlingoOperatorType.SEARCH]

        where:
        searchExpr << [
                "database",
                "search",
                "database AND search",
                "database OR \"only search\""
        ]
    }

    @Unroll
    def "should parse \$apply with transformations after search: #applyQuery"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$apply=" + applyQuery, null, null)
        def factory = new SearchDocumentForQueryStringFactory() {
            @Override
            Bson build(SearchExpression searchExpression, SearchDocumentForQueryStringFactory.QueryStringParsingResult queryStringParsingResult, ODataSearchToMongoAtlasSearchOptions options) {
                return new Document("index", "atlas_search_index")
                        .append("queryString", new Document("query", queryStringParsingResult.getQuery()).append("defaultPath", "plainString"))
            }
        }
        def parser = new ODataApplyToMongoAggregationPipelineParser(
                new ODataApplyToMongoAtlasSearchPipelineParser(new ODataSearchToMongoAtlasSearchParser(factory))
        )

        when:
        def result = parser.parse(uriInfo.getApplyOption(), DefaultEdmMongoContextFacade.builder().build())

        then:
        result.getOperatorType() == OlingoOperatorType.APPLY
        result.getNestedOperatorResults().collect { it.getOperatorType() } == expectedNestedTypes
        ((Document) result.getStageObjects()[0]).containsKey('$search')
        result.getStageObjects() == result.getNestedOperatorResults().stream().flatMap(r -> r.getStageObjects().stream()).collect(Collectors.toList())

        where:
        applyQuery                                            | expectedNestedTypes
        "search(search)/filter(plainString eq 'only search')" | [OlingoOperatorType.SEARCH, OlingoOperatorType.FILTER]
        "search(search)/groupby((plainString))"               | [OlingoOperatorType.SEARCH, OlingoOperatorType.APPLY_ITEM]
    }

    def "should parse \$apply=filter(...)/search(...) using lookup search parser when search is not first item"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$apply=filter(contains(plainString,'search'))/search(database)", null, null)
        def factory = new SearchDocumentForQueryStringFactory() {
            @Override
            Bson build(SearchExpression searchExpression, SearchDocumentForQueryStringFactory.QueryStringParsingResult queryStringParsingResult, ODataSearchToMongoAtlasSearchOptions options) {
                return new Document("index", "atlas_search_index")
                        .append("queryString", new Document("query", queryStringParsingResult.getQuery()).append("defaultPath", "plainString"))
            }
        }
        def primaryParser = new ODataSearchToMongoAtlasSearchParser(factory)
        def lookupParser = ODataSearchToMongoAtlasSearchLookupParser.builder()
                .withCollectionName("Items")
                .withAsPropertyName("metaResult")
                .withSearchDocumentFactory(factory)
                .build()
        def parser = new ODataApplyToMongoAggregationPipelineParser(
                new ODataApplyToMongoAtlasSearchPipelineParser(primaryParser, lookupParser)
        )

        when:
        def result = parser.parse(uriInfo.getApplyOption(), DefaultEdmMongoContextFacade.builder().build())

        then:
        result.getOperatorType() == OlingoOperatorType.APPLY
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [
                OlingoOperatorType.FILTER,
                OlingoOperatorType.SEARCH
        ]
        result.getStageObjects().size() == 3
        ((Document) result.getStageObjects()[0]).containsKey('$match')
        ((Document) result.getStageObjects()[1]).containsKey('$lookup')
        ((Document) result.getStageObjects()[2]).containsKey('$match')
    }

    def "should throw UnsupportedOperationException when \$apply=search(...) is parsed without search delegate"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$apply=search(database)", null, null)
        def parser = new ODataApplyToMongoAggregationPipelineParser()

        when:
        parser.parse(uriInfo.getApplyOption(), DefaultEdmMongoContextFacade.builder().build())

        then:
        thrown(UnsupportedOperationException)
    }

    def "should throw IllegalArgumentException when \$apply=filter(...)/search(...) is parsed without lookup search parser"() {
        given:
        Edm edm = loadEmdProvider("edm/edm6_filter_main.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("examples2", "\$apply=filter(contains(plainString,'search'))/search(database)", null, null)
        def factory = new SearchDocumentForQueryStringFactory() {
            @Override
            Bson build(SearchExpression searchExpression, SearchDocumentForQueryStringFactory.QueryStringParsingResult queryStringParsingResult, ODataSearchToMongoAtlasSearchOptions options) {
                return new Document("index", "atlas_search_index")
                        .append("queryString", new Document("query", queryStringParsingResult.getQuery()).append("defaultPath", "plainString"))
            }
        }
        def parser = new ODataApplyToMongoAggregationPipelineParser(
                new ODataApplyToMongoAtlasSearchPipelineParser(new ODataSearchToMongoAtlasSearchParser(factory))
        )

        when:
        parser.parse(uriInfo.getApplyOption(), DefaultEdmMongoContextFacade.builder().build())

        then:
        thrown(IllegalArgumentException)
    }

    @Unroll
    def "should return expected used MongoDB properties for apply query #applyQuery"() {
        given:
        System.out.println("Testing apply: " + applyQuery)
        Edm edm = loadEmdProvider(edmFile)
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri(entitySet, "\$apply=" + applyQuery, null, null)
        ODataApplyToMongoAggregationPipelineParser tested = new ODataApplyToMongoAggregationPipelineParser()

        when:
        def result = tested.parse(uriInfo.getApplyOption(), DefaultEdmMongoContextFacade.builder().build())

        then:
        new HashSet<>(result.getUsedMongoDocumentProperties()) == new HashSet<>(expectedFields as List)

        where:
        [edmFile, entitySet, applyQuery, expectedStages, expectedFields] << applyTestCases()
    }

    static applyTestCases() {
        [
                [
                        "edm/edm6_filter_main.xml",
                        "examples2",
                        "filter(plainString eq 'eOMtThyhVNLWUZNRcBaQKxI')",
                        ["""{"\$match": {"\$and": [{"plainString": "eOMtThyhVNLWUZNRcBaQKxI"}]}}"""],
                        ["plainString"]
                ],
                [
                        "edm/edm6_filter_main.xml",
                        "examples2",
                        "filter(plainString eq 'Some text')",
                        ["""{"\$match": {"\$and": [{"plainString": "Some text"}]}}"""],
                        ["plainString"]
                ],
                [
                        "edm/edm6_filter_main.xml",
                        "examples2",
                        "identity",
                        [],
                        []
                ],
                [
                        "edm/edm6_filter_main.xml",
                        "examples2",
                        "groupby((plainString))",
                        [
                                """{"\$group": {"_id": {"plainString": "\$plainString"}}}""",
                                """{"\$project": {"_id": 0, "plainString": "\$_id.plainString"}}"""
                        ],
                        ["plainString"]
                ],
                [
                        "edm/edm6_filter_main.xml",
                        "examples2",
                        "orderby(smallInteger,plainString)/top(2)",
                        [
                                """{"\$sort": {"smallInteger": 1, "plainString": 1}}""",
                                """{"\$limit": 2}"""
                        ],
                        ["smallInteger", "plainString"]
                ],
                [
                        "edm/edm6_filter_main.xml",
                        "examples2",
                        "orderby(smallInteger desc,plainString)/top(1)",
                        [
                                """{"\$sort": {"smallInteger": -1, "plainString": 1}}""",
                                """{"\$limit": 1}"""
                        ],
                        ["smallInteger", "plainString"]
                ],
                [
                        "edm/edm6_filter_main.xml",
                        "examples2",
                        "orderby(smallInteger,plainString)/skip(1)/top(1)",
                        [
                                """{"\$sort": {"smallInteger": 1, "plainString": 1}}""",
                                """{"\$skip": 1}""",
                                """{"\$limit": 1}"""
                        ],
                        ["smallInteger", "plainString"]
                ],
                [
                        "edm/edm6_filter_main.xml",
                        "examples2",
                        "filter(plainString eq 'Mario')/groupby((plainString))",
                        [
                                """{"\$match": {"\$and": [{"plainString": "Mario"}]}}""",
                                """{"\$group": {"_id": {"plainString": "\$plainString"}}}""",
                                """{"\$project": {"_id": 0, "plainString": "\$_id.plainString"}}"""
                        ],
                        ["plainString"]
                ],
                [
                        "edm/edm6_filter_main.xml",
                        "examples2",
                        "filter(plainString eq 'Poem')/groupby((plainString,smallInteger))",
                        [
                                """{"\$match": {"\$and": [{"plainString": "Poem"}]}}""",
                                """{"\$group": {"_id": {"plainString": "\$plainString", "smallInteger": "\$smallInteger"}}}""",
                                """{"\$project": {"_id": 0, "plainString": "\$_id.plainString", "smallInteger": "\$_id.smallInteger"}}"""
                        ],
                        ["plainString", "smallInteger"]
                ],
                [
                        "edm/edm6_filter_main.xml",
                        "examples2",
                        "topcount(2,smallInteger)",
                        [
                                """{"\$sort": {"smallInteger": -1}}""",
                                """{"\$limit": 2}"""
                        ],
                        ["smallInteger"]
                ],
                [
                        "edm/edm6_filter_main.xml",
                        "examples2",
                        "bottomcount(2,smallInteger)",
                        [
                                """{"\$sort": {"smallInteger": 1}}""",
                                """{"\$limit": 2}"""
                        ],
                        ["smallInteger"]
                ],
                [
                        "edm/edm8_apply_aggregate.xml",
                        "examples2",
                        "topsum(800,genericInteger)",
                        [
                                """{"\$sort": {"genericInteger": -1}}""",
                                """{"\$setWindowFields": {"sortBy": {"genericInteger": -1}, "output": {"__jamolingo_cumsum": {"\$sum": "\$genericInteger", "window": {"documents": ["unbounded", "current"]}}}}}""",
                                """{"\$match": {"__jamolingo_cumsum": {"\$lte": 800.0}}}""",
                                """{"\$unset": "__jamolingo_cumsum"}"""
                        ],
                        ["genericInteger"]
                ],
                [
                        "edm/edm8_apply_aggregate.xml",
                        "examples2",
                        "bottomsum(160,genericInteger)",
                        [
                                """{"\$sort": {"genericInteger": 1}}""",
                                """{"\$setWindowFields": {"sortBy": {"genericInteger": 1}, "output": {"__jamolingo_cumsum": {"\$sum": "\$genericInteger", "window": {"documents": ["unbounded", "current"]}}}}}""",
                                """{"\$match": {"__jamolingo_cumsum": {"\$lte": 160.0}}}""",
                                """{"\$unset": "__jamolingo_cumsum"}"""
                        ],
                        ["genericInteger"]
                ],
                [
                        "edm/edm8_apply_aggregate.xml",
                        "examples2",
                        "toppercent(50,genericInteger)",
                        [
                                """{"\$sort": {"genericInteger": -1}}""",
                                """{"\$setWindowFields": {"sortBy": {"genericInteger": -1}, "output": {"__jamolingo_totalsum": {"\$sum": "\$genericInteger", "window": {"documents": ["unbounded", "unbounded"]}}, "__jamolingo_cumsum": {"\$sum": "\$genericInteger", "window": {"documents": ["unbounded", "current"]}}}}}""",
                                """{"\$match": {"\$expr": {"\$lte": ["\$__jamolingo_cumsum", {"\$multiply": ["\$__jamolingo_totalsum", 0.5]}]}}}""",
                                """{"\$unset": ["__jamolingo_totalsum", "__jamolingo_cumsum"]}"""
                        ],
                        ["genericInteger"]
                ],
                [
                        "edm/edm8_apply_aggregate.xml",
                        "examples2",
                        "bottompercent(15,genericInteger)",
                        [
                                """{"\$sort": {"genericInteger": 1}}""",
                                """{"\$setWindowFields": {"sortBy": {"genericInteger": 1}, "output": {"__jamolingo_totalsum": {"\$sum": "\$genericInteger", "window": {"documents": ["unbounded", "unbounded"]}}, "__jamolingo_cumsum": {"\$sum": "\$genericInteger", "window": {"documents": ["unbounded", "current"]}}}}}""",
                                """{"\$match": {"\$expr": {"\$lte": ["\$__jamolingo_cumsum", {"\$multiply": ["\$__jamolingo_totalsum", 0.15]}]}}}""",
                                """{"\$unset": ["__jamolingo_totalsum", "__jamolingo_cumsum"]}"""
                        ],
                        ["genericInteger"]
                ],
                [
                        "edm/edm8_apply_aggregate.xml",
                        "examples2",
                        "aggregate(\$count as totalCount)",
                        [
                                """{"\$group": {"_id": null, "totalCount": {"\$sum": 1}}}""",
                                """{"\$project": {"_id": 0, "totalCount": 1}}"""
                        ],
                        []
                ],
                [
                        "edm/edm8_apply_aggregate.xml",
                        "examples2",
                        "groupby((plainString2),aggregate(genericInteger with sum as genericIntegerSum))",
                        [
                                """{"\$group": {"_id": {"plainString2": "\$plainString2"}, "genericIntegerSum": {"\$sum": "\$genericInteger"}}}""",
                                """{"\$project": {"_id": 0, "plainString2": "\$_id.plainString2", "genericIntegerSum": 1}}"""
                        ],
                        ["plainString2", "genericInteger"]
                ],
                [
                        "edm/edm8_apply_aggregate.xml",
                        "examples2",
                        "groupby((plainString2),aggregate(genericInteger with max as genericIntegerMax))",
                        [
                                """{"\$group": {"_id": {"plainString2": "\$plainString2"}, "genericIntegerMax": {"\$max": "\$genericInteger"}}}""",
                                """{"\$project": {"_id": 0, "plainString2": "\$_id.plainString2", "genericIntegerMax": 1}}"""
                        ],
                        ["plainString2", "genericInteger"]
                ],
                [
                        "edm/edm8_apply_aggregate.xml",
                        "examples2",
                        "groupby((plainString2),aggregate(genericInteger with min as genericIntegerMin))",
                        [
                                """{"\$group": {"_id": {"plainString2": "\$plainString2"}, "genericIntegerMin": {"\$min": "\$genericInteger"}}}""",
                                """{"\$project": {"_id": 0, "plainString2": "\$_id.plainString2", "genericIntegerMin": 1}}"""
                        ],
                        ["plainString2", "genericInteger"]
                ],
                [
                        "edm/edm8_apply_aggregate.xml",
                        "examples2",
                        "groupby((plainString2),aggregate(genericInteger with average as genericIntegerAvg))",
                        [
                                """{"\$group": {"_id": {"plainString2": "\$plainString2"}, "genericIntegerAvg": {"\$avg": "\$genericInteger"}}}""",
                                """{"\$project": {"_id": 0, "plainString2": "\$_id.plainString2", "genericIntegerAvg": 1}}"""
                        ],
                        ["plainString2", "genericInteger"]
                ],
                [
                        "edm/edm8_apply_aggregate.xml",
                        "examples2",
                        "groupby((plainString2),aggregate(smallInteger1 with countdistinct as smallInteger1Countdistinct))",
                        [
                                """{"\$group": {"_id": {"plainString2": "\$plainString2"}, "smallInteger1Countdistinct_distinctArray": {"\$addToSet": "\$smallInteger1"}}}""",
                                """{"\$project": {"_id": 0, "plainString2": "\$_id.plainString2", "smallInteger1Countdistinct": {"\$size": "\$smallInteger1Countdistinct_distinctArray"}}}"""
                        ],
                        ["plainString2", "smallInteger1"]
                ],
                [
                        "edm/edm8_apply_aggregate.xml",
                        "examples2",
                        "groupby((plainString2),aggregate(\$count as plainString2Count))",
                        [
                                """{"\$group": {"_id": {"plainString2": "\$plainString2"}, "plainString2Count": {"\$sum": 1}}}""",
                                """{"\$project": {"_id": 0, "plainString2": "\$_id.plainString2", "plainString2Count": 1}}"""
                        ],
                        ["plainString2"]
                ],
                [
                        "edm/edm8_apply_aggregate.xml",
                        "examples2",
                        "groupby((plainString2),aggregate(genericInteger with average as genericIntegerAvg,smallInteger1 with countdistinct as smallInteger1Countdistinct))",
                        [
                                """{"\$group": {"_id": {"plainString2": "\$plainString2"}, "genericIntegerAvg": {"\$avg": "\$genericInteger"}, "smallInteger1Countdistinct_distinctArray": {"\$addToSet": "\$smallInteger1"}}}""",
                                """{"\$project": {"_id": 0, "plainString2": "\$_id.plainString2", "genericIntegerAvg": 1, "smallInteger1Countdistinct": {"\$size": "\$smallInteger1Countdistinct_distinctArray"}}}"""
                        ],
                        ["plainString2", "genericInteger", "smallInteger1"]
                ],
                [
                        "edm/edm8_apply_aggregate.xml",
                        "examples2",
                        "compute(genericInteger add 10 as genericIntegerPlus10)",
                        [
                                """{"\$addFields": {"genericIntegerPlus10": {"\$add": ["\$genericInteger", 10]}}}"""
                        ],
                        ["genericInteger"]
                ],
                [
                        "edm/edm8_apply_aggregate.xml",
                        "examples2",
                        "compute(genericInteger mul 2 add 5 as calcValue)",
                        [
                                """{"\$addFields": {"calcValue": {"\$add": [{"\$multiply": ["\$genericInteger", 2]}, 5]}}}"""
                        ],
                        ["genericInteger"]
                ],
                [
                        "edm/edm8_apply_aggregate.xml",
                        "examples2",
                        "filter(plainString2 eq 'Electronics')/compute(genericInteger sub 5 as calcValue)/groupby((plainString2),aggregate(calcValue with sum as calcValueSum))",
                        [
                                """{"\$match": {"\$and": [{"plainString2": "Electronics"}]}}""",
                                """{"\$addFields": {"calcValue": {"\$subtract": ["\$genericInteger", 5]}}}""",
                                """{"\$group": {"_id": {"plainString2": "\$plainString2"}, "calcValueSum": {"\$sum": "\$calcValue"}}}""",
                                """{"\$project": {"_id": 0, "plainString2": "\$_id.plainString2", "calcValueSum": 1}}"""
                        ],
                        ["plainString2", "genericInteger", "calcValue"]
                ],
                [
                        "edm/edm8_apply_aggregate.xml",
                        "examples2",
                        "concat(filter(plainString1 eq 'Laptop'),filter(plainString1 eq 'Tablet'))",
                        [
                                """{"\$facet": {"concat_0": [{"\$match": {"\$and": [{"plainString1": "Laptop"}]}}], "concat_1": [{"\$match": {"\$and": [{"plainString1": "Tablet"}]}}]}}""",
                                """{"\$project": {"_combinedResult": {"\$concatArrays": ["\$concat_0", "\$concat_1"]}}}""",
                                """{"\$unwind": "\$_combinedResult"}""",
                                """{"\$replaceRoot": {"newRoot": "\$_combinedResult"}}"""
                        ],
                        ["plainString1"]
                ],
                [
                        "edm/edm8_apply_aggregate.xml",
                        "examples2",
                        "concat(filter(plainString1 eq 'Laptop'),groupby((plainString2),aggregate(genericInteger with sum as calcValueSum)))",
                        [
                                """{"\$facet": {"concat_0": [{"\$match": {"\$and": [{"plainString1": "Laptop"}]}}], "concat_1": [{"\$group": {"_id": {"plainString2": "\$plainString2"}, "calcValueSum": {"\$sum": "\$genericInteger"}}}, {"\$project": {"_id": 0, "plainString2": "\$_id.plainString2", "calcValueSum": 1}}]}}""",
                                """{"\$project": {"_combinedResult": {"\$concatArrays": ["\$concat_0", "\$concat_1"]}}}""",
                                """{"\$unwind": "\$_combinedResult"}""",
                                """{"\$replaceRoot": {"newRoot": "\$_combinedResult"}}"""
                        ],
                        ["plainString1", "plainString2", "genericInteger"]
                ],
                [
                        "edm/edm_tree.xml",
                        "treeType1s",
                        "expand(children,expand(treeType2s))",
                        [
                                """{"\$lookup": {"from": "MyService.TreeType1", "localField": "_id", "foreignField": "parentId", "pipeline": [{"\$lookup": {"from": "MyService.TreeType2", "localField": "_id", "foreignField": "treeType1Id", "as": "treeType2s"}}], "as": "children"}}"""
                        ],
                        ["_id"]
                ],
                [
                        "edm/edm_tree.xml",
                        "treeType1s",
                        "expand(treeType2s)",
                        [
                                """{"\$lookup": {"from": "MyService.TreeType2", "localField": "_id", "foreignField": "treeType1Id", "as": "treeType2s"}}"""
                        ],
                        ["_id"]
                ],
                [
                        "edm/edm_tree.xml",
                        "treeType1s",
                        "expand(treeType2s,filter(index gt 5))",
                        [
                                """{"\$lookup": {"from": "MyService.TreeType2", "localField": "_id", "foreignField": "treeType1Id", "pipeline": [{"\$match": {"\$and": [{"index": {"\$gt": 5}}]}}], "as": "treeType2s"}}"""
                        ],
                        ["_id"]
                ]
                ,
                [
                        "edm/edm_tree.xml",
                        "treeType1s",
                        "expand(parent)",
                        [
                                """{"\$lookup":{"from":"MyService.TreeType1","localField":"parentId","foreignField":"_id","as":"parent"}}""",
                                """{"\$unwind":{"path":"\$parent","preserveNullAndEmptyArrays":true}}"""
                        ],
                        ["parentId"]
                ]
        ]
    }

    @Unroll
    def "should return expected stages, used properties, and used navigation properties for apply query with navigation properties: #applyQuery"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        JsonWriterSettings settings = JsonWriterSettings.builder().build()
        CodecRegistry registry = CodecRegistries.fromRegistries(
                CodecRegistries.fromProviders(new UuidCodecProvider(UuidRepresentation.STANDARD)),
                MongoClientSettings.getDefaultCodecRegistry()
        )
        DocumentCodec codec = new DocumentCodec(registry)

        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri(entitySet, "\$apply=" + applyQuery, null, null)
        ODataApplyToMongoAggregationPipelineParser tested = new ODataApplyToMongoAggregationPipelineParser()

        when:
        def result = tested.parse(uriInfo.getApplyOption(), DefaultEdmMongoContextFacade.builder().build())

        then:
        result.getStageObjects().collect { Document.parse(it.toBsonDocument(Document.class, registry).toJson(settings)).toJson(settings, codec) } ==
                expectedStages.collect { Document.parse(it).toJson(settings, codec) }
        new HashSet<>(result.getUsedMongoDocumentProperties()) == new HashSet<>(expectedFields as List)
        result.getUsedNavigationProperties() == expectedNavProps
        result.getFacetOperatorResults().isEmpty()
        result.getNestedOperatorResults().every { nested ->
            if (nested.getStageObjects().size() == 1
                    && nested.getStageObjects()[0] instanceof Document
                    && ((Document) nested.getStageObjects()[0]).containsKey('$facet')) {
                Document facetDoc = (Document) ((Document) nested.getStageObjects()[0]).get('$facet')
                new ArrayList<>(facetDoc.keySet()) == new ArrayList<>(nested.getFacetOperatorResults().keySet()) &&
                        facetDoc.keySet().every { facetName ->
                            facetDoc.get(facetName) == nested.getFacetOperatorResults().get(facetName).stream()
                                    .flatMap(r -> r.getStageObjects().stream())
                                    .collect(Collectors.toList())
                        }
            } else {
                nested.getFacetOperatorResults().isEmpty()
            }
        }

        where:
        [entitySet, applyQuery, expectedStages, expectedFields, expectedNavProps] << applyNavigationTestCases()
    }

    static applyNavigationTestCases() {
        def categoryNav = UsedNavigationProperty.builder()
                .withEdmPath("category")
                .withMongoPath("category")
                .withEdmPropertyName("category")
                .withEdmEntityFullName("MyService.Category")
                .withCollection(false)
                .withLocalKeyProperty("categoryId")
                .withForeignKeyProperty("_id")
                .build()
        def parentNav = UsedNavigationProperty.builder()
                .withEdmPath("parent")
                .withMongoPath("parent")
                .withEdmPropertyName("parent")
                .withEdmEntityFullName("MyService.TreeType1")
                .withCollection(false)
                .withLocalKeyProperty("parentId")
                .withForeignKeyProperty("_id")
                .build()
        def parentCategoryNav = UsedNavigationProperty.builder()
                .withEdmPath("parent/category")
                .withMongoPath("parent.category")
                .withEdmPropertyName("category")
                .withEdmEntityFullName("MyService.Category")
                .withCollection(false)
                .withLocalKeyProperty("categoryId")
                .withForeignKeyProperty("_id")
                .build()
        def childrenNav = UsedNavigationProperty.builder()
                .withEdmPath("children")
                .withMongoPath("children")
                .withEdmPropertyName("children")
                .withEdmEntityFullName("MyService.TreeType1")
                .withCollection(true)
                .withLocalKeyProperty("_id")
                .withForeignKeyProperty("parentId")
                .build()
        def childrenCategoryNav = UsedNavigationProperty.builder()
                .withEdmPath("children/category")
                .withMongoPath("children.category")
                .withEdmPropertyName("category")
                .withEdmEntityFullName("MyService.Category")
                .withCollection(false)
                .withLocalKeyProperty("categoryId")
                .withForeignKeyProperty("_id")
                .build()
        def treeType2sNav = UsedNavigationProperty.builder()
                .withEdmPath("treeType2s")
                .withMongoPath("treeType2s")
                .withEdmPropertyName("treeType2s")
                .withEdmEntityFullName("MyService.TreeType2")
                .withCollection(true)
                .withLocalKeyProperty("_id")
                .withForeignKeyProperty("treeType1Id")
                .build()
        def childrenTreeType2sNav = UsedNavigationProperty.builder()
                .withEdmPath("children/treeType2s")
                .withMongoPath("children.treeType2s")
                .withEdmPropertyName("treeType2s")
                .withEdmEntityFullName("MyService.TreeType2")
                .withCollection(true)
                .withLocalKeyProperty("_id")
                .withForeignKeyProperty("treeType1Id")
                .build()

        [
                [
                        "treeType1s",
                        "filter(category/name eq 'Electronics')",
                        ["""{"\$match": {"\$and": [{"category.name": "Electronics"}]}}"""],
                        ["category.name"],
                        [categoryNav]
                ],
                [
                        "treeType1s",
                        "filter(children/any(c:c/category/name eq 'Books'))",
                        ["""{"\$match": {"\$and": [{"children": {"\$elemMatch": {"category.name": "Books"}}}]}}"""],
                        ["children.category.name"],
                        [childrenNav, childrenCategoryNav]
                ],
                [
                        "treeType1s",
                        "groupby((parent/category/name),aggregate(category/name with countdistinct as distinctCat))",
                        [
                                """{"\$group": {"_id": {"parent.category.name": "\$parent.category.name"}, "distinctCat_distinctArray": {"\$addToSet": "\$category.name"}}}""",
                                """{"\$project": {"_id": 0, "parent.category.name": "\$_id.parent.category.name", "distinctCat": {"\$size": "\$distinctCat_distinctArray"}}}"""
                        ],
                        ["parent.category.name", "category.name"],
                        [parentNav, parentCategoryNav, categoryNav]
                ],
                [
                        "treeType1s",
                        "aggregate(parent/index with sum as parentIndexSum)",
                        [
                                """{"\$group": {"_id": null, "parentIndexSum": {"\$sum": "\$parent.index"}}}""",
                                """{"\$project": {"_id": 0, "parentIndexSum": 1}}"""
                        ],
                        ["parent.index"],
                        [parentNav]
                ],
                [
                        "treeType1s",
                        "aggregate(children(index with sum as totalChildIndex))",
                        [
                                """{"\$group": {"_id": null, "totalChildIndex": {"\$sum": "\$children.index"}}}""",
                                """{"\$project": {"_id": 0, "totalChildIndex": 1}}"""
                        ],
                        ["children.index"],
                        [childrenNav]
                ],
                [
                        "treeType1s",
                        "aggregate(children/\$count as childrenCount)",
                        [
                                """{"\$group": {"_id": null, "childrenCount": {"\$sum": {"\$size": {"\$ifNull": ["\$children", []]}}}}}""",
                                """{"\$project": {"_id": 0, "childrenCount": 1}}"""
                        ],
                        ["children"],
                        [childrenNav]
                ],
                [
                        "treeType1s",
                        "compute(parent/index add index as combinedIndex)",
                        [
                                """{"\$addFields": {"combinedIndex": {"\$add": ["\$parent.index", "\$index"]}}}"""
                        ],
                        ["parent.index", "index"],
                        [parentNav]
                ],
                [
                        "treeType1s",
                        "orderby(category/name asc,parent/index desc)",
                        [
                                """{"\$sort": {"category.name": 1, "parent.index": -1}}"""
                        ],
                        ["category.name", "parent.index"],
                        [categoryNav, parentNav]
                ],
                [
                        "treeType1s",
                        "topcount(2,parent/index)",
                        [
                                """{"\$sort": {"parent.index": -1}}""",
                                """{"\$limit": 2}"""
                        ],
                        ["parent.index"],
                        [parentNav]
                ],
                [
                        "treeType1s",
                        "bottomsum(100,parent/index)",
                        [
                                """{"\$sort": {"parent.index": 1}}""",
                                """{"\$setWindowFields": {"sortBy": {"parent.index": 1}, "output": {"__jamolingo_cumsum": {"\$sum": "\$parent.index", "window": {"documents": ["unbounded", "current"]}}}}}""",
                                """{"\$match": {"__jamolingo_cumsum": {"\$lte": 100.0}}}""",
                                """{"\$unset": "__jamolingo_cumsum"}"""
                        ],
                        ["parent.index"],
                        [parentNav]
                ],
                [
                        "treeType1s",
                        "toppercent(50,parent/index)",
                        [
                                """{"\$sort": {"parent.index": -1}}""",
                                """{"\$setWindowFields": {"sortBy": {"parent.index": -1}, "output": {"__jamolingo_totalsum": {"\$sum": "\$parent.index", "window": {"documents": ["unbounded", "unbounded"]}}, "__jamolingo_cumsum": {"\$sum": "\$parent.index", "window": {"documents": ["unbounded", "current"]}}}}}""",
                                """{"\$match": {"\$expr": {"\$lte": ["\$__jamolingo_cumsum", {"\$multiply": ["\$__jamolingo_totalsum", 0.5]}]}}}""",
                                """{"\$unset": ["__jamolingo_totalsum", "__jamolingo_cumsum"]}"""
                        ],
                        ["parent.index"],
                        [parentNav]
                ],
                [
                        "treeType1s",
                        "expand(children,expand(treeType2s))",
                        [
                                """{"\$lookup": {"from": "MyService.TreeType1", "localField": "_id", "foreignField": "parentId", "pipeline": [{"\$lookup": {"from": "MyService.TreeType2", "localField": "_id", "foreignField": "treeType1Id", "as": "treeType2s"}}], "as": "children"}}"""
                        ],
                        ["_id"],
                        [childrenNav, childrenTreeType2sNav]
                ],
                [
                        "treeType1s",
                        "concat(filter(category/name eq 'A'),filter(parent/index gt 1))",
                        [
                                """{"\$facet": {"concat_0": [{"\$match": {"\$and": [{"category.name": "A"}]}}], "concat_1": [{"\$match": {"\$and": [{"parent.index": {"\$gt": 1}}]}}]}}""",
                                """{"\$project": {"_combinedResult": {"\$concatArrays": ["\$concat_0", "\$concat_1"]}}}""",
                                """{"\$unwind": "\$_combinedResult"}""",
                                """{"\$replaceRoot": {"newRoot": "\$_combinedResult"}}"""
                        ],
                        ["category.name", "parent.index"],
                        [categoryNav, parentNav]
                ]
        ]
    }
}
