package com.github.starnowski.jamolingo.compat.driver.operators.order;

import com.github.starnowski.jamolingo.AbstractItTest;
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
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.apache.olingo.commons.api.edm.Edm;
import org.apache.olingo.server.api.OData;
import org.apache.olingo.server.api.uri.UriInfo;
import org.apache.olingo.server.core.uri.parser.Parser;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

@QuarkusTest
@QuarkusTestResource(value = EmbeddedMongoResource.class, restrictToAnnotatedClass = true)
public class UrlParserOrderByOperatorTest extends AbstractItTest {

  @Inject MongoClient mongoClient;

  @ParameterizedTest
  @MethodSource("provideShouldReturnSortedDocuments")
  @MongoSetup(
      mongoDocuments = {
        @MongoDocument(
            database = "testdb",
            collection = "Items",
            bsonFilePath = "bson/edm1.json"), // plainString: "example1"
        @MongoDocument(
            database = "testdb",
            collection = "Items",
            bsonFilePath = "bson/edm3.json"), // plainString: "Sample String"
        @MongoDocument(
            database = "testdb",
            collection = "Items",
            bsonFilePath = "bson/edm5.json") // plainString: "another example"
      })
  public void shouldReturnSortedDocumentsUsingUrlParser(
      String orderByClause, String[] expectedOrder) throws Exception {
    // GIVEN
    MongoDatabase database = mongoClient.getDatabase("testdb");
    MongoCollection<Document> collection = database.getCollection("Items");
    Edm edm = loadEmdProvider("edm/edm1.xml");

    UriInfo uriInfo =
        new Parser(edm, OData.newInstance())
            .parseUri("Items", "$orderby=" + orderByClause, null, null);
    UrlParserContext context =
        DefaultUrlParserContext.builder().addMode(UrlParserMode.LIST).build();
    UrlParser parser = new UrlParser();

    // WHEN
    List<UrlResult> urlResults = parser.parse(uriInfo, context);
    Assertions.assertEquals(1, urlResults.size());
    UrlResult result = urlResults.get(0);
    Assertions.assertEquals(OlingoOperatorType.URL_LIST, result.getOperatorType());
    Assertions.assertFalse(result.getNestedOperatorResults().isEmpty());
    List<Bson> pipeline = new ArrayList<>(result.getStageObjects());

    List<Document> results = new ArrayList<>();
    collection.aggregate(pipeline).into(results);

    // THEN
    Assertions.assertEquals(expectedOrder.length, results.size());
    for (int i = 0; i < expectedOrder.length; i++) {
      Assertions.assertEquals(expectedOrder[i], results.get(i).getString("plainString"));
    }
  }

  private static Stream<Arguments> provideShouldReturnSortedDocuments() {
    return Stream.of(
        Arguments.of(
            "plainString asc", new String[] {"Sample String", "another example", "example1"}),
        Arguments.of(
            "plainString desc", new String[] {"example1", "another example", "Sample String"}));
  }
}
