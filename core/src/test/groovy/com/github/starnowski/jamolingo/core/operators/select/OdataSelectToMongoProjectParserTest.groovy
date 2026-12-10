package com.github.starnowski.jamolingo.core.operators.select

import com.github.starnowski.jamolingo.core.AbstractSpecification
import com.github.starnowski.jamolingo.core.context.DefaultEdmMongoContextFacade
import com.github.starnowski.jamolingo.core.context.EntityPropertiesMongoPathContextBuilder
import com.github.starnowski.jamolingo.core.mapping.ODataMongoMappingFactory
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType
import com.github.starnowski.jamolingo.core.operators.UsedNavigationProperty
import com.github.starnowski.jamolingo.core.operators.select.DefaultOdataSelectToMongoProjectParserContext
import org.apache.olingo.commons.api.edm.Edm
import org.apache.olingo.server.api.OData
import org.apache.olingo.server.api.uri.UriInfo
import org.apache.olingo.server.core.uri.parser.Parser
import org.bson.Document
import org.bson.conversions.Bson
import spock.lang.Unroll

import java.util.stream.Collectors

class OdataSelectToMongoProjectParserTest extends AbstractSpecification {


    @Unroll
    def "should return expected stage bson object"(){
        given:
            Bson expectedBson = loadBsonFromFile(bsonFile)
            Edm edm = loadEmdProvider(edmConfigFile)

            UriInfo uriInfo = new Parser(edm, OData.newInstance())
                    .parseUri("Items",
                            "\$select=" +
                                    selectFields.stream().filter(Objects::nonNull)
                                            .filter(s -> !s.trim().isEmpty())
                                            .collect(Collectors.joining(","))
                            , null, null)
        OdataSelectToMongoProjectParser tested = new OdataSelectToMongoProjectParser()

        when:
            def result = tested.parse(uriInfo.getSelectOption())

        then:
            result.getStageObject() == expectedBson
            result.getOperatorType() == OlingoOperatorType.SELECT
            result.getNestedOperatorResults().isEmpty()
            result.getFacetOperatorResults().isEmpty()

        where:
            [bsonFile, edmConfigFile, selectFields] << oneToOneEdmPathsMappings()
    }

    @Unroll
    def "should return expected stage bson object with default EdmMongoContextFacade with 1-to-1 edm to mongo mapping"() {
        given:
            Bson expectedBson = loadBsonFromFile(bsonFile)
            Edm edm = loadEmdProvider(edmConfigFile)
            ODataMongoMappingFactory factory = new ODataMongoMappingFactory()
            def odataMapping = factory.build(edm.getSchema("Demo"))
            def entityMapping = odataMapping.getEntities().get("Item")
            EntityPropertiesMongoPathContextBuilder entityPropertiesMongoPathContextBuilder = new EntityPropertiesMongoPathContextBuilder()
            def context = entityPropertiesMongoPathContextBuilder.build(entityMapping)


            UriInfo uriInfo = new Parser(edm, OData.newInstance())
                    .parseUri("Items",
                            "\$select=" +
                                    selectFields.stream().filter(Objects::nonNull)
                                            .filter(s -> !s.trim().isEmpty())
                                            .collect(Collectors.joining(","))
                            , null, null)
            OdataSelectToMongoProjectParser tested = new OdataSelectToMongoProjectParser()

        when:
            def result = tested.parse(uriInfo.getSelectOption(), new DefaultEdmMongoContextFacade(context, null, null))

        then:
            result.getStageObject() == expectedBson

        where:
            [bsonFile, edmConfigFile, selectFields] << oneToOneEdmPathsMappings()
        }

