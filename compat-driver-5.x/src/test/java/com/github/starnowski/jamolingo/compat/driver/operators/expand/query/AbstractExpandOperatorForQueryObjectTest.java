package com.github.starnowski.jamolingo.compat.driver.operators.expand.query;

import com.github.starnowski.jamolingo.AbstractItTest;
import com.github.starnowski.jamolingo.common.beans.KeyValue;
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType;
import com.github.starnowski.jamolingo.core.operators.expand.ExpandOperatorResult;
import com.github.starnowski.jamolingo.core.operators.expand.ODataExpandToMongoAggregationPipelineParser;
import com.github.starnowski.jamolingo.core.operators.url.DefaultUrlParserContext;
import com.github.starnowski.jamolingo.core.operators.url.UrlParser;
import com.github.starnowski.jamolingo.core.operators.url.UrlParserContext;
import com.github.starnowski.jamolingo.core.operators.url.UrlParserMode;
import com.github.starnowski.jamolingo.core.operators.url.UrlResult;
import com.github.starnowski.jamolingo.test.utils.quarkus.EmbeddedMongoResource;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.util.*;
import java.util.stream.Collectors;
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
import org.junit.jupiter.api.Assertions;

@QuarkusTest
@QuarkusTestResource(value = EmbeddedMongoResource.class, restrictToAnnotatedClass = true)
public abstract class AbstractExpandOperatorForQueryObjectTest extends AbstractItTest {

  @Inject protected MongoClient mongoClient;

  protected void shouldReturnExpectedDocumentsBasedOnQueryObjectForFilterOperator(
      String filter,
      Set<String> expectedPlainStrings,
      Map<KeyValue<String, String>, String> edmTablesToMongoDBCollections,
      int rootDocumentId)
      throws UriValidationException,
          UriParserException,
          XMLStreamException,
          ExpressionVisitException,
          ODataApplicationException {
    // plainString
    // GIVEN
    MongoDatabase database = mongoClient.getDatabase("testdb");
    MongoCollection<Document> collection = database.getCollection("examples");
    Edm edm = loadEmdProvider("edm/edm7_graph_lookup.xml");
    UriInfo uriInfo =
        new Parser(edm, OData.newInstance())
            .parseUri(
                "examples2",
                "$filter=_id eq 100&$expand=children($filter=" + filter + ";$levels=2)",
                null,
                null);
    ODataExpandToMongoAggregationPipelineParser tested =
        new ODataExpandToMongoAggregationPipelineParser();

    // WHEN
    ExpandOperatorResult result =
        tested.parse(
            uriInfo.getExpandOption(),
            ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .withEdmTablesToMongoDBCollections(edmTablesToMongoDBCollections)
                .build());
    List<Bson> pipeline = new ArrayList<>();
    pipeline.add(new Document("$match", new Document("_id", rootDocumentId)));
    pipeline.addAll(result.getStageObjects());
    List<Document> results = collection.aggregate(pipeline).into(new ArrayList<>());
    System.out.println(wrapBsonList(pipeline).toJson());

    // THEN
    Set<String> actual =
        results.get(0).getList("children", Document.class, List.of()).stream()
            .map(d -> d.get("plainString"))
            .filter(Objects::nonNull)
            .map(s -> (String) s)
            .collect(Collectors.toSet());
    Assertions.assertEquals(expectedPlainStrings, actual);
  }

  protected Document wrapBsonList(List<org.bson.conversions.Bson> docs) {
    return new Document("value", docs);
  }

