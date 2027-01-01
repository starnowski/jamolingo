package com.github.starnowski.jamolingo.compat.driver.operators.apply;

import com.github.starnowski.jamolingo.AbstractItTest;
import com.github.starnowski.jamolingo.core.context.DefaultEdmMongoContextFacade;
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType;
import com.github.starnowski.jamolingo.core.operators.apply.ApplyOperatorResult;
import com.github.starnowski.jamolingo.core.operators.apply.ODataApplyToMongoAggregationPipelineParser;
import com.github.starnowski.jamolingo.core.operators.apply.ODataApplyToMongoAtlasSearchPipelineParser;
import com.github.starnowski.jamolingo.core.operators.search.DefaultODataSearchToMongoAtlasSearchOptions;
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchLookupParser;
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchOptions;
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchParser;
import com.github.starnowski.jamolingo.core.operators.search.SearchDocumentForQueryStringFactory;
import com.github.starnowski.jamolingo.core.operators.search.SearchDocumentForQueryStringFactory.QueryStringParsingResult;
import com.github.starnowski.jamolingo.junit5.AtlasSearchIndex;
import com.github.starnowski.jamolingo.junit5.MongoDocument;
import com.github.starnowski.jamolingo.junit5.MongoSetup;
import com.github.starnowski.jamolingo.test.utils.quarkus.MongoAtlasResource;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.olingo.commons.api.edm.Edm;
import org.apache.olingo.server.api.OData;
import org.apache.olingo.server.api.uri.UriInfo;
import org.apache.olingo.server.api.uri.queryoption.search.SearchExpression;
import org.apache.olingo.server.core.uri.parser.Parser;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

@QuarkusTest
@QuarkusTestResource(value = MongoAtlasResource.class, restrictToAnnotatedClass = true)
public class ApplySearchOperatorTest extends AbstractItTest {

  @Inject protected MongoClient mongoClient;

  private static SearchDocumentForQueryStringFactory createSearchDocumentFactory() {
    return new SearchDocumentForQueryStringFactory() {
      @Override
      public Bson build(
          SearchExpression searchExpression,
          QueryStringParsingResult queryStringParsingResult,
          ODataSearchToMongoAtlasSearchOptions options) {
        return new Document("index", "atlas_search_index")
            .append(
                "queryString",
                new Document("query", queryStringParsingResult.getQuery())
                    .append("defaultPath", "plainString"));
      }
    };
  }

  private static ODataSearchToMongoAtlasSearchParser createPrimarySearchParser() {
    return new ODataSearchToMongoAtlasSearchParser(createSearchDocumentFactory());
  }

  private static ODataSearchToMongoAtlasSearchLookupParser createLookupSearchParser() {
    return ODataSearchToMongoAtlasSearchLookupParser.builder()
        .withCollectionName("Items")
        .withAsPropertyName("metaResult")
        .withSearchDocumentFactory(createSearchDocumentFactory())
        .build();
  }

