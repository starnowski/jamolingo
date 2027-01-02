package com.github.starnowski.jamolingo.compat.driver.operators.key;

import static com.github.starnowski.jamolingo.AbstractItTest.TEST_DATABASE;

import com.github.starnowski.jamolingo.AbstractItTest;
import com.github.starnowski.jamolingo.common.beans.KeyValue;
import com.github.starnowski.jamolingo.core.api.EdmMongoContextFacade;
import com.github.starnowski.jamolingo.core.context.DefaultEdmMongoContextFacade;
import com.github.starnowski.jamolingo.core.context.EntityPropertiesMongoPathContextBuilder;
import com.github.starnowski.jamolingo.core.mapping.EntityMapping;
import com.github.starnowski.jamolingo.core.mapping.ODataMongoMapping;
import com.github.starnowski.jamolingo.core.mapping.ODataMongoMappingFactory;
import com.github.starnowski.jamolingo.core.operators.expand.ODataExpandToMongoAggregationPipelineParser;
import com.github.starnowski.jamolingo.core.operators.key.KeyPredicateOperatorResult;
import com.github.starnowski.jamolingo.core.operators.key.ODataKeyPredicatesToMongoMatchParser;
import com.github.starnowski.jamolingo.core.operators.url.DefaultUrlParserContext;
import com.github.starnowski.jamolingo.core.operators.url.UrlParser;
import com.github.starnowski.jamolingo.core.operators.url.UrlParserContext;
import com.github.starnowski.jamolingo.core.operators.url.UrlParserMode;
import com.github.starnowski.jamolingo.core.operators.url.UrlResult;
import com.github.starnowski.jamolingo.junit5.MongoDocument;
import com.github.starnowski.jamolingo.junit5.MongoSetup;
import com.github.starnowski.jamolingo.test.utils.quarkus.EmbeddedMongoResource;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoCollection;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.olingo.commons.api.edm.Edm;
import org.apache.olingo.server.api.OData;
import org.apache.olingo.server.api.uri.UriInfo;
import org.apache.olingo.server.core.uri.parser.Parser;
import org.bson.Document;
import org.bson.UuidRepresentation;
import org.bson.codecs.UuidCodecProvider;
import org.bson.codecs.configuration.CodecRegistries;
import org.bson.codecs.configuration.CodecRegistry;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

@MongoSetup(
    batchInsertToCollection = true,
    mongoDocuments = {
      @MongoDocument(
          database = TEST_DATABASE,
          collection = KeyPredicateOperatorIntegrationTest.PRODUCTS_COLLECTION,
          bsonFilePath = "bson/key/product1.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = KeyPredicateOperatorIntegrationTest.PRODUCTS_COLLECTION,
          bsonFilePath = "bson/key/product2.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = KeyPredicateOperatorIntegrationTest.ORDER_ITEMS_NESTED_COLLECTION,
          bsonFilePath = "bson/key/order_item_nested_1.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = KeyPredicateOperatorIntegrationTest.ORDER_ITEMS_NESTED_COLLECTION,
          bsonFilePath = "bson/key/order_item_nested_2.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = KeyPredicateOperatorIntegrationTest.ORDER_ITEMS_FLAT_COLLECTION,
          bsonFilePath = "bson/key/order_item_flat_1.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = KeyPredicateOperatorIntegrationTest.ORDER_ITEMS_FLAT_COLLECTION,
          bsonFilePath = "bson/key/order_item_flat_2.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = KeyPredicateOperatorIntegrationTest.STRING_KEY_COLLECTION,
          bsonFilePath = "bson/key/string_key_1.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = KeyPredicateOperatorIntegrationTest.LONG_KEY_COLLECTION,
          bsonFilePath = "bson/key/long_entity_1.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = KeyPredicateOperatorIntegrationTest.GUID_KEY_COLLECTION,
          bsonFilePath = "bson/key/guid_entity_1.json")
    })
