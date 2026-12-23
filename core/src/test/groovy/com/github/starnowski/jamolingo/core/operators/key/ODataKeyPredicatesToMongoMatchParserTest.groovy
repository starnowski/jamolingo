package com.github.starnowski.jamolingo.core.operators.key

import com.github.starnowski.jamolingo.core.AbstractSpecification
import com.github.starnowski.jamolingo.core.api.EdmMongoContextFacade
import com.github.starnowski.jamolingo.core.context.DefaultEdmMongoContextFacade
import com.github.starnowski.jamolingo.core.context.EntityPropertiesMongoPathContextBuilder
import com.github.starnowski.jamolingo.core.mapping.ODataMongoMappingFactory
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType
import com.github.starnowski.jamolingo.core.operators.filter.DefaultLiteralToBsonConverter
import com.github.starnowski.jamolingo.core.operators.filter.DefaultMongoFilterVisitorCommonContext
import com.github.starnowski.jamolingo.core.operators.filter.DefaultODataToBsonConverter
import com.github.starnowski.jamolingo.core.operators.filter.LiteralToBsonConverter
import com.github.starnowski.jamolingo.core.operators.filter.ODataFilterToMongoMatchParser
import com.github.starnowski.jamolingo.core.operators.filter.ODataToBsonConverter
import com.mongodb.MongoClientSettings
import org.apache.olingo.commons.api.edm.Edm
import org.apache.olingo.commons.api.edm.EdmEntityType
import org.apache.olingo.commons.api.edm.FullQualifiedName
import org.apache.olingo.server.api.OData
import org.apache.olingo.server.api.ODataApplicationException
import org.apache.olingo.server.api.uri.UriInfo
import org.apache.olingo.server.api.uri.UriParameter
import org.apache.olingo.server.api.uri.UriResourceEntitySet
import org.apache.olingo.server.api.uri.queryoption.expression.Literal
import org.apache.olingo.server.core.uri.UriParameterImpl
import org.apache.olingo.server.core.uri.parser.Parser
import org.bson.Document
import org.bson.UuidRepresentation
import org.bson.codecs.DocumentCodec
import org.bson.codecs.UuidCodecProvider
import org.bson.codecs.configuration.CodecRegistries
import org.bson.codecs.configuration.CodecRegistry
import org.bson.conversions.Bson
import org.bson.json.JsonWriterSettings
import org.bson.types.ObjectId
import spock.lang.Unroll

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class ODataKeyPredicatesToMongoMatchParserTest extends AbstractSpecification {

    private static DocumentCodec standardCodec() {
        CodecRegistry registry = CodecRegistries.fromRegistries(
                CodecRegistries.fromProviders(new UuidCodecProvider(UuidRepresentation.STANDARD)),
                MongoClientSettings.getDefaultCodecRegistry()
        )
        return new DocumentCodec(registry)
    }

    private static String toJson(Bson bson) {
        return ((Document) bson).toJson(JsonWriterSettings.builder().build(), standardCodec())
    }

    private EdmMongoContextFacade buildProductObjectIdFacade(Edm edm, String objectIdTypeHint = "objectId") {
        def mapping = new ODataMongoMappingFactory().build(edm.getSchema("MyService"))
        def productMapping = mapping.getEntities().get("Product")
        productMapping.getProperties().get("id").withMongoName("_id").withType(objectIdTypeHint)
        def pathContext = new EntityPropertiesMongoPathContextBuilder().build(productMapping)
        return DefaultEdmMongoContextFacade.builder()
                .withEntityPropertiesMongoPathContext(pathContext)
                .build()
    }

    private EdmMongoContextFacade buildOrderItemNestedIdFacade(Edm edm) {
        def mapping = new ODataMongoMappingFactory().build(edm.getSchema("MyService"))
        def orderItemMapping = mapping.getEntities().get("OrderItem")
        orderItemMapping.getProperties().get("OrderId").withMongoPath("_id.orderId")
        orderItemMapping.getProperties().get("Line").withMongoPath("_id.line")
        def pathContext = new EntityPropertiesMongoPathContextBuilder().build(orderItemMapping)
        return DefaultEdmMongoContextFacade.builder()
                .withEntityPropertiesMongoPathContext(pathContext)
                .build()
    }

    private EdmMongoContextFacade buildOrderItemFlatFacade(Edm edm) {
        def mapping = new ODataMongoMappingFactory().build(edm.getSchema("MyService"))
        def orderItemMapping = mapping.getEntities().get("OrderItem")
        orderItemMapping.getProperties().get("OrderId").withMongoName("orderId")
        orderItemMapping.getProperties().get("Line").withMongoName("line")
        def pathContext = new EntityPropertiesMongoPathContextBuilder().build(orderItemMapping)
        return DefaultEdmMongoContextFacade.builder()
                .withEntityPropertiesMongoPathContext(pathContext)
                .build()
    }

    @Unroll
    def "should translate single ObjectId-mapped key predicate with type hint '#typeHint' matching \$filter"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_key_predicates.xml")
        def oidHex = "507f1f77bcf86cd799439011"
        def facade = buildProductObjectIdFacade(edm, typeHint)
        UriInfo keyUriInfo = new Parser(edm, OData.newInstance())
                .parseUri("Products('${oidHex}')", null, null, null)
        UriInfo filterUriInfo = new Parser(edm, OData.newInstance())
                .parseUri("Products", "\$filter=id eq '${oidHex}'", null, null)
        def keyParser = new ODataKeyPredicatesToMongoMatchParser()
        def filterParser = new ODataFilterToMongoMatchParser()

        when:
        def keyResult = keyParser.parse(keyUriInfo, facade)
        def filterResult = filterParser.parse(filterUriInfo.getFilterOption(), facade)

        then:
        keyResult.getOperatorType() == OlingoOperatorType.KEY_PREDICATE
        keyResult.getStageObjects().size() == 1
        keyResult.getUsedMongoDocumentProperties() == ["_id"]
        ((Document) keyResult.getQueryObject()).get("_id") == new ObjectId(oidHex)
        toJson(keyResult.getStageObject()) == toJson(Document.parse("""{"\$match": {"_id": {"\$oid": "${oidHex}"}}}"""))

        // Verify filter conversion produces the exact same ObjectId value
        def filterInnerCondition = ((Document) ((Document) filterResult.getStageObjects().get(0)).get("\$match"))
                .getList("\$and", Document.class).get(0)
        toJson(keyResult.getQueryObject()) == toJson(filterInnerCondition)

        where:
        typeHint << ["objectId", "ObjectId", "OBJECTID"]
    }

    @Unroll
    def "should translate single String key predicate including escaped quotes and UTF-8: #uriSegment"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_key_predicates.xml")
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri(uriSegment, null, null, null)
        def parser = new ODataKeyPredicatesToMongoMatchParser()

        when:
        def result = parser.parse(uriInfo)

        then:
        result.getStageObjects().size() == 1
        result.getUsedMongoDocumentProperties() == ["id"]
        ((Document) result.getQueryObject()).getString("id") == expectedValue
        result.getStageObject() == new Document("\$match", new Document("id", expectedValue))

        where:
        uriSegment                                                                       || expectedValue
        "Products('simple-key')"                                                         || "simple-key"
        "Products('12345')"                                                              || "12345"
        "Products('O''Reilly')"                                                          || "O'Reilly"
        "Products('a''''b')"                                                             || "a''b"
        "Products('')"                                                                   || ""
        "Products('%C5%81%C3%B3d%C5%BA-%E6%97%A5%E6%9C%AC%E8%AA%9E-%F0%9F%9A%80')"       || "Łódź-日本語-🚀"
    }

    def "should translate UTF-8 and escaped-quote String key passed directly via UriParameter"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_key_predicates.xml")
        EdmEntityType productType = edm.getEntityType(new FullQualifiedName("MyService", "Product"))
        def parser = new ODataKeyPredicatesToMongoMatchParser()

        when:
        def result = parser.parse(productType, [new UriParameterImpl().setName("id").setText("'O''Reilly-Łódź-日本語-🚀'")])

        then:
        ((Document) result.getQueryObject()).getString("id") == "O'Reilly-Łódź-日本語-🚀"
    }

    def "should translate single Int32, Int64, Guid, Date, and DateTimeOffset keys matching \$filter"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_key_predicates.xml")
        def keyParser = new ODataKeyPredicatesToMongoMatchParser()
        def filterParser = new ODataFilterToMongoMatchParser()

        expect:
        // Edm.Int32
        def int32Key = keyParser.parse(new Parser(edm, OData.newInstance()).parseUri("Categories(42)", null, null, null))
        def int32Filter = filterParser.parse(new Parser(edm, OData.newInstance()).parseUri("Categories", "\$filter=id eq 42", null, null).getFilterOption())
        ((Document) int32Key.getQueryObject()).get("id") == Integer.valueOf(42)
        toJson(int32Key.getQueryObject()) == toJson(((Document) ((Document) int32Filter.getStageObjects().get(0)).get("\$match")).getList("\$and", Document.class).get(0))

        // Edm.Int64 (small value coerced to Long and max 64-bit value without precision loss)
        def int64SmallKey = keyParser.parse(new Parser(edm, OData.newInstance()).parseUri("LongEntities(101)", null, null, null))
        ((Document) int64SmallKey.getQueryObject()).get("id") instanceof Long
        ((Document) int64SmallKey.getQueryObject()).getLong("id") == 101L

        def int64MaxKey = keyParser.parse(new Parser(edm, OData.newInstance()).parseUri("LongEntities(9223372036854775807)", null, null, null))
        def int64MaxFilter = filterParser.parse(new Parser(edm, OData.newInstance()).parseUri("LongEntities", "\$filter=id eq 9223372036854775807", null, null).getFilterOption())
        ((Document) int64MaxKey.getQueryObject()).get("id") == Long.MAX_VALUE
        toJson(int64MaxKey.getQueryObject()) == toJson(((Document) ((Document) int64MaxFilter.getStageObjects().get(0)).get("\$match")).getList("\$and", Document.class).get(0))

        // Edm.Guid
        def uuidText = "b921f1dd-3cbc-0495-fdab-8cd14d33f0aa"
        def guidKey = keyParser.parse(new Parser(edm, OData.newInstance()).parseUri("GuidEntities(${uuidText})", null, null, null))
        def guidFilter = filterParser.parse(new Parser(edm, OData.newInstance()).parseUri("GuidEntities", "\$filter=id eq ${uuidText}", null, null).getFilterOption())
        ((Document) guidKey.getQueryObject()).get("id") == UUID.fromString(uuidText)
        toJson(guidKey.getQueryObject()) == toJson(((Document) ((Document) guidFilter.getStageObjects().get(0)).get("\$match")).getList("\$and", Document.class).get(0))

        // Edm.Date
        def dateKey = keyParser.parse(new Parser(edm, OData.newInstance()).parseUri("DateEntities(2025-06-15)", null, null, null))
        def dateFilter = filterParser.parse(new Parser(edm, OData.newInstance()).parseUri("DateEntities", "\$filter=eventDate eq 2025-06-15", null, null).getFilterOption())
        ((Document) dateKey.getQueryObject()).get("eventDate") == Date.from(LocalDate.of(2025, 6, 15).atStartOfDay(ZoneOffset.UTC).toInstant())
        toJson(dateKey.getQueryObject()) == toJson(((Document) ((Document) dateFilter.getStageObjects().get(0)).get("\$match")).getList("\$and", Document.class).get(0))

        // Edm.DateTimeOffset (UTC Z and numeric offset +02:00)
        def dtUtcKey = keyParser.parse(new Parser(edm, OData.newInstance()).parseUri("DateTimeOffsetEntities(2025-06-15T10:30:00Z)", null, null, null))
        def dtUtcFilter = filterParser.parse(new Parser(edm, OData.newInstance()).parseUri("DateTimeOffsetEntities", "\$filter=createdAt eq 2025-06-15T10:30:00Z", null, null).getFilterOption())
        ((Document) dtUtcKey.getQueryObject()).get("createdAt") == Date.from(Instant.parse("2025-06-15T10:30:00Z"))
        toJson(dtUtcKey.getQueryObject()) == toJson(((Document) ((Document) dtUtcFilter.getStageObjects().get(0)).get("\$match")).getList("\$and", Document.class).get(0))

        def dtOffsetKey = keyParser.parse(new Parser(edm, OData.newInstance()).parseUri("DateTimeOffsetEntities(2025-06-15T12:30:00%2B02:00)", null, null, null))
        ((Document) dtOffsetKey.getQueryObject()).get("createdAt") == Date.from(Instant.parse("2025-06-15T10:30:00Z"))
    }

    def "should translate composite key mapped to nested _id subdocument fields"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_key_predicates.xml")
        def facade = buildOrderItemNestedIdFacade(edm)
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("OrderItems(OrderId=101,Line=2)", null, null, null)
        def parser = new ODataKeyPredicatesToMongoMatchParser()

        when:
        def result = parser.parse(uriInfo, facade)

        then:
        result.getOperatorType() == OlingoOperatorType.KEY_PREDICATE
        result.getStageObjects().size() == 1
        result.getUsedMongoDocumentProperties() == ["_id.orderId", "_id.line"]
        toJson(result.getStageObject()) == toJson(Document.parse("""{"\$match": {"\$and": [{"_id.orderId": 101}, {"_id.line": 2}]}}"""))
        toJson(result.getQueryObject()) == toJson(Document.parse("""{"\$and": [{"_id.orderId": 101}, {"_id.line": 2}]}"""))
    }

    def "should translate composite key mapped to flat MongoDB fields and honor rootMongoPath"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_key_predicates.xml")
        def baseFacade = buildOrderItemFlatFacade(edm)
        def wrappedFacade = DefaultEdmMongoContextFacade.builder()
                .withDefaultEdmMongoContextFacade((DefaultEdmMongoContextFacade) baseFacade)
                .withRootMongoPath("doc")
                .build()
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("OrderItems(OrderId=101,Line=2)", null, null, null)
        def parser = new ODataKeyPredicatesToMongoMatchParser()

        when:
        def flatResult = parser.parse(uriInfo, baseFacade)
        def wrappedResult = parser.parse(uriInfo, wrappedFacade)

        then:
        flatResult.getUsedMongoDocumentProperties() == ["orderId", "line"]
        toJson(flatResult.getStageObject()) == toJson(Document.parse("""{"\$match": {"\$and": [{"orderId": 101}, {"line": 2}]}}"""))

        wrappedResult.getUsedMongoDocumentProperties() == ["doc.orderId", "doc.line"]
        toJson(wrappedResult.getStageObject()) == toJson(Document.parse("""{"\$match": {"\$and": [{"doc.orderId": 101}, {"doc.line": 2}]}}"""))
    }

    def "should preserve ObjectId mapped type when rootMongoPath decorator is used"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_key_predicates.xml")
        def oidHex = "507f1f77bcf86cd799439011"
        def baseFacade = (DefaultEdmMongoContextFacade) buildProductObjectIdFacade(edm, "objectId")
        def wrappedFacade = DefaultEdmMongoContextFacade.builder()
                .withDefaultEdmMongoContextFacade(baseFacade)
                .withRootMongoPath("wrapper")
                .build()
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("Products('${oidHex}')", null, null, null)
        def parser = new ODataKeyPredicatesToMongoMatchParser()

        when:
        def result = parser.parse(uriInfo, wrappedFacade)

        then:
        result.getUsedMongoDocumentProperties() == ["wrapper._id"]
        ((Document) result.getQueryObject()).get("wrapper._id") == new ObjectId(oidHex)
    }

    def "should resolve parameter aliases for single and composite keys"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_key_predicates.xml")
        def oidHex = "507f1f77bcf86cd799439011"
        def productFacade = buildProductObjectIdFacade(edm)
        def orderItemFacade = buildOrderItemNestedIdFacade(edm)
        def parser = new ODataKeyPredicatesToMongoMatchParser()

        UriInfo singleAliasUri = new Parser(edm, OData.newInstance())
                .parseUri("Products(@p1)", "@p1='${oidHex}'", null, null)
        UriInfo compositeAliasUri = new Parser(edm, OData.newInstance())
                .parseUri("OrderItems(OrderId=@p1,Line=@p2)", "@p1=101&@p2=2", null, null)
        UriInfo negativeAliasUri = new Parser(edm, OData.newInstance())
                .parseUri("OrderItems(OrderId=@p1,Line=@p2)", "@p1=-101&@p2=2", null, null)

        when:
        def singleResult = parser.parse(singleAliasUri, productFacade)
        def compositeResult = parser.parse(compositeAliasUri, orderItemFacade)
        def negativeResult = parser.parse(negativeAliasUri, orderItemFacade)

        then:
        toJson(singleResult.getStageObject()) == toJson(Document.parse("""{"\$match": {"_id": {"\$oid": "${oidHex}"}}}"""))
        toJson(compositeResult.getStageObject()) == toJson(Document.parse("""{"\$match": {"\$and": [{"_id.orderId": 101}, {"_id.line": 2}]}}"""))
        toJson(negativeResult.getStageObject()) == toJson(Document.parse("""{"\$match": {"\$and": [{"_id.orderId": -101}, {"_id.line": 2}]}}"""))
    }

    def "should resolve manually constructed alias parameter via UriInfo.getValueForAlias when expression is null"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_key_predicates.xml")
        EdmEntityType productType = edm.getEntityType(new FullQualifiedName("MyService", "Product"))
        def oidHex = "507f1f77bcf86cd799439011"
        def facade = buildProductObjectIdFacade(edm)
        UriParameter aliasParam = new UriParameterImpl().setName("id").setAlias("@p1").setText("@p1")
        UriInfo uriInfo = Mock(UriInfo) {
            getValueForAlias("@p1") >> "'${oidHex}'"
        }
        def parser = new ODataKeyPredicatesToMongoMatchParser()

        when:
        def result = parser.parse(productType, [aliasParam], uriInfo, facade, null)

        then:
        ((Document) result.getQueryObject()).get("_id") == new ObjectId(oidHex)
    }

    def "should extract origin key predicate for navigation-origin URI and support UriResourceEntitySet overload"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_key_predicates.xml")
        def oidHex = "507f1f77bcf86cd799439011"
        def facade = buildProductObjectIdFacade(edm)
        UriInfo navUriInfo = new Parser(edm, OData.newInstance())
                .parseUri("Products('${oidHex}')/category", null, null, null)
        UriResourceEntitySet entitySetResource = (UriResourceEntitySet) navUriInfo.getUriResourceParts().get(0)
        def parser = new ODataKeyPredicatesToMongoMatchParser()

        when:
        def fromUriInfo = parser.parse(navUriInfo, facade)
        def fromEntitySet = parser.parse(entitySetResource, facade)

        then:
        fromUriInfo == fromEntitySet
        ((Document) fromUriInfo.getQueryObject()).get("_id") == new ObjectId(oidHex)
    }

    def "should return empty result for empty/null key predicates or collection URI without keys"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_key_predicates.xml")
        EdmEntityType productType = edm.getEntityType(new FullQualifiedName("MyService", "Product"))
        UriInfo collectionUri = new Parser(edm, OData.newInstance())
                .parseUri("Products", "\$select=name", null, null)
        def parser = new ODataKeyPredicatesToMongoMatchParser()

        when:
        def r1 = parser.parse(productType, [])
        def r2 = parser.parse(productType, null)
        def r3 = parser.parse(collectionUri)

        then:
        r1 == DefaultKeyPredicateOperatorResult.empty()
        r2 == DefaultKeyPredicateOperatorResult.empty()
        r3 == DefaultKeyPredicateOperatorResult.empty()
        r1.getStageObjects().isEmpty()
        r1.getQueryObject() == null
        r1.getStageObject() == null
    }

    def "should support custom ODataToBsonConverter and LiteralToBsonConverter"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_key_predicates.xml")
        EdmEntityType productType = edm.getEntityType(new FullQualifiedName("MyService", "Product"))
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("Products('prefix_507f1f77bcf86cd799439011')", null, null, null)
        UriResourceEntitySet entitySet = (UriResourceEntitySet) uriInfo.getUriResourceParts().get(0)
        def facade = DefaultEdmMongoContextFacade.builder().build()
        def parser = new ODataKeyPredicatesToMongoMatchParser()

        ODataToBsonConverter customBsonConverter = new DefaultODataToBsonConverter() {
            @Override
            Object toBsonValue(Object value, String type) {
                if ("Edm.String".equals(type) && value instanceof String && ((String) value).startsWith("prefix_")) {
                    return new ObjectId(((String) value).substring("prefix_".length()))
                }
                return super.toBsonValue(value, type)
            }
        }
        LiteralToBsonConverter customLiteralConverter = new DefaultLiteralToBsonConverter() {
            @Override
            Bson convert(Literal lit) {
                Bson converted = super.convert(lit)
                if (converted instanceof Document) {
                    def v = ((Document) converted).get('$odata.literal')
                    if (v instanceof String && v.startsWith("prefix_")) {
                        return new Document('$odata.literal', v.substring("prefix_".length()))
                    }
                }
                return converted
            }
        }

        when:
        def resWithBsonConverter = parser.parse(productType, entitySet.getKeyPredicates(), facade, customBsonConverter)
        def resWithLiteralConverter = parser.parse(
                uriInfo,
                facade,
                DefaultMongoFilterVisitorCommonContext.builder()
                        .withLiteralToBsonConverter(customLiteralConverter)
                        .build())

        then:
        ((Document) resWithBsonConverter.getQueryObject()).get("id") == new ObjectId("507f1f77bcf86cd799439011")
        ((Document) resWithLiteralConverter.getQueryObject()).get("id") == "507f1f77bcf86cd799439011"
    }

    def "should fail explicitly for invalid ObjectId hex string"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_key_predicates.xml")
        def facade = buildProductObjectIdFacade(edm)
        UriInfo uriInfo = new Parser(edm, OData.newInstance())
                .parseUri("Products('not-a-valid-object-id')", null, null, null)
        def parser = new ODataKeyPredicatesToMongoMatchParser()

        when:
        parser.parse(uriInfo, facade)

        then:
        def ex = thrown(ODataApplicationException)
        ex.getStatusCode() == 400
        ex.getMessage().contains("id")
        ex.getMessage().contains("ObjectId")
    }

    def "should fail explicitly for unknown key property or non-key property on EdmEntityType"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_key_predicates.xml")
        EdmEntityType productType = edm.getEntityType(new FullQualifiedName("MyService", "Product"))
        def parser = new ODataKeyPredicatesToMongoMatchParser()

        when: "unknown property"
        parser.parse(productType, [new UriParameterImpl().setName("nonExistentKey").setText("'abc'")])

        then:
        def ex1 = thrown(ODataApplicationException)
        ex1.getStatusCode() == 400
        ex1.getMessage().contains("Unknown key property 'nonExistentKey'")

        when: "declared property that is not part of entity key"
        parser.parse(productType, [new UriParameterImpl().setName("name").setText("'Widget'")])

        then:
        def ex2 = thrown(ODataApplicationException)
        ex2.getStatusCode() == 400
        ex2.getMessage().contains("Unknown key property 'name'")
    }

    @Unroll
    def "should fail explicitly with 400 ODataApplicationException for invalid literal '#badText' on #entityTypeName.#keyName"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_key_predicates.xml")
        EdmEntityType entityType = edm.getEntityType(new FullQualifiedName("MyService", entityTypeName))
        def parser = new ODataKeyPredicatesToMongoMatchParser()
        def param = new UriParameterImpl().setName(keyName).setText(badText)

        when:
        parser.parse(entityType, [param])

        then:
        def ex = thrown(ODataApplicationException)
        ex.getStatusCode() == 400

        where:
        entityTypeName         | keyName     | badText
        "Category"             | "id"        | "'not-an-int'"
        "Category"             | "id"        | "999999999999999"
        "Category"             | "id"        | "12.34"
        "LongEntity"           | "id"        | "'not-a-long'"
        "LongEntity"           | "id"        | "12.34"
        "GuidEntity"           | "id"        | "not-a-uuid"
        "DateEntity"           | "eventDate" | "2025-99-99"
        "DateTimeOffsetEntity" | "createdAt" | "not-a-timestamp"
        "Product"              | "id"        | "12345"
        "Product"              | "id"        | null
        "Product"              | "id"        | "@missingAlias"
    }

    def "should reject duplicate key parameters and null arguments"() {
        given:
        Edm edm = loadEmdProvider("edm/edm_key_predicates.xml")
        EdmEntityType orderItemType = edm.getEntityType(new FullQualifiedName("MyService", "OrderItem"))
        def parser = new ODataKeyPredicatesToMongoMatchParser()

        when:
        parser.parse(orderItemType, [
                new UriParameterImpl().setName("OrderId").setText("1"),
                new UriParameterImpl().setName("OrderId").setText("2")
        ])

        then:
        def dupEx = thrown(ODataApplicationException)
        dupEx.getStatusCode() == 400
        dupEx.getMessage().contains("Duplicate key predicate")

        when:
        parser.parse((UriInfo) null)

        then:
        thrown(IllegalArgumentException)

        when:
        parser.parse((UriResourceEntitySet) null)

        then:
        thrown(IllegalArgumentException)

        when:
        parser.parse(orderItemType, [new UriParameterImpl().setName("OrderId").setText("1")], (EdmMongoContextFacade) null)

        then:
        thrown(IllegalArgumentException)
    }
}
