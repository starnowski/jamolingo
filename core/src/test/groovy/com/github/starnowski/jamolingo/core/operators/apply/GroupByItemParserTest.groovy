package com.github.starnowski.jamolingo.core.operators.apply

import com.github.starnowski.jamolingo.core.api.EdmPropertyMongoPathResolver
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType
import java.util.stream.Collectors
import org.apache.olingo.server.api.uri.queryoption.ApplyItem
import org.apache.olingo.server.api.uri.queryoption.apply.GroupBy
import org.apache.olingo.server.api.uri.queryoption.apply.GroupByItem
import org.apache.olingo.server.api.uri.UriResource
import com.github.starnowski.jamolingo.core.context.MongoPathResolution
import org.bson.Document
import org.apache.olingo.server.api.uri.queryoption.ApplyOption
import spock.lang.Specification
import spock.lang.Unroll

class GroupByItemParserTest extends Specification {

    @Unroll
    def "should map grouping properties to _id in group stage - #description"(String description, List<String> edmPaths, List<String> expectedMongoPaths) {
        given:
        def pathResolver = Mock(EdmPropertyMongoPathResolver)
        def applyParser = new ODataApplyToMongoAggregationPipelineParser()
        def parser = new GroupByItemParser(applyParser)

        def groupBy = Mock(GroupBy)
        def mockGroupByItems = []

        edmPaths.eachWithIndex { edmPath, index ->
            def mockGroupByItem = Mock(GroupByItem)
            def mockUriResources = []
            
            edmPath.split('/').each { segment ->
                def mockUriResource = Mock(UriResource)
                mockUriResource.getSegmentValue() >> segment
                mockUriResources << mockUriResource
            }
            
            mockGroupByItem.getPath() >> mockUriResources
            mockGroupByItems << mockGroupByItem
            
            def mongoPathRes = Mock(MongoPathResolution)
            mongoPathRes.getMongoPath() >> expectedMongoPaths[index]
            pathResolver.resolveMongoPathForEDMPath(edmPath) >> mongoPathRes
        }
        
        groupBy.getGroupByItems() >> mockGroupByItems

        when:
        def result = parser.parse(groupBy, pathResolver)

        then:
        result.stageObjects.size() == 2
        def groupStage = result.stageObjects[0] as Document
        groupStage.containsKey('$group')
        def idDoc = groupStage.get('$group') as Document
        def idVal = idDoc.get('_id') as Document
        
        expectedMongoPaths.each { mongoPath ->
            assert idVal.containsKey(mongoPath)
            assert idVal.get(mongoPath) == '$' + mongoPath
        }

        def projectStage = result.stageObjects[1] as Document
        projectStage.containsKey('$project')
        def projectDoc = projectStage.get('$project') as Document
        projectDoc.get('_id') == 0
        
        expectedMongoPaths.each { mongoPath ->
            assert projectDoc.get(mongoPath) == '$_id.' + mongoPath
        }

        and: "result object should contains results nested object with the right order"
        result.getOperatorType() == OlingoOperatorType.APPLY
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [OlingoOperatorType.APPLY_ITEM]
        result.getStageObjects() == result.getNestedOperatorResults().stream().flatMap(r -> r.getStageObjects().stream()).collect(Collectors.toList())

        where:
        description                  | edmPaths                     | expectedMongoPaths
        "simple property"            | ["prop1"]                    | ["prop1"]
        "multiple nested properties" | ["prop1", "prop2/subProp"]   | ["prop1", "prop2.subProp"]
    }

    def "should append stages from inner ApplyOption if nested transformations exist"() {
        given:
        def pathResolver = Mock(EdmPropertyMongoPathResolver)
        def innerStage = new Document('$limit', 5)
        def applyParser = new ODataApplyToMongoAggregationPipelineParser() {
            @Override
            ApplyOperatorResult parse(List<ApplyItem> applyItems, EdmPropertyMongoPathResolver edmMongoContextFacade) {
                return DefaultApplyOperatorResult.builder().withStageObjects([innerStage]).build()
            }
        }
        def parser = new GroupByItemParser(applyParser)
        
        def groupBy = Mock(GroupBy)
        def groupByItem1 = Mock(GroupByItem)
        def uriResource1 = Mock(UriResource)
        
        uriResource1.getSegmentValue() >> "prop1"
        groupByItem1.getPath() >> [uriResource1]
        groupBy.getGroupByItems() >> [groupByItem1]
        
        def innerApplyOption = Mock(ApplyOption)
        def dummyApplyItem = Mock(ApplyItem) // Some non-aggregate item to trigger recursive parsing
        innerApplyOption.getApplyItems() >> [dummyApplyItem]
        groupBy.getApplyOption() >> innerApplyOption
        
        def res1 = Mock(MongoPathResolution)
        res1.getMongoPath() >> "prop1"
        pathResolver.resolveMongoPathForEDMPath("prop1") >> res1
        
        when:
        def result = parser.parse(groupBy, pathResolver)

        then:
        result.stageObjects.size() == 3
        def groupStage = result.stageObjects[0] as Document
        groupStage.containsKey('$group')

        def projectStage = result.stageObjects[1] as Document
        projectStage.containsKey('$project')
        def projectDoc = projectStage.get('$project') as Document
        projectDoc.get('_id') == 0
        projectDoc.get('prop1') == '$_id.prop1'

        result.stageObjects[2] == innerStage

        and: "result object should contains results nested object with the right order"
        result.getOperatorType() == OlingoOperatorType.APPLY
        result.getNestedOperatorResults().collect { it.getOperatorType() } == [OlingoOperatorType.APPLY_ITEM, OlingoOperatorType.APPLY]
        result.getStageObjects() == result.getNestedOperatorResults().stream().flatMap(r -> r.getStageObjects().stream()).collect(Collectors.toList())
    }