        @Unroll
        def "should return expected stage bson object with DefaultEdmMongoContextFacade where rootMongoPath is set"() {
        given:
            Bson expectedBson = loadBsonFromFile(bsonFile)
            Edm edm = loadEmdProvider(edmConfigFile)
            ODataMongoMappingFactory factory = new ODataMongoMappingFactory()
            def odataMapping = factory.build(edm.getSchema("Demo"))
            def entityMapping = odataMapping.getEntities().get("Item")
            EntityPropertiesMongoPathContextBuilder entityPropertiesMongoPathContextBuilder = new EntityPropertiesMongoPathContextBuilder()
            def context = entityPropertiesMongoPathContextBuilder.build(entityMapping)


            UriInfo uriInfo = new Parser(edm, OData.newInstance())
                    .parseUri("Items",
                            "\$select=" +
                                    selectFields.stream().filter(Objects::nonNull)
                                            .filter(s -> !s.trim().isEmpty())
                                            .collect(Collectors.joining(","))
                            , null, null)
            OdataSelectToMongoProjectParser tested = new OdataSelectToMongoProjectParser()

        when:
            def result = tested.parse(uriInfo.getSelectOption(), DefaultEdmMongoContextFacade.builder()
                    .withEntityPropertiesMongoPathContext(context)
                    .withRootMongoPath(rootMongoPath)
                    .build())

        then:
            result.getStageObject() == expectedBson

        where:
            bsonFile | edmConfigFile | selectFields | rootMongoPath
            "select/stages/case1_with_root_path.json" | "edm/edm1.xml" | ["plainString"] | "root"
            "select/stages/case2_with_root_path.json" | "edm/edm2_with_nested_collections.xml" | ["plainString", "Name", "Addresses/Street", "Addresses/ZipCode"] | "nested.root"
        }

    @Unroll
    def "should return expected stage bson object with additional fields from context"() {
        given:
            Bson expectedBson = loadBsonFromFile(bsonFile)
            Edm edm = loadEmdProvider(edmConfigFile)
            ODataMongoMappingFactory factory = new ODataMongoMappingFactory()
            def odataMapping = factory.build(edm.getSchema("Demo"))
            def entityMapping = odataMapping.getEntities().get("Item")
            EntityPropertiesMongoPathContextBuilder entityPropertiesMongoPathContextBuilder = new EntityPropertiesMongoPathContextBuilder()
            def context = entityPropertiesMongoPathContextBuilder.build(entityMapping)

            UriInfo uriInfo = new Parser(edm, OData.newInstance())
                    .parseUri("Items",
                            "\$select=" +
                                    selectFields.stream().filter(Objects::nonNull)
                                            .filter(s -> !s.trim().isEmpty())
                                            .collect(Collectors.joining(","))
                            , null, null)
            OdataSelectToMongoProjectParser tested = new OdataSelectToMongoProjectParser()
            def parserContext = DefaultOdataSelectToMongoProjectParserContext.builder()
                    .withAdditionalFields(additionalFields as Set)
                    .build()

        when:
            def result = tested.parse(uriInfo.getSelectOption(), new DefaultEdmMongoContextFacade(context, null, null), parserContext)

        then:
            result.getStageObject() == expectedBson
            result.getRequestedFields() == expectedRequestedFields as Set
            result.getAdditionalFields() == additionalFields as Set
            result.getSelectedFields() == expectedSelectedFields as Set

        where:
            bsonFile | edmConfigFile | selectFields | additionalFields | expectedRequestedFields | expectedSelectedFields
            "select/stages/case1_with_additional_fields.json" | "edm/edm1.xml" | ["plainString"] | ["additionalField1", "additionalField2"] | ["plainString"] | ["plainString", "additionalField1", "additionalField2"]
    }

