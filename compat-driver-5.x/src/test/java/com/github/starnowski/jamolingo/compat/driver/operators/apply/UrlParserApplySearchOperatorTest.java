package com.github.starnowski.jamolingo.compat.driver.operators.apply;

import com.github.starnowski.jamolingo.AbstractItTest;
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType;
import com.github.starnowski.jamolingo.core.operators.apply.ODataApplyToMongoAtlasSearchPipelineParser;
import com.github.starnowski.jamolingo.core.operators.search.DefaultODataSearchToMongoAtlasSearchOptions;
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchLookupParser;
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchOptions;
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchParser;
import com.github.starnowski.jamolingo.core.operators.search.SearchDocumentForQueryStringFactory;
import com.github.starnowski.jamolingo.core.operators.search.SearchDocumentForQueryStringFactory.QueryStringParsingResult;
import com.github.starnowski.jamolingo.core.operators.url.DefaultUrlParserContext;
import com.github.starnowski.jamolingo.core.operators.url.UrlParser;
import com.github.starnowski.jamolingo.core.operators.url.UrlParserContext;
import com.github.starnowski.jamolingo.core.operators.url.UrlParserMode;
import com.github.starnowski.jamolingo.core.operators.url.UrlResult;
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
public class UrlParserApplySearchOperatorTest extends AbstractItTest {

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
  public void shouldReturnExpectedDocumentsForApplySearchWithAutoResolvedSearchParserUsingUrlParser(
      String search, Set<String> expectedPlainStrings) throws Exception {
    // GIVEN
    MongoDatabase database = mongoClient.getDatabase("testdb");
    MongoCollection<Document> collection = database.getCollection("Items");
    Edm edm = loadEmdProvider("edm/edm6_filter_main.xml");
    UriInfo uriInfo =
        new Parser(edm, OData.newInstance())
            .parseUri("examples2", "$apply=search(" + search + ")", null, null);
    UrlParserContext context =
        DefaultUrlParserContext.builder()
            .addMode(UrlParserMode.LIST)
            .withSearchParser(createPrimarySearchParser())
            .build();
    UrlParser tested = new UrlParser();

    // WHEN
    List<UrlResult> urlResults = tested.parse(uriInfo, context);
    Assertions.assertEquals(1, urlResults.size());
    UrlResult result = urlResults.get(0);
    Assertions.assertEquals(OlingoOperatorType.URL_LIST, result.getOperatorType());
    Assertions.assertEquals(
        List.of(OlingoOperatorType.APPLY),
        result.getNestedOperatorResults().stream()
            .map(r -> r.getOperatorType())
            .collect(Collectors.toList()));
    Assertions.assertTrue(result.getFacetOperatorResults().isEmpty());
    List<Bson> pipeline = new ArrayList<>(result.getStageObjects());
    System.out.println(new Document("pipeline", pipeline).toJson());

    // THEN
    List<Document> results =
        executeWithAtlasRetry(collection, pipeline, expectedPlainStrings.size());
    Assertions.assertEquals(expectedPlainStrings.size(), results.size());
    Assertions.assertEquals(expectedPlainStrings, extractPlainStrings(results));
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
  public void
      shouldReturnExpectedDocumentsForApplySearchWithExplicitApplySearchParserUsingUrlParser(
          String search, Set<String> expectedPlainStrings) throws Exception {
    // GIVEN
    MongoDatabase database = mongoClient.getDatabase("testdb");
    MongoCollection<Document> collection = database.getCollection("Items");
    Edm edm = loadEmdProvider("edm/edm6_filter_main.xml");
    UriInfo uriInfo =
        new Parser(edm, OData.newInstance())
            .parseUri("examples2", "$apply=search(" + search + ")", null, null);
    UrlParserContext context =
        DefaultUrlParserContext.builder()
            .addMode(UrlParserMode.LIST)
            .withApplySearchToMongoPipelineParser(
                new ODataApplyToMongoAtlasSearchPipelineParser(createPrimarySearchParser()))
            .build();
    UrlParser tested = new UrlParser();

    // WHEN
    List<UrlResult> urlResults = tested.parse(uriInfo, context);
    Assertions.assertEquals(1, urlResults.size());
    UrlResult result = urlResults.get(0);
    Assertions.assertEquals(OlingoOperatorType.URL_LIST, result.getOperatorType());
    Assertions.assertEquals(
        List.of(OlingoOperatorType.APPLY),
        result.getNestedOperatorResults().stream()
            .map(r -> r.getOperatorType())
            .collect(Collectors.toList()));
    List<Bson> pipeline = new ArrayList<>(result.getStageObjects());
    System.out.println(new Document("pipeline", pipeline).toJson());

    // THEN
    List<Document> results =
        executeWithAtlasRetry(collection, pipeline, expectedPlainStrings.size());
    Assertions.assertEquals(expectedPlainStrings.size(), results.size());
    Assertions.assertEquals(expectedPlainStrings, extractPlainStrings(results));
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
  public void shouldReturnExpectedDocumentsForApplySearchWithDefaultScoreUsingUrlParser()
      throws Exception {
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
    UrlParserContext context =
        DefaultUrlParserContext.builder()
            .addMode(UrlParserMode.LIST)
            .withSearchParser(createPrimarySearchParser())
            .withSearchOptions(options)
            .build();
    UrlParser tested = new UrlParser();

    // WHEN
    List<UrlResult> urlResults = tested.parse(uriInfo, context);
    Assertions.assertEquals(1, urlResults.size());
    UrlResult result = urlResults.get(0);
    Assertions.assertEquals(OlingoOperatorType.URL_LIST, result.getOperatorType());
    List<Bson> pipeline = new ArrayList<>(result.getStageObjects());
    System.out.println(new Document("pipeline", pipeline).toJson());

    // THEN
    List<Document> results = executeWithAtlasRetryNonEmpty(collection, pipeline);
    Assertions.assertFalse(results.isEmpty());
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
  public void shouldReturnExpectedDocumentsForApplySearchAfterFilterUsingUrlParser(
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
    UrlParserContext context =
        DefaultUrlParserContext.builder()
            .addMode(UrlParserMode.LIST)
            .withSearchParser(createPrimarySearchParser())
            .withLookupSearchParser(createLookupSearchParser())
            .build();
    UrlParser tested = new UrlParser();

    // WHEN
    List<UrlResult> urlResults = tested.parse(uriInfo, context);
    Assertions.assertEquals(1, urlResults.size());
    UrlResult result = urlResults.get(0);
    Assertions.assertEquals(OlingoOperatorType.URL_LIST, result.getOperatorType());
    Assertions.assertEquals(
        List.of(OlingoOperatorType.APPLY),
        result.getNestedOperatorResults().stream()
            .map(r -> r.getOperatorType())
            .collect(Collectors.toList()));
    List<Bson> pipeline = new ArrayList<>(result.getStageObjects());
    System.out.println(new Document("pipeline", pipeline).toJson());

    // THEN
    List<Document> results =
        executeWithAtlasRetry(collection, pipeline, expectedPlainStrings.size());
    Assertions.assertEquals(expectedPlainStrings.size(), results.size());
    Assertions.assertEquals(expectedPlainStrings, extractPlainStrings(results));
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
  public void shouldReturnExpectedDocumentsForApplySearchAfterFilterWithDefaultScoreUsingUrlParser()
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
    UrlParserContext context =
        DefaultUrlParserContext.builder()
            .addMode(UrlParserMode.LIST)
            .withSearchParser(createPrimarySearchParser())
            .withLookupSearchParser(createLookupSearchParser())
            .withSearchOptions(options)
            .build();
    UrlParser tested = new UrlParser();

    // WHEN
    List<UrlResult> urlResults = tested.parse(uriInfo, context);
    Assertions.assertEquals(1, urlResults.size());
    UrlResult result = urlResults.get(0);
    Assertions.assertEquals(OlingoOperatorType.URL_LIST, result.getOperatorType());
    List<Bson> pipeline = new ArrayList<>(result.getStageObjects());
    System.out.println(new Document("pipeline", pipeline).toJson());

    // THEN
    List<Document> results = executeWithAtlasRetryNonEmpty(collection, pipeline);
    Assertions.assertFalse(results.isEmpty());
  }

  @ParameterizedTest
  @MethodSource("provideCombinedApplySearchTests")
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
  public void shouldReturnExpectedDocumentsForCombinedApplySearchQueriesUsingUrlParser(
      String queryString,
      List<OlingoOperatorType> expectedOperatorOrder,
      Set<String> expectedPlainStrings)
      throws Exception {
    // GIVEN
    MongoDatabase database = mongoClient.getDatabase("testdb");
    MongoCollection<Document> collection = database.getCollection("Items");
    Edm edm = loadEmdProvider("edm/edm6_filter_main.xml");
    UriInfo uriInfo =
        new Parser(edm, OData.newInstance()).parseUri("examples2", queryString, null, null);
    UrlParserContext context =
        DefaultUrlParserContext.builder()
            .addMode(UrlParserMode.LIST)
            .withSearchParser(createPrimarySearchParser())
            .withLookupSearchParser(createLookupSearchParser())
            .build();
    UrlParser tested = new UrlParser();

    // WHEN
    List<UrlResult> urlResults = tested.parse(uriInfo, context);
    Assertions.assertEquals(1, urlResults.size());
    UrlResult result = urlResults.get(0);
    Assertions.assertEquals(OlingoOperatorType.URL_LIST, result.getOperatorType());
    Assertions.assertEquals(
        expectedOperatorOrder,
        result.getNestedOperatorResults().stream()
            .map(r -> r.getOperatorType())
            .collect(Collectors.toList()));
    List<Bson> pipeline = new ArrayList<>(result.getStageObjects());
    System.out.println(new Document("pipeline", pipeline).toJson());

    // THEN
    List<Document> results =
        executeWithAtlasRetry(collection, pipeline, expectedPlainStrings.size());
    Assertions.assertEquals(expectedPlainStrings.size(), results.size());
    Assertions.assertEquals(expectedPlainStrings, extractPlainStrings(results));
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

  private static Stream<Arguments> provideCombinedApplySearchTests() {
    return Stream.of(
        Arguments.of(
            "$apply=search(search)/filter(plainString eq 'database search')",
            List.of(OlingoOperatorType.APPLY),
            Set.of("database search")),
        Arguments.of(
            "$apply=search(search)/groupby((plainString))",
            List.of(OlingoOperatorType.APPLY),
            Set.of("database search", "only search")),
        Arguments.of(
            "$apply=search(search)&$filter=plainString eq 'only search'&$orderby=plainString asc&$top=1",
            List.of(
                OlingoOperatorType.APPLY,
                OlingoOperatorType.FILTER,
                OlingoOperatorType.ORDERBY,
                OlingoOperatorType.TOP),
            Set.of("only search")));
  }
}