  @ParameterizedTest
  @MethodSource("provideSearchTests")
  @MongoSetup(
      mongoDocuments = {
        @MongoDocument(
            database = "testdb",
            collection = "Items",
            bsonFilePath = "bson/search/search1.json"),
        @MongoDocument(
            database = "testdb",
            collection = "Items",
            bsonFilePath = "bson/search/search2.json")
      },
      atlasSearchIndexes = {
        @AtlasSearchIndex(
            name = "atlas_search_index",
            database = TEST_DATABASE,
            collection = "Items",
            bsonFilePath = "bson/search/default_dynamic_index.json",
            validationProperty = "plainString")
      })
  public void shouldReturnExpectedDocumentsForApplyWithSearchAsFirstItem(
      String search, Set<String> expectedPlainStrings) throws Exception {
    // GIVEN
    MongoDatabase database = mongoClient.getDatabase("testdb");
    MongoCollection<Document> collection = database.getCollection("Items");
    Edm edm = loadEmdProvider("edm/edm6_filter_main.xml");
    UriInfo uriInfo =
        new Parser(edm, OData.newInstance())
            .parseUri("examples2", "$apply=search(" + search + ")", null, null);
    ODataApplyToMongoAggregationPipelineParser tested =
        new ODataApplyToMongoAggregationPipelineParser(
            new ODataApplyToMongoAtlasSearchPipelineParser(
                createPrimarySearchParser(), createLookupSearchParser()));

    // WHEN
    ApplyOperatorResult result =
        tested.parse(uriInfo.getApplyOption(), DefaultEdmMongoContextFacade.builder().build());
    Assertions.assertEquals(OlingoOperatorType.APPLY, result.getOperatorType());
    Assertions.assertEquals(
        List.of(OlingoOperatorType.SEARCH),
        result.getNestedOperatorResults().stream()
            .map(r -> r.getOperatorType())
            .collect(Collectors.toList()));
    List<Bson> pipeline = new ArrayList<>(result.getStageObjects());
    System.out.println(new Document("pipeline", pipeline).toJson());

    // THEN
    List<Document> results =
        executeWithAtlasRetry(collection, pipeline, expectedPlainStrings.size());
    Assertions.assertEquals(expectedPlainStrings.size(), results.size());
    Set<String> actual = extractPlainStrings(results);
    Assertions.assertEquals(expectedPlainStrings, actual);
  }

  @Test
  @MongoSetup(
      mongoDocuments = {
        @MongoDocument(
            database = "testdb",
            collection = "Items",
            bsonFilePath = "bson/search/search1.json"),
        @MongoDocument(
            database = "testdb",
            collection = "Items",
            bsonFilePath = "bson/search/search2.json")
      },
      atlasSearchIndexes = {
        @AtlasSearchIndex(
            name = "atlas_search_index",
            database = TEST_DATABASE,
            collection = "Items",
            bsonFilePath = "bson/search/default_dynamic_index.json",
            validationProperty = "plainString")
      })
  public void shouldReturnExpectedDocumentsForApplyWithSearchAndDefaultScore() throws Exception {
    // GIVEN
    MongoDatabase database = mongoClient.getDatabase("testdb");
    MongoCollection<Document> collection = database.getCollection("Items");
    Edm edm = loadEmdProvider("edm/edm6_filter_main.xml");
    UriInfo uriInfo =
        new Parser(edm, OData.newInstance())
            .parseUri("examples2", "$apply=search(search)", null, null);
    ODataSearchToMongoAtlasSearchOptions options =
        new DefaultODataSearchToMongoAtlasSearchOptions();
    options.setDefaultTextScore(0.01d);
    ODataApplyToMongoAggregationPipelineParser tested =
        new ODataApplyToMongoAggregationPipelineParser(
            new ODataApplyToMongoAtlasSearchPipelineParser(
                createPrimarySearchParser(), createLookupSearchParser(), options));

    // WHEN
    ApplyOperatorResult result =
        tested.parse(uriInfo.getApplyOption(), DefaultEdmMongoContextFacade.builder().build());
    List<Bson> pipeline = new ArrayList<>(result.getStageObjects());
    System.out.println(new Document("pipeline", pipeline).toJson());

    // THEN
    List<Document> results = executeWithAtlasRetryNonEmpty(collection, pipeline);
    Assertions.assertFalse(results.isEmpty());
  }