    static oneToOneEdmPathsMappings() {

        [
                ["select/stages/case1.json"       ,  "edm/edm1.xml"  , ["plainString"]],
                ["select/stages/case_wildcard_without_id.json"       ,  "edm/edm1.xml"  , ["*"]],// ExpandAsterisk = false
                ["select/stages/case2.json"       ,  "edm/edm2_with_nested_collections.xml"  , ["plainString", "Name", "Addresses/Street", "Addresses/ZipCode"]], // ExpandAsterisk = false
                ["select/stages/case2_with_whole_nested_object.json"       ,  "edm/edm2_with_nested_collections.xml"  , ["plainString", "Name", "Addresses"]], // ExpandAsterisk = false
                ["select/stages/case3_with_nested_complexType_circular_reference.json"       ,  "edm/edm2_complextype_with_circular_reference.xml"  , ["plainString", "Name", "Addresses/Street", "Addresses/ZipCode", "Addresses/BackUpAddresses/ZipCode"]], // ExpandAsterisk = false
                ["select/stages/case3_with_nested_complexType_circular_reference.json"       ,  "edm/edm3_complextype_with_circular_reference_collection.xml"  , ["plainString", "Name", "Addresses/Street", "Addresses/ZipCode", "Addresses/BackUpAddresses/ZipCode"]] // ExpandAsterisk = false
        ]
    }

    static oneToOneEdmPathsMappingsWithExpectedSelectedFieldsAndArrayFields() {

        [
                ["edm/edm1.xml"  , ["plainString"], ["plainString"], []],
                ["edm/edm1.xml"  , ["*"], [], []],// ExpandAsterisk = false
                ["edm/edm2_with_nested_collections.xml"  , ["plainString", "Name", "Addresses/Street", "Addresses/ZipCode"], ["plainString", "Name", "Addresses.Street", "Addresses.ZipCode"], ["Addresses"]], // ExpandAsterisk = false
                ["edm/edm2_with_nested_collections.xml"  , ["plainString", "Name", "Addresses"], ["plainString", "Name", "Addresses"], ["Addresses"]], // ExpandAsterisk = false
                ["edm/edm2_complextype_with_circular_reference.xml"  , ["plainString", "Name", "Addresses/Street", "Addresses/ZipCode", "Addresses/BackUpAddresses/ZipCode"], ["plainString", "Name", "Addresses.Street", "Addresses.ZipCode", "Addresses.BackUpAddresses.ZipCode"], ["Addresses"]], // ExpandAsterisk = false
                ["edm/edm3_complextype_with_circular_reference_collection.xml"  , ["plainString", "Name", "Addresses/Street", "Addresses/ZipCode", "Addresses/BackUpAddresses/ZipCode"], ["plainString", "Name", "Addresses.Street", "Addresses.ZipCode", "Addresses.BackUpAddresses.ZipCode"], ["Addresses", "Addresses.BackUpAddresses"]] // ExpandAsterisk = false
        ]
    }

    @Unroll
    def "should return expected values for the map operator"(){
        given:
        Edm edm = loadEmdProvider(edmConfigFile)

        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("Items",
                        "\$select=" +
                                selectFields.stream().filter(Objects::nonNull)
                                        .filter(s -> !s.trim().isEmpty())
                                        .collect(Collectors.joining(","))
                        , null, null)
        OdataSelectToMongoProjectParser tested = new OdataSelectToMongoProjectParser()

        when:
            def result = tested.computeValueForMapOperator(uriInfo.getSelectOption())

        then:
            result.getSelectedFields() == new HashSet(expectedSelecteFields)
            result.getArrayFields() == new HashSet(expectedArrayFields)

        where:
        [edmConfigFile, selectFields, expectedSelecteFields, expectedArrayFields] << oneToOneEdmPathsMappingsWithExpectedSelectedFieldsAndArrayFields()
    }