@QuarkusTest
@QuarkusTestResource(value = EmbeddedMongoResource.class, restrictToAnnotatedClass = true)
public class KeyPredicateOperatorIntegrationTest extends AbstractItTest {

  static final String PRODUCTS_COLLECTION = "key_products";
  static final String ORDER_ITEMS_NESTED_COLLECTION = "key_order_items_nested";
  static final String ORDER_ITEMS_FLAT_COLLECTION = "key_order_items_flat";
  static final String STRING_KEY_COLLECTION = "key_string_products";
  static final String LONG_KEY_COLLECTION = "key_long_entities";
  static final String GUID_KEY_COLLECTION = "key_guid_entities";

  @Inject MongoClient mongoClient;

  private MongoCollection<Document> collection(String name) {
    CodecRegistry codecRegistry =
        CodecRegistries.fromRegistries(
            CodecRegistries.fromProviders(new UuidCodecProvider(UuidRepresentation.STANDARD)),
            mongoClient.getCodecRegistry());
    return mongoClient
        .getDatabase(TEST_DATABASE)
        .getCollection(name)
        .withCodecRegistry(codecRegistry);
  }

  private EdmMongoContextFacade productObjectIdFacade(Edm edm) {
    ODataMongoMapping mapping = new ODataMongoMappingFactory().build(edm.getSchema("MyService"));
    EntityMapping entityMapping = mapping.getEntities().get("Product");
    entityMapping.getProperties().get("id").withMongoName("_id").withType("objectId");
    return DefaultEdmMongoContextFacade.builder()
        .withEntityPropertiesMongoPathContext(
            new EntityPropertiesMongoPathContextBuilder().build(entityMapping))
        .build();
  }

  private EdmMongoContextFacade orderItemNestedIdFacade(Edm edm) {
    ODataMongoMapping mapping = new ODataMongoMappingFactory().build(edm.getSchema("MyService"));
    EntityMapping entityMapping = mapping.getEntities().get("OrderItem");
    entityMapping.getProperties().get("OrderId").withMongoPath("_id.orderId");
    entityMapping.getProperties().get("Line").withMongoPath("_id.line");
    return DefaultEdmMongoContextFacade.builder()
        .withEntityPropertiesMongoPathContext(
            new EntityPropertiesMongoPathContextBuilder().build(entityMapping))
        .build();
  }

  private EdmMongoContextFacade orderItemFlatFacade(Edm edm) {
    ODataMongoMapping mapping = new ODataMongoMappingFactory().build(edm.getSchema("MyService"));
    EntityMapping entityMapping = mapping.getEntities().get("OrderItem");
    entityMapping.getProperties().get("OrderId").withMongoName("orderId");
    entityMapping.getProperties().get("Line").withMongoName("line");
    return DefaultEdmMongoContextFacade.builder()
        .withEntityPropertiesMongoPathContext(
            new EntityPropertiesMongoPathContextBuilder().build(entityMapping))
        .build();
  }

  private EdmMongoContextFacade simpleIdToMongoIdFacade(Edm edm, String entityName) {
    ODataMongoMapping mapping = new ODataMongoMappingFactory().build(edm.getSchema("MyService"));
    EntityMapping entityMapping = mapping.getEntities().get(entityName);
    entityMapping.getProperties().get("id").withMongoName("_id");
    return DefaultEdmMongoContextFacade.builder()
        .withEntityPropertiesMongoPathContext(
            new EntityPropertiesMongoPathContextBuilder().build(entityMapping))
        .build();
  }

