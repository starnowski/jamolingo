package com.github.starnowski.jamolingo.compat.driver.operators.select;

import com.github.starnowski.jamolingo.AbstractItTest;
import com.github.starnowski.jamolingo.core.context.DefaultEdmMongoContextFacade;
import com.github.starnowski.jamolingo.core.context.EntityPropertiesMongoPathContextBuilder;
import com.github.starnowski.jamolingo.core.mapping.ODataMongoMappingFactory;
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType;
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
import com.mongodb.client.MongoDatabase;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import javax.xml.stream.XMLStreamException;
import org.apache.olingo.commons.api.edm.Edm;
import org.apache.olingo.server.api.OData;
import org.apache.olingo.server.api.ODataApplicationException;
import org.apache.olingo.server.api.uri.UriInfo;
import org.apache.olingo.server.api.uri.queryoption.expression.ExpressionVisitException;
import org.apache.olingo.server.core.uri.parser.Parser;
import org.apache.olingo.server.core.uri.parser.UriParserException;
import org.apache.olingo.server.core.uri.validator.UriValidationException;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.json.JSONException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.skyscreamer.jsonassert.JSONAssert;

@QuarkusTest
@QuarkusTestResource(value = EmbeddedMongoResource.class, restrictToAnnotatedClass = true)
class UrlParserSelectOperatorTest extends AbstractItTest {

  @Inject MongoClient mongoClient;

  @ParameterizedTest
  @MethodSource("provideShouldReturnExpectedProjectedDocument")
  @MongoSetup(
      mongoDocuments = {
        @MongoDocument(database = "testdb", collection = "Items", bsonFilePath = "bson/edm1.json"),
        @MongoDocument(database = "testdb", collection = "Items", bsonFilePath = "bson/edm3.json"),
        @MongoDocument(database = "testdb", collection = "Items", bsonFilePath = "bson/edm4.json")
      })
  public void shouldReturnExpectedProjectedDocumentUsingUrlParser(
      String edmPath,
      Set<String> selectClause,
      String schema,
      String entityType,
      String entitySet,
      String expectedId,
      String expectedDataPath)
      throws UriValidationException,
          UriParserException,
          XMLStreamException,
          IOException,
          JSONException,
          ODataApplicationException,
          ExpressionVisitException {
    // GIVEN
    MongoDatabase database = mongoClient.getDatabase("testdb");
    MongoCollection<Document> collection = database.getCollection("Items");

    Edm edm = loadEmdProvider(edmPath);
    ODataMongoMappingFactory factory = new ODataMongoMappingFactory();
    var odataMapping = factory.build(edm.getSchema(schema));
    var entityMapping = odataMapping.getEntities().get(entityType);
    EntityPropertiesMongoPathContextBuilder entityPropertiesMongoPathContextBuilder =
        new EntityPropertiesMongoPathContextBuilder();
    var pathContext = entityPropertiesMongoPathContextBuilder.build(entityMapping);

    UriInfo uriInfo =
        new Parser(edm, OData.newInstance())
            .parseUri(entitySet, "$select=" + String.join(",", selectClause), null, null);
    UrlParserContext context =
        DefaultUrlParserContext.builder()
            .addMode(UrlParserMode.LIST)
            .withEdmMongoContextFacade(
                DefaultEdmMongoContextFacade.builder()
                    .withEntityPropertiesMongoPathContext(pathContext)
                    .build())
            .build();
    UrlParser tested = new UrlParser();

    // WHEN
    List<UrlResult> urlResults = tested.parse(uriInfo, context);
    Assertions.assertEquals(1, urlResults.size());
    UrlResult result = urlResults.get(0);
    Assertions.assertEquals(OlingoOperatorType.URL_LIST, result.getOperatorType());
    Assertions.assertFalse(result.getNestedOperatorResults().isEmpty());
    List<Bson> pipeline = new ArrayList<>();
    pipeline.add(new Document("$match", new Document("_id", UUID.fromString(expectedId))));
    pipeline.addAll(result.getStageObjects());

    List<Document> results = new ArrayList<>();
    collection.aggregate(pipeline).into(results);

    // THEN
    Assertions.assertEquals(1, results.size());
    Document actual = results.get(0);
    Document expected = loadDocument(expectedDataPath);
    Assertions.assertEquals(expected, actual);
    JSONAssert.assertEquals(expected.toJson(), actual.toJson(), true);
  }

  private static Stream<Arguments> provideShouldReturnExpectedProjectedDocument() {
    return Stream.of(
        Arguments.of(
            "edm/edm1.xml",
            Set.of("plainString"),
            "Demo",
            "Item",
            "Items",
            "ce124719-3fa3-4b8b-89cd-8bab06b03edc",
            "bson/edm1_case1.json"),
        Arguments.of(
            "edm/edm3_complextype_with_circular_reference_collection.xml",
            Set.of("Addresses"),
            "Demo",
            "Item",
            "Items",
            "123e4567-e89b-12d3-a456-426614174090",
            "bson/edm3_case1.json"),
        Arguments.of(
            "edm/edm4_complextype_with_long_circular_reference.xml",
            Set.of(
                "Definition/ExecutionContext/TriggeredBy",
                "Definition/WorkflowKey",
                "Definition/Steps"),
            "Workflow.Model",
            "WorkflowInstance",
            "WorkflowInstances",
            "550e8400-e29b-41d4-a716-446655440000",
            "bson/edm4_case1.json"),
        Arguments.of(
            "edm/edm3_complextype_with_circular_reference_collection.xml",
            Set.of("plainString", "Name"),
            "Demo",
            "Item",
            "Items",
            "123e4567-e89b-12d3-a456-426614174090",
            "bson/edm3_case2.json"),
        Arguments.of(
            "edm/edm3_complextype_with_circular_reference_collection.xml",
            Set.of("Addresses/City"),
            "Demo",
            "Item",
            "Items",
            "123e4567-e89b-12d3-a456-426614174090",
            "bson/edm3_case3.json"),
        Arguments.of(
            "edm/edm4_complextype_with_long_circular_reference.xml",
            Set.of("InstanceId"),
            "Workflow.Model",
            "WorkflowInstance",
            "WorkflowInstances",
            "550e8400-e29b-41d4-a716-446655440000",
            "bson/edm4_case2.json"),
        Arguments.of(
            "edm/edm4_complextype_with_long_circular_reference.xml",
            Set.of("Definition/Version"),
            "Workflow.Model",
            "WorkflowInstance",
            "WorkflowInstances",
            "550e8400-e29b-41d4-a716-446655440000",
            "bson/edm4_case3.json"));
  }
}