  @ParameterizedTest
  @MethodSource("provideChainedAfterSearchApplyTests")
  @MongoSetup(
      mongoDocuments = {
        @MongoDocument(
            database = "testdb",
            collection = "Items",
            bsonFilePath = "bson/search/search1.json"),
        @MongoDocument(
            database = "testdb",
            collection = "Items",
            bsonFilePath = "bson/search/search2.json")
      },
      atlasSearchIndexes = {
        @AtlasSearchIndex(
            name = "atlas_search_index",
            database = TEST_DATABASE,
            collection = "Items",
            bsonFilePath = "bson/search/default_dynamic_index.json",
            validationProperty = "plainString")
      })
  public void shouldReturnExpectedDocumentsForApplyWithTransformationsAfterSearch(
      String applyQuery, Set<String> expectedPlainStrings) throws Exception {
    // GIVEN
    MongoDatabase database = mongoClient.getDatabase("testdb");
    MongoCollection<Document> collection = database.getCollection("Items");
    Edm edm = loadEmdProvider("edm/edm6_filter_main.xml");
    UriInfo uriInfo =
        new Parser(edm, OData.newInstance())
            .parseUri("examples2", "$apply=" + applyQuery, null, null);
    ODataApplyToMongoAggregationPipelineParser tested =
        new ODataApplyToMongoAggregationPipelineParser(
            new ODataApplyToMongoAtlasSearchPipelineParser(
                createPrimarySearchParser(), createLookupSearchParser()));

    // WHEN
    ApplyOperatorResult result =
        tested.parse(uriInfo.getApplyOption(), DefaultEdmMongoContextFacade.builder().build());
    Assertions.assertEquals(OlingoOperatorType.APPLY, result.getOperatorType());
    List<Bson> pipeline = new ArrayList<>(result.getStageObjects());
    System.out.println(new Document("pipeline", pipeline).toJson());

    // THEN
    List<Document> results =
        executeWithAtlasRetry(collection, pipeline, expectedPlainStrings.size());
    Assertions.assertEquals(expectedPlainStrings.size(), results.size());
    Set<String> actual = extractPlainStrings(results);
    Assertions.assertEquals(expectedPlainStrings, actual);
  }

  @ParameterizedTest
  @MethodSource("provideSearchTests")
  @MongoSetup(
      mongoDocuments = {
        @MongoDocument(
            database = "testdb",
            collection = "Items",
            bsonFilePath = "bson/search/search1.json"),
        @MongoDocument(
            database = "testdb",
            collection = "Items",
            bsonFilePath = "bson/search/search2.json")
      },
      atlasSearchIndexes = {
        @AtlasSearchIndex(
            name = "atlas_search_index",
            database = TEST_DATABASE,
            collection = "Items",
            bsonFilePath = "bson/search/default_dynamic_index.json",
            validationProperty = "plainString")
      })
  public void shouldReturnExpectedDocumentsForApplyWithSearchAfterFilter(
      String search, Set<String> expectedPlainStrings) throws Exception {
    // GIVEN
    MongoDatabase database = mongoClient.getDatabase("testdb");
    MongoCollection<Document> collection = database.getCollection("Items");
    Edm edm = loadEmdProvider("edm/edm6_filter_main.xml");
    UriInfo uriInfo =
        new Parser(edm, OData.newInstance())
            .parseUri(
                "examples2",
                "$apply=filter(contains(plainString,'search'))/search(" + search + ")",
                null,
                null);
    ODataApplyToMongoAggregationPipelineParser tested =
        new ODataApplyToMongoAggregationPipelineParser(
            new ODataApplyToMongoAtlasSearchPipelineParser(
                createPrimarySearchParser(), createLookupSearchParser()));

    // WHEN
    ApplyOperatorResult result =
        tested.parse(uriInfo.getApplyOption(), DefaultEdmMongoContextFacade.builder().build());
    Assertions.assertEquals(OlingoOperatorType.APPLY, result.getOperatorType());
    Assertions.assertEquals(
        List.of(OlingoOperatorType.FILTER, OlingoOperatorType.SEARCH),
        result.getNestedOperatorResults().stream()
            .map(r -> r.getOperatorType())
            .collect(Collectors.toList()));
    List<Bson> pipeline = new ArrayList<>(result.getStageObjects());
    System.out.println(new Document("pipeline", pipeline).toJson());

    // THEN
    List<Document> results =
        executeWithAtlasRetry(collection, pipeline, expectedPlainStrings.size());
    Assertions.assertEquals(expectedPlainStrings.size(), results.size());
    Set<String> actual = extractPlainStrings(results);
    Assertions.assertEquals(expectedPlainStrings, actual);
  }