  @Test
  public void shouldRetrieveSingleEntityByObjectIdKeyViaParserAndUrlParser() throws Exception {
    Edm edm = loadEmdProvider("edm/edm_key_predicates.xml");
    EdmMongoContextFacade facade = productObjectIdFacade(edm);
    String oidHex = "507f1f77bcf86cd799439011";

    UriInfo uriInfo =
        new Parser(edm, OData.newInstance())
            .parseUri("Products('" + oidHex + "')", "$select=name,price", null, null);

    ODataKeyPredicatesToMongoMatchParser keyParser = new ODataKeyPredicatesToMongoMatchParser();
    KeyPredicateOperatorResult keyResult = keyParser.parse(uriInfo, facade);

    List<Document> findDocs =
        collection(PRODUCTS_COLLECTION).find(keyResult.getQueryObject()).into(new ArrayList<>());
    Assertions.assertEquals(1, findDocs.size());
    Assertions.assertEquals(new ObjectId(oidHex), findDocs.get(0).getObjectId("_id"));
    Assertions.assertEquals("Laptop", findDocs.get(0).getString("name"));

    List<Document> aggDocs =
        collection(PRODUCTS_COLLECTION)
            .aggregate(keyResult.getStageObjects())
            .into(new ArrayList<>());
    Assertions.assertEquals(1, aggDocs.size());
    Assertions.assertEquals("Laptop", aggDocs.get(0).getString("name"));

    UrlParser urlParser = new UrlParser();
    UrlParserContext urlContext =
        DefaultUrlParserContext.builder()
            .addMode(UrlParserMode.LIST)
            .withEdmMongoContextFacade(facade)
            .withIncludeKeyPredicates(true)
            .build();
    UrlResult urlResult = urlParser.parse(uriInfo, urlContext).get(0);
    List<Document> urlDocs =
        collection(PRODUCTS_COLLECTION)
            .aggregate(urlResult.getStageObjects())
            .into(new ArrayList<>());
    Assertions.assertEquals(1, urlDocs.size());
    Assertions.assertEquals("Laptop", urlDocs.get(0).getString("name"));
    Assertions.assertEquals(1299, urlDocs.get(0).getInteger("price"));
  }

  @Test
  public void shouldRetrieveSingleEntityByParameterAliasObjectIdKey() throws Exception {
    Edm edm = loadEmdProvider("edm/edm_key_predicates.xml");
    EdmMongoContextFacade facade = productObjectIdFacade(edm);
    String oidHex = "507f1f77bcf86cd799439012";

    UriInfo uriInfo =
        new Parser(edm, OData.newInstance())
            .parseUri("Products(@p1)", "@p1='" + oidHex + "'", null, null);

    KeyPredicateOperatorResult keyResult =
        new ODataKeyPredicatesToMongoMatchParser().parse(uriInfo, facade);
    List<Document> docs =
        collection(PRODUCTS_COLLECTION)
            .aggregate(keyResult.getStageObjects())
            .into(new ArrayList<>());

    Assertions.assertEquals(1, docs.size());
    Assertions.assertEquals("Mouse", docs.get(0).getString("name"));
  }

  @Test
  public void shouldRetrieveCompositeKeyEntityMappedToNestedIdWithExpand() throws Exception {
    Edm edm = loadEmdProvider("edm/edm_key_predicates.xml");
    EdmMongoContextFacade orderItemFacade = orderItemNestedIdFacade(edm);
    EdmMongoContextFacade productFacade = productObjectIdFacade(edm);

    UriInfo uriInfo =
        new Parser(edm, OData.newInstance())
            .parseUri("OrderItems(OrderId=101,Line=2)", "$expand=Product", null, null);

    ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext expandContext =
        ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
            .withRootEdmMongoContextFacade(orderItemFacade)
            .withEdmTypeMapping(Map.of("MyService.Product", productFacade))
            .withEdmTablesToMongoDBCollections(
                Map.of(new KeyValue<>("MyService", "Product"), PRODUCTS_COLLECTION))
            .build();

    UrlResult urlResult =
        new UrlParser()
            .parse(
                uriInfo,
                DefaultUrlParserContext.builder()
                    .withEdmMongoContextFacade(orderItemFacade)
                    .withExpandParserContext(expandContext)
                    .withIncludeKeyPredicates(true)
                    .build())
            .get(0);

    List<Document> docs =
        collection(ORDER_ITEMS_NESTED_COLLECTION)
            .aggregate(urlResult.getStageObjects())
            .into(new ArrayList<>());

    Assertions.assertEquals(1, docs.size());
    Document item = docs.get(0);
    Assertions.assertEquals(5, item.getInteger("quantity"));
    Document idDoc = item.get("_id", Document.class);
    Assertions.assertEquals(101, idDoc.getInteger("orderId"));
    Assertions.assertEquals(2, idDoc.getInteger("line"));
    Document expandedProduct = item.get("Product", Document.class);
    Assertions.assertNotNull(expandedProduct);
    Assertions.assertEquals("Mouse", expandedProduct.getString("name"));
  }