  protected void shouldReturnExpectedDocumentsBasedOnLookupWithPipelineForFilterOperator(
      String filter,
      Set<String> expectedPlainStrings,
      Map<KeyValue<String, String>, String> edmTablesToMongoDBCollections,
      int rootDocumentId,
      boolean addLevel)
      throws UriValidationException,
          UriParserException,
          XMLStreamException,
          ExpressionVisitException,
          ODataApplicationException {
    // plainString
    // GIVEN
    MongoDatabase database = mongoClient.getDatabase("testdb");
    MongoCollection<Document> collection = database.getCollection("examples");
    Edm edm = loadEmdProvider("edm/edm7_graph_lookup.xml");
    UriInfo uriInfo =
        new Parser(edm, OData.newInstance())
            .parseUri(
                "examples2",
                "$filter=_id eq 100&$expand=children($filter="
                    + filter
                    + (addLevel ? ";$levels=1" : "")
                    + ")",
                null,
                null);
    ODataExpandToMongoAggregationPipelineParser tested =
        new ODataExpandToMongoAggregationPipelineParser();

    // WHEN
    ExpandOperatorResult result =
        tested.parse(
            uriInfo.getExpandOption(),
            ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                .withEdmTablesToMongoDBCollections(edmTablesToMongoDBCollections)
                .build());
    List<Bson> pipeline = new ArrayList<>();
    pipeline.add(new Document("$match", new Document("_id", rootDocumentId)));
    pipeline.addAll(result.getStageObjects());
    List<Document> results = collection.aggregate(pipeline).into(new ArrayList<>());
    System.out.println(wrapBsonList(pipeline).toJson());

    // THEN
    Set<String> actual =
        results.get(0).getList("children", Document.class, List.of()).stream()
            .map(d -> d.get("plainString"))
            .filter(Objects::nonNull)
            .map(s -> (String) s)
            .collect(Collectors.toSet());
    Assertions.assertEquals(expectedPlainStrings, actual);
  }

  protected void shouldReturnExpectedDocumentsBasedOnQueryObjectForFilterOperatorUsingUrlParser(
      String filter,
      Set<String> expectedPlainStrings,
      Map<KeyValue<String, String>, String> edmTablesToMongoDBCollections,
      int rootDocumentId,
      int levels)
      throws UriValidationException,
          UriParserException,
          XMLStreamException,
          ExpressionVisitException,
          ODataApplicationException {
    // GIVEN
    MongoDatabase database = mongoClient.getDatabase("testdb");
    MongoCollection<Document> collection = database.getCollection("examples");
    Edm edm = loadEmdProvider("edm/edm7_graph_lookup.xml");
    UriInfo uriInfo =
        new Parser(edm, OData.newInstance())
            .parseUri(
                "examples2",
                "$filter=_id eq "
                    + rootDocumentId
                    + "&$expand=children($filter="
                    + filter
                    + ";$levels="
                    + levels
                    + ")",
                null,
                null);
    UrlParserContext context =
        DefaultUrlParserContext.builder()
            .addMode(UrlParserMode.LIST)
            .withExpandParserContext(
                ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.builder()
                    .withEdmTablesToMongoDBCollections(edmTablesToMongoDBCollections)
                    .build())
            .build();
    UrlParser tested = new UrlParser();

    // WHEN
    List<UrlResult> urlResults = tested.parse(uriInfo, context);
    Assertions.assertEquals(1, urlResults.size());
    UrlResult result = urlResults.get(0);
    Assertions.assertEquals(OlingoOperatorType.URL_LIST, result.getOperatorType());
    Assertions.assertEquals(2, result.getNestedOperatorResults().size());
    Assertions.assertEquals(
        OlingoOperatorType.FILTER, result.getNestedOperatorResults().get(0).getOperatorType());
    Assertions.assertEquals(
        OlingoOperatorType.EXPAND, result.getNestedOperatorResults().get(1).getOperatorType());
    Assertions.assertTrue(result.getFacetOperatorResults().isEmpty());

    List<Bson> pipeline = new ArrayList<>(result.getStageObjects());
    List<Document> results = collection.aggregate(pipeline).into(new ArrayList<>());
    System.out.println(wrapBsonList(pipeline).toJson());

    // THEN
    Assertions.assertEquals(1, results.size());
    Set<String> actual =
        results.get(0).getList("children", Document.class, List.of()).stream()
            .map(d -> d.get("plainString"))
            .filter(Objects::nonNull)
            .map(s -> (String) s)
            .collect(Collectors.toSet());
    Assertions.assertEquals(expectedPlainStrings, actual);
  }
}