  @Test
  @MongoSetup(
      mongoDocuments = {
        @MongoDocument(
            database = "testdb",
            collection = "Items",
            bsonFilePath = "bson/search/search1.json"),
        @MongoDocument(
            database = "testdb",
            collection = "Items",
            bsonFilePath = "bson/search/search2.json")
      },
      atlasSearchIndexes = {
        @AtlasSearchIndex(
            name = "atlas_search_index",
            database = TEST_DATABASE,
            collection = "Items",
            bsonFilePath = "bson/search/default_dynamic_index.json",
            validationProperty = "plainString")
      })
  public void shouldReturnExpectedDocumentsForApplyWithSearchAfterFilterAndDefaultScore()
      throws Exception {
    // GIVEN
    MongoDatabase database = mongoClient.getDatabase("testdb");
    MongoCollection<Document> collection = database.getCollection("Items");
    Edm edm = loadEmdProvider("edm/edm6_filter_main.xml");
    UriInfo uriInfo =
        new Parser(edm, OData.newInstance())
            .parseUri(
                "examples2",
                "$apply=filter(contains(plainString,'search'))/search(search)",
                null,
                null);
    ODataSearchToMongoAtlasSearchOptions options =
        new DefaultODataSearchToMongoAtlasSearchOptions();
    options.setDefaultTextScore(0.01d);
    ODataApplyToMongoAggregationPipelineParser tested =
        new ODataApplyToMongoAggregationPipelineParser(
            new ODataApplyToMongoAtlasSearchPipelineParser(
                createPrimarySearchParser(), createLookupSearchParser(), options));

    // WHEN
    ApplyOperatorResult result =
        tested.parse(uriInfo.getApplyOption(), DefaultEdmMongoContextFacade.builder().build());
    List<Bson> pipeline = new ArrayList<>(result.getStageObjects());
    System.out.println(new Document("pipeline", pipeline).toJson());

    // THEN
    List<Document> results = executeWithAtlasRetryNonEmpty(collection, pipeline);
    Assertions.assertFalse(results.isEmpty());
  }

  private static List<Document> executeWithAtlasRetry(
      MongoCollection<Document> collection, List<Bson> pipeline, int expectedSize)
      throws InterruptedException {
    List<Document> results = new ArrayList<>();
    for (int i = 0; i < 10; i++) {
      results.clear();
      collection.aggregate(pipeline).into(results);
      if (results.size() == expectedSize) {
        break;
      }
      Thread.sleep(500);
    }
    return results;
  }

  private static List<Document> executeWithAtlasRetryNonEmpty(
      MongoCollection<Document> collection, List<Bson> pipeline) throws InterruptedException {
    List<Document> results = new ArrayList<>();
    for (int i = 0; i < 10; i++) {
      results.clear();
      collection.aggregate(pipeline).into(results);
      if (!results.isEmpty()) {
        break;
      }
      Thread.sleep(500);
    }
    return results;
  }

  private static Set<String> extractPlainStrings(List<Document> results) {
    return results.stream()
        .map(d -> d.get("plainString"))
        .filter(Objects::nonNull)
        .map(s -> (String) s)
        .collect(Collectors.toSet());
  }

  private static Stream<Arguments> provideSearchTests() {
    return Stream.of(
        Arguments.of("database", Set.of("database search")),
        Arguments.of("search", Set.of("database search", "only search")),
        Arguments.of("database AND search", Set.of("database search")),
        Arguments.of("database OR \"only search\"", Set.of("database search", "only search")));
  }

  private static Stream<Arguments> provideChainedAfterSearchApplyTests() {
    return Stream.of(
        Arguments.of("search(search)/filter(plainString eq 'only search')", Set.of("only search")),
        Arguments.of(
            "search(search)/groupby((plainString))", Set.of("database search", "only search")));
  }
}