    def "should correctly parse count_distinct method"() {
        given:
        def pathResolver = Mock(EdmPropertyMongoPathResolver)
        def applyParser = new ODataApplyToMongoAggregationPipelineParser()
        def parser = new GroupByItemParser(applyParser)
        
        def groupBy = Mock(GroupBy)
        def groupByItem1 = Mock(GroupByItem)
        def uriResource1 = Mock(UriResource)
        uriResource1.getSegmentValue() >> "prop1"
        groupByItem1.getPath() >> [uriResource1]
        groupBy.getGroupByItems() >> [groupByItem1]
        
        def innerApplyOption = Mock(ApplyOption)
        def aggregateItem = Mock(org.apache.olingo.server.api.uri.queryoption.apply.Aggregate)
        def aggregateExpr = Mock(org.apache.olingo.server.api.uri.queryoption.apply.AggregateExpression)
        
        aggregateItem.getExpressions() >> [aggregateExpr]
        
        def member = Mock(org.apache.olingo.server.api.uri.queryoption.expression.Member)
        def memberUriInfo = Mock(org.apache.olingo.server.api.uri.UriInfoResource)
        def memberUriResource = Mock(UriResource)
        
        aggregateExpr.getExpression() >> member
        member.getResourcePath() >> memberUriInfo
        memberUriInfo.getUriResourceParts() >> [memberUriResource]
        memberUriResource.getSegmentValue() >> "prop2"
        
        aggregateExpr.getAlias() >> "countVal"
        aggregateExpr.getStandardMethod() >> org.apache.olingo.server.api.uri.queryoption.apply.AggregateExpression.StandardMethod.COUNT_DISTINCT
        
        innerApplyOption.getApplyItems() >> [aggregateItem]
        groupBy.getApplyOption() >> innerApplyOption
        
        def res1 = Mock(MongoPathResolution)
        res1.getMongoPath() >> "prop1"
        pathResolver.resolveMongoPathForEDMPath("prop1") >> res1
        
        def res2 = Mock(MongoPathResolution)
        res2.getMongoPath() >> "prop2"
        pathResolver.resolveMongoPathForEDMPath("prop2") >> res2
        
        when:
        def result = parser.parse(groupBy, pathResolver)

        then:
        result.stageObjects.size() == 2
        def groupStage = result.stageObjects[0] as Document
        groupStage.containsKey('$group')
        def groupDoc = groupStage.get('$group') as Document
        def idVal = groupDoc.get('_id') as Document
        idVal.containsKey('prop1')
        idVal.get('prop1') == '$prop1'
        
        def countDoc = groupDoc.get('countVal_distinctArray') as Document
        countDoc.containsKey('$addToSet')
        countDoc.get('$addToSet') == '$prop2'

        def projectStage = result.stageObjects[1] as Document
        projectStage.containsKey('$project')
        def projectDoc = projectStage.get('$project') as Document
        projectDoc.get('_id') == 0
        projectDoc.get('prop1') == '$_id.prop1'
        
        def countProjectDoc = projectDoc.get('countVal') as Document
        countProjectDoc.containsKey('$size')
        countProjectDoc.get('$size') == '$countVal_distinctArray'
    }

    def "should track properties correctly and set shape redefined to true"() {
        given:
        def applyParser = new ODataApplyToMongoAggregationPipelineParser()
        def parser = new GroupByItemParser(applyParser)
        def mockFacade = Mock(EdmPropertyMongoPathResolver)
        
        def mockGroupBy = Mock(org.apache.olingo.server.api.uri.queryoption.apply.GroupBy)
        mockGroupBy.getKind() >> ApplyItem.Kind.GROUP_BY
        
        def mockGroupByItem = Mock(org.apache.olingo.server.api.uri.queryoption.apply.GroupByItem)
        def mockPathSegment = Mock(org.apache.olingo.server.api.uri.UriResource)
        mockPathSegment.getSegmentValue() >> "Name"
        mockGroupByItem.getPath() >> [mockPathSegment]
        
        mockGroupBy.getGroupByItems() >> [mockGroupByItem]
        mockGroupBy.getApplyOption() >> null
        
        def mongoPathContext = Mock(MongoPathResolution)
        mongoPathContext.getMongoPath() >> "name"
        mockFacade.resolveMongoPathForEDMPath("Name") >> mongoPathContext

        when:
        def result = parser.parse(mockGroupBy, mockFacade)

        then:
        result != null
        result.documentShapeRedefined == true
        result.usedMongoDocumentProperties == ["name"]
        result.addedMongoDocumentProperties == []
        result.writtenMongoDocumentProperties == ["name"]
        result.removedMongoDocumentProperties == []
    }

}