    @Unroll
    def "should return expected values for the map operator with additional fields from context"() {
        given:
            Edm edm = loadEmdProvider(edmConfigFile)
            ODataMongoMappingFactory factory = new ODataMongoMappingFactory()
            def odataMapping = factory.build(edm.getSchema("Demo"))
            def entityMapping = odataMapping.getEntities().get("Item")
            EntityPropertiesMongoPathContextBuilder entityPropertiesMongoPathContextBuilder = new EntityPropertiesMongoPathContextBuilder()
            def context = entityPropertiesMongoPathContextBuilder.build(entityMapping)

            UriInfo uriInfo = new Parser(edm, OData.newInstance())
                    .parseUri("Items",
                            "\$select=" +
                                    selectFields.stream().filter(Objects::nonNull)
                                            .filter(s -> !s.trim().isEmpty())
                                            .collect(Collectors.joining(","))
                            , null, null)
            OdataSelectToMongoProjectParser tested = new OdataSelectToMongoProjectParser()
            def parserContext = DefaultOdataSelectToMongoProjectParserContext.builder()
                    .withAdditionalFields(additionalFields as Set)
                    .build()

        when:
            def result = tested.computeValueForMapOperator(uriInfo.getSelectOption(), new DefaultEdmMongoContextFacade(context, null, null), parserContext)

        then:
            result.getRequestedFields() == expectedRequestedFields as Set
            result.getAdditionalFields() == additionalFields as Set
            result.getSelectedFields() == expectedSelectedFields as Set

        where:
            edmConfigFile | selectFields | additionalFields | expectedRequestedFields | expectedSelectedFields
            "edm/edm1.xml" | ["plainString"] | ["additionalField1", "additionalField2"] | ["plainString"] | ["plainString", "additionalField1", "additionalField2"]
    }

    @Unroll
    def "should determine if wildcard is used for the map operator"(){
        given:
            Edm edm = loadEmdProvider(edmConfigFile)

            UriInfo uriInfo = new Parser(edm, OData.newInstance())
                    .parseUri("Items",
                            "\$select=" +
                                    selectFields.stream().filter(Objects::nonNull)
                                            .filter(s -> !s.trim().isEmpty())
                                            .collect(Collectors.joining(","))
                            , null, null)
            OdataSelectToMongoProjectParser tested = new OdataSelectToMongoProjectParser()

        when:
            def result = tested.computeValueForMapOperator(uriInfo.getSelectOption())

        then:
            result.isWildCard() == expectedWildcard

        where:
            [edmConfigFile, selectFields, expectedWildcard] <<
                [
                        ["edm/edm1.xml"  , ["plainString"], false],
                        ["edm/edm1.xml"  , ["*"], true]
                ]
    }

    // TODO ExpandAsterisk = true (all fields defined in EDM)

    @Unroll
    def "should return expected wildCard flag"() {
        given:
        Edm edm = loadEmdProvider(edmConfigFile)

        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("Items",
                        "\$select=" +
                                selectFields.stream().filter(Objects::nonNull)
                                        .filter(s -> !s.trim().isEmpty())
                                        .collect(Collectors.joining(","))
                        , null, null)
        OdataSelectToMongoProjectParser tested = new OdataSelectToMongoProjectParser()

        when:
        def result = tested.parse(uriInfo.getSelectOption())

        then:
        result.isWildCard() == expectedWildCard

        where:
        [edmConfigFile, selectFields, expectedWildCard] << wildCardTestCases()
    }

    static wildCardTestCases() {
        [
                ["edm/edm1.xml"  , ["*"], true],
                ["edm/edm1.xml"  , ["plainString"], false]
        ]
    }

    @Unroll
    def "should return expected selected fields"() {
        given:
        Edm edm = loadEmdProvider(edmConfigFile)

        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("Items",
                        "\$select=" +
                                selectFields.stream().filter(Objects::nonNull)
                                        .filter(s -> !s.trim().isEmpty())
                                        .collect(Collectors.joining(","))
                        , null, null)
        OdataSelectToMongoProjectParser tested = new OdataSelectToMongoProjectParser()

        when:
        def result = tested.parse(uriInfo.getSelectOption())

        then:
        result.getSelectedFields() == expectedSelectedFields as Set

        where:
        [edmConfigFile, selectFields, expectedSelectedFields] << selectedFieldsTestCases()
    }