  @Test
  public void shouldRetrieveCompositeKeyEntityMappedToFlatFields() throws Exception {
    Edm edm = loadEmdProvider("edm/edm_key_predicates.xml");
    EdmMongoContextFacade flatFacade = orderItemFlatFacade(edm);

    UriInfo uriInfo =
        new Parser(edm, OData.newInstance())
            .parseUri("OrderItems(OrderId=101,Line=1)", null, null, null);

    KeyPredicateOperatorResult result =
        new ODataKeyPredicatesToMongoMatchParser().parse(uriInfo, flatFacade);
    List<Document> docs =
        collection(ORDER_ITEMS_FLAT_COLLECTION)
            .aggregate(result.getStageObjects())
            .into(new ArrayList<>());

    Assertions.assertEquals(1, docs.size());
    Assertions.assertEquals(1, docs.get(0).getInteger("_id"));
    Assertions.assertEquals(1, docs.get(0).getInteger("quantity"));
  }

  @Test
  public void shouldRetrieveEntitiesByUtf8EscapedStringInt64AndGuidKeys() throws Exception {
    Edm edm = loadEmdProvider("edm/edm_key_predicates.xml");
    ODataKeyPredicatesToMongoMatchParser keyParser = new ODataKeyPredicatesToMongoMatchParser();

    // UTF-8 + escaped single quote (percent-encoded UTF-8 per RFC 3986 for Olingo URI parser)
    UriInfo stringUri =
        new Parser(edm, OData.newInstance())
            .parseUri(
                "Products('O''Reilly-%C5%81%C3%B3d%C5%BA-%E6%97%A5%E6%9C%AC%E8%AA%9E')",
                null, null, null);
    KeyPredicateOperatorResult stringResult =
        keyParser.parse(stringUri, simpleIdToMongoIdFacade(edm, "Product"));
    List<Document> stringDocs =
        collection(STRING_KEY_COLLECTION)
            .aggregate(stringResult.getStageObjects())
            .into(new ArrayList<>());
    Assertions.assertEquals(1, stringDocs.size());
    Assertions.assertEquals("Unicode & Apostrophe Product", stringDocs.get(0).getString("name"));

    // Edm.Int64 max value
    UriInfo longUri =
        new Parser(edm, OData.newInstance())
            .parseUri("LongEntities(9223372036854775807)", null, null, null);
    KeyPredicateOperatorResult longResult =
        keyParser.parse(longUri, simpleIdToMongoIdFacade(edm, "LongEntity"));
    List<Document> longDocs =
        collection(LONG_KEY_COLLECTION)
            .aggregate(longResult.getStageObjects())
            .into(new ArrayList<>());
    Assertions.assertEquals(1, longDocs.size());
    Assertions.assertEquals("MaxLong", longDocs.get(0).getString("label"));

    // Edm.Guid
    UriInfo guidUri =
        new Parser(edm, OData.newInstance())
            .parseUri("GuidEntities(b921f1dd-3cbc-0495-fdab-8cd14d33f0aa)", null, null, null);
    KeyPredicateOperatorResult guidResult =
        keyParser.parse(guidUri, simpleIdToMongoIdFacade(edm, "GuidEntity"));
    List<Document> guidDocs =
        collection(GUID_KEY_COLLECTION)
            .aggregate(guidResult.getStageObjects())
            .into(new ArrayList<>());
    Assertions.assertEquals(1, guidDocs.size());
    Assertions.assertEquals("StandardUUID", guidDocs.get(0).getString("label"));
  }
}
