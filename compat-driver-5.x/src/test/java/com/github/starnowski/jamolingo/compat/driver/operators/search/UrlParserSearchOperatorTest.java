package com.github.starnowski.jamolingo.compat.driver.operators.search;

import com.github.starnowski.jamolingo.AbstractItTest;
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType;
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
import javax.xml.stream.XMLStreamException;
import org.apache.olingo.commons.api.edm.Edm;
import org.apache.olingo.server.api.OData;
import org.apache.olingo.server.api.ODataApplicationException;
import org.apache.olingo.server.api.uri.UriInfo;
import org.apache.olingo.server.api.uri.queryoption.expression.ExpressionVisitException;
import org.apache.olingo.server.api.uri.queryoption.search.SearchExpression;
import org.apache.olingo.server.core.uri.parser.Parser;
import org.apache.olingo.server.core.uri.parser.UriParserException;
import org.apache.olingo.server.core.uri.validator.UriValidationException;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

@QuarkusTest
@QuarkusTestResource(value = MongoAtlasResource.class, restrictToAnnotatedClass = true)
public class UrlParserSearchOperatorTest extends AbstractItTest {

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
  public void shouldReturnExpectedDocumentsBasedOnSearchOperatorUsingUrlParser(
      String search, Set<String> expectedPlainStrings)
      throws UriValidationException,
          UriParserException,
          XMLStreamException,
          ExpressionVisitException,
          ODataApplicationException,
          InterruptedException {
    // GIVEN
    MongoDatabase database = mongoClient.getDatabase("testdb");
    MongoCollection<Document> collection = database.getCollection("Items");

    Edm edm = loadEmdProvider("edm/edm6_filter_main.xml");
    UriInfo uriInfo =
        new Parser(edm, OData.newInstance()).parseUri("examples2", "$search=" + search, null, null);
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
        List.of(OlingoOperatorType.SEARCH),
        result.getNestedOperatorResults().stream()
            .map(r -> r.getOperatorType())
            .collect(Collectors.toList()));
    Assertions.assertTrue(result.getFacetOperatorResults().isEmpty());

    List<Bson> pipeline = new ArrayList<>(result.getStageObjects());
    System.out.println(new Document("pipeline", pipeline).toJson());

    // THEN
    List<Document> results = new ArrayList<>();
    for (int i = 0; i < 10; i++) {
      results.clear();
      collection.aggregate(pipeline).into(results);
      if (results.size() == expectedPlainStrings.size()) {
        break;
      }
      Thread.sleep(500);
    }