    static selectedFieldsTestCases() {
        [
                ["edm/edm1.xml"  , ["plainString"], ["plainString"]],
                ["edm/edm1.xml"  , ["*"], []],
                ["edm/edm2_with_nested_collections.xml"  , ["plainString", "Name", "Addresses/Street", "Addresses/ZipCode"], ["plainString", "Name", "Addresses.Street", "Addresses.ZipCode"]],
                ["edm/edm2_with_nested_collections.xml"  , ["plainString", "Name", "Addresses"], ["plainString", "Name", "Addresses"]]
        ]
    }

    @Unroll
    def "should return expected rootMongoPath"() {
        given:
        Edm edm = loadEmdProvider("edm/edm1.xml")
        ODataMongoMappingFactory factory = new ODataMongoMappingFactory()
        def odataMapping = factory.build(edm.getSchema("Demo"))
        def entityMapping = odataMapping.getEntities().get("Item")
        EntityPropertiesMongoPathContextBuilder entityPropertiesMongoPathContextBuilder = new EntityPropertiesMongoPathContextBuilder()
        def context = entityPropertiesMongoPathContextBuilder.build(entityMapping)

        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("Items", "\$select=plainString", null, null)
        OdataSelectToMongoProjectParser tested = new OdataSelectToMongoProjectParser()

        when:
        def result = tested.parse(uriInfo.getSelectOption(), DefaultEdmMongoContextFacade.builder()
                .withEntityPropertiesMongoPathContext(context)
                .withRootMongoPath(rootMongoPath)
                .build())

        then:
        result.getRootMongoPath() == rootMongoPath

        where:
        rootMongoPath << ["root", "nested.root", null]
    }

    @Unroll
    def "should parse select with navigation properties and return expected project stage and used navigation properties for #selectClause"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_tree.xml")
        ODataMongoMappingFactory factory = new ODataMongoMappingFactory()
        def odataMapping = factory.build(edm.getSchema("MyService"))
        def entityMapping = odataMapping.getEntities().get("TreeType1")
        def context = new EntityPropertiesMongoPathContextBuilder().build(entityMapping)
        def facade = DefaultEdmMongoContextFacade.builder().withEntityPropertiesMongoPathContext(context).build()

        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("treeType1s", "\$select=" + selectClause, null, null)
        OdataSelectToMongoProjectParser tested = new OdataSelectToMongoProjectParser()

        when:
        def result = tested.parse(uriInfo.getSelectOption(), facade)
        def mapResult = tested.computeValueForMapOperator(uriInfo.getSelectOption(), facade)

        then:
        result.getStageObject() == Document.parse(expectedBson)
        result.getSelectedFields() == expectedSelectedFields as Set
        mapResult.getArrayFields() == expectedArrayFields as Set
        result.getUsedNavigationProperties() == expectedNavProps

        where:
        selectClause | expectedBson | expectedSelectedFields | expectedArrayFields | expectedNavProps
        "category" | """{"\$project": {"_id": 0, "category": 1}}""" | ["category"] | [] | [
                UsedNavigationProperty.builder()
                        .withEdmPath("category")
                        .withMongoPath("category")
                        .withEdmPropertyName("category")
                        .withEdmEntityFullName("MyService.Category")
                        .withCollection(false)
                        .withLocalKeyProperty("categoryId")
                        .withForeignKeyProperty("_id")
                        .build()
        ]
        "index,category,children" | """{"\$project": {"_id": 0, "index": 1, "category": 1, "children": 1}}""" | ["index", "category", "children"] | ["children"] | [
                UsedNavigationProperty.builder()
                        .withEdmPath("category")
                        .withMongoPath("category")
                        .withEdmPropertyName("category")
                        .withEdmEntityFullName("MyService.Category")
                        .withCollection(false)
                        .withLocalKeyProperty("categoryId")
                        .withForeignKeyProperty("_id")
                        .build(),
                UsedNavigationProperty.builder()
                        .withEdmPath("children")
                        .withMongoPath("children")
                        .withEdmPropertyName("children")
                        .withEdmEntityFullName("MyService.TreeType1")
                        .withCollection(true)
                        .withLocalKeyProperty("_id")
                        .withForeignKeyProperty("parentId")
                        .build()
        ]
    }
}