    Assertions.assertEquals(expectedPlainStrings.size(), results.size());
    Set<String> actual =
        results.stream()
            .map(d -> d.get("plainString"))
            .filter(Objects::nonNull)
            .map(s -> (String) s)
            .collect(Collectors.toSet());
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
  public void shouldReturnExpectedDocumentsBasedOnSearchOperatorWithDefaultScoreUsingUrlParser()
      throws UriValidationException,
          UriParserException,
          XMLStreamException,
          ExpressionVisitException,
          ODataApplicationException,
          InterruptedException {
    // GIVEN
    MongoDatabase database = mongoClient.getDatabase("testdb");
    MongoCollection<Document> collection = database.getCollection("Items");

    Edm edm = loadEmdProvider("edm/edm6_filter_main.xml");
    UriInfo uriInfo =
        new Parser(edm, OData.newInstance()).parseUri("examples2", "$search=search", null, null);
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
    Assertions.assertEquals(
        List.of(OlingoOperatorType.SEARCH),
        result.getNestedOperatorResults().stream()
            .map(r -> r.getOperatorType())
            .collect(Collectors.toList()));
    List<Bson> pipeline = new ArrayList<>(result.getStageObjects());
    System.out.println(new Document("pipeline", pipeline).toJson());

    // THEN
    List<Document> results = new ArrayList<>();
    for (int i = 0; i < 10; i++) {
      results.clear();
      collection.aggregate(pipeline).into(results);
      if (!results.isEmpty()) {
        break;
      }
      Thread.sleep(500);
    }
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
  public void shouldReturnExpectedDocumentsBasedOnLookupSearchOperatorAfterApplyUsingUrlParser(
      String search, Set<String> expectedPlainStrings)
      throws UriValidationException,
          UriParserException,
          XMLStreamException,
          ExpressionVisitException,
          ODataApplicationException,
          InterruptedException {
    // GIVEN
    MongoDatabase database = mongoClient.getDatabase("testdb");
    MongoCollection<Document> collection = database.getCollection("Items");

    Edm edm = loadEmdProvider("edm/edm6_filter_main.xml");
    UriInfo uriInfo =
        new Parser(edm, OData.newInstance())
            .parseUri(
                "examples2",
                "$apply=filter(contains(plainString,'search'))&$search=" + search,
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
        List.of(OlingoOperatorType.APPLY, OlingoOperatorType.SEARCH),
        result.getNestedOperatorResults().stream()
            .map(r -> r.getOperatorType())
            .collect(Collectors.toList()));
    Assertions.assertTrue(result.getFacetOperatorResults().isEmpty());

    List<Bson> pipeline = new ArrayList<>(result.getStageObjects());
    System.out.println(new Document("pipeline", pipeline).toJson());

    // THEN
    List<Document> results = new ArrayList<>();
    for (int i = 0; i < 10; i++) {
      results.clear();
      collection.aggregate(pipeline).into(results);
      if (results.size() == expectedPlainStrings.size()) {
        break;
      }
      Thread.sleep(500);
    }

    Assertions.assertEquals(expectedPlainStrings.size(), results.size());
    Set<String> actual =
        results.stream()
            .map(d -> d.get("plainString"))
            .filter(Objects::nonNull)
            .map(s -> (String) s)
            .collect(Collectors.toSet());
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
  public void
      shouldReturnExpectedDocumentsBasedOnLookupSearchOperatorWithDefaultScoreAfterApplyUsingUrlParser()
          throws UriValidationException,
              UriParserException,
              XMLStreamException,
              ExpressionVisitException,
              ODataApplicationException,
              InterruptedException {
    // GIVEN
    MongoDatabase database = mongoClient.getDatabase("testdb");
    MongoCollection<Document> collection = database.getCollection("Items");

    Edm edm = loadEmdProvider("edm/edm6_filter_main.xml");
    UriInfo uriInfo =
        new Parser(edm, OData.newInstance())
            .parseUri(
                "examples2",
                "$apply=filter(contains(plainString,'search'))&$search=search",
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
    Assertions.assertEquals(
        List.of(OlingoOperatorType.APPLY, OlingoOperatorType.SEARCH),
        result.getNestedOperatorResults().stream()
            .map(r -> r.getOperatorType())
            .collect(Collectors.toList()));
    List<Bson> pipeline = new ArrayList<>(result.getStageObjects());
    System.out.println(new Document("pipeline", pipeline).toJson());

    // THEN
    List<Document> results = new ArrayList<>();
    for (int i = 0; i < 10; i++) {
      results.clear();
      collection.aggregate(pipeline).into(results);
      if (!results.isEmpty()) {
        break;
      }
      Thread.sleep(500);
    }
    Assertions.assertFalse(results.isEmpty());
  }

  @ParameterizedTest
  @MethodSource("provideCombinedSearchQueryTests")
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
  public void shouldReturnExpectedDocumentsForCombinedSearchFilterOrderByAndTopUsingUrlParser(
      String queryString,
      List<OlingoOperatorType> expectedOperatorOrder,
      List<String> expectedOrderedPlainStrings)
      throws UriValidationException,
          UriParserException,
          XMLStreamException,
          ExpressionVisitException,
          ODataApplicationException,
          InterruptedException {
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
    Assertions.assertTrue(result.getFacetOperatorResults().isEmpty());

    List<Bson> pipeline = new ArrayList<>(result.getStageObjects());
    System.out.println(new Document("pipeline", pipeline).toJson());

    // THEN
    List<Document> results = new ArrayList<>();
    for (int i = 0; i < 10; i++) {
      results.clear();
      collection.aggregate(pipeline).into(results);
      if (results.size() == expectedOrderedPlainStrings.size()) {
        break;
      }
      Thread.sleep(500);
    }

    Assertions.assertEquals(expectedOrderedPlainStrings.size(), results.size());
    List<String> actual =
        results.stream()
            .map(d -> d.get("plainString"))
            .filter(Objects::nonNull)
            .map(s -> (String) s)
            .collect(Collectors.toList());
    Assertions.assertEquals(expectedOrderedPlainStrings, actual);
  }

  private static Stream<Arguments> provideSearchTests() {
    return Stream.of(
        Arguments.of("database", Set.of("database search")),
        Arguments.of("search", Set.of("database search", "only search")),
        Arguments.of("database AND search", Set.of("database search")),
        Arguments.of("database OR \"only search\"", Set.of("database search", "only search")));
  }

  private static Stream<Arguments> provideCombinedSearchQueryTests() {
    return Stream.of(
        Arguments.of(
            "$search=search&$filter=plainString eq 'only search'",
            List.of(OlingoOperatorType.SEARCH, OlingoOperatorType.FILTER),
            List.of("only search")),
        Arguments.of(
            "$search=search&$orderby=plainString desc&$top=1",
            List.of(OlingoOperatorType.SEARCH, OlingoOperatorType.ORDERBY, OlingoOperatorType.TOP),
            List.of("only search")),
        Arguments.of(
            "$search=search&$filter=contains(plainString,'search')&$orderby=plainString asc&$top=1",
            List.of(
                OlingoOperatorType.SEARCH,
                OlingoOperatorType.FILTER,
                OlingoOperatorType.ORDERBY,
                OlingoOperatorType.TOP),
            List.of("database search")));
  }
}
