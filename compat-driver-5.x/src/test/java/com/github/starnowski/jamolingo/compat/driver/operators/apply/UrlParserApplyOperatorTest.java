package com.github.starnowski.jamolingo.compat.driver.operators.apply;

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
public class UrlParserApplyOperatorTest extends AbstractItTest {

  @Inject MongoClient mongoClient;

  @ParameterizedTest
  @MethodSource("provideApplyTestCases")
  @MongoSetup(
      mongoDocuments = {
        @MongoDocument(
            database = "testdb",
            collection = "Items",
            bsonFilePath = "bson/filter/example2_1.json"),
        @MongoDocument(
            database = "testdb",
            collection = "Items",
            bsonFilePath = "bson/filter/example2_2.json"),
        @MongoDocument(
            database = "testdb",
            collection = "Items",
            bsonFilePath = "bson/filter/example2_3.json"),
        @MongoDocument(
            database = "testdb",
            collection = "Items",
            bsonFilePath = "bson/filter/example2_4.json")
      })
  public void shouldReturnExpectedDocumentsBasedOnApplyOperatorUsingUrlParser(
      String applyQuery,
      String expectedJson,
      org.skyscreamer.jsonassert.JSONCompareMode jsonCompareMode)
      throws Exception {
    shouldReturnExpectedDocumentsBasedOnApplyOperatorUsingUrlParser(
        applyQuery, expectedJson, jsonCompareMode, "edm/edm6_filter_main.xml");
  }

  @ParameterizedTest
  @MethodSource("provideApplyTestCasesForGroupByAndAggregationOperations")
  @MongoSetup(
      mongoDocuments = {
        @MongoDocument(
            database = "testdb",
            collection = "Items",
            bsonFilePath = "bson/apply/product1.json"),
        @MongoDocument(
            database = "testdb",
            collection = "Items",
            bsonFilePath = "bson/apply/product2.json"),
        @MongoDocument(
            database = "testdb",
            collection = "Items",
            bsonFilePath = "bson/apply/product3.json"),
        @MongoDocument(
            database = "testdb",
            collection = "Items",
            bsonFilePath = "bson/apply/product4.json"),
        @MongoDocument(
            database = "testdb",
            collection = "Items",
            bsonFilePath = "bson/apply/product5.json"),
        @MongoDocument(
            database = "testdb",
            collection = "Items",
            bsonFilePath = "bson/apply/product6.json")
      })
  public void
      shouldReturnExpectedDocumentsBasedOnApplyOperatorWithGroupByAndAggregationOperationsUsingUrlParser(
          String applyQuery,
          String expectedJson,
          org.skyscreamer.jsonassert.JSONCompareMode jsonCompareMode)
          throws Exception {
    shouldReturnExpectedDocumentsBasedOnApplyOperatorUsingUrlParser(
        applyQuery, expectedJson, jsonCompareMode, "edm/edm8_apply_aggregate.xml");
  }

  private void shouldReturnExpectedDocumentsBasedOnApplyOperatorUsingUrlParser(
      String applyQuery,
      String expectedJson,
      org.skyscreamer.jsonassert.JSONCompareMode jsonCompareMode,
      String edmContextFile)
      throws Exception {
    // GIVEN
    MongoDatabase database = mongoClient.getDatabase("testdb");
    MongoCollection<Document> collection = database.getCollection("Items");
    Edm edm = loadEmdProvider(edmContextFile);

    UriInfo uriInfo =
        new Parser(edm, OData.newInstance())
            .parseUri("examples2", "$apply=" + applyQuery, null, null);
    UrlParserContext context =
        DefaultUrlParserContext.builder().addMode(UrlParserMode.LIST).build();
    UrlParser parser = new UrlParser();

    // WHEN
    List<UrlResult> urlResults = parser.parse(uriInfo, context);
    Assertions.assertEquals(1, urlResults.size());
    UrlResult result = urlResults.get(0);
    Assertions.assertEquals(OlingoOperatorType.URL_LIST, result.getOperatorType());
    List<Bson> pipeline = new ArrayList<>(result.getStageObjects());

    List<Document> results = new ArrayList<>();
    System.out.println(wrapDocumentsList(pipeline).toJson());
    collection.aggregate(pipeline).into(results);

    // THEN
    String currentResult = wrapDocumentsList(results).toJson();
    System.out.println(currentResult);
    org.skyscreamer.jsonassert.JSONAssert.assertEquals(
        """
                    {"value": %s }
                    """.formatted(expectedJson),
        currentResult,
        jsonCompareMode);
  }

  private Document wrapDocumentsList(List<? extends Bson> docs) {
    return new Document("value", docs);
  }

  private static Stream<Arguments> provideApplyTestCases() {
    return Stream.of(
        Arguments.of(
            "filter(plainString eq 'eOMtThyhVNLWUZNRcBaQKxI')",
            "[{\"plainString\": \"eOMtThyhVNLWUZNRcBaQKxI\"}]",
            org.skyscreamer.jsonassert.JSONCompareMode.LENIENT),
        Arguments.of(
            "filter(plainString eq 'Some text')",
            "[{\"plainString\": \"Some text\"}]",
            org.skyscreamer.jsonassert.JSONCompareMode.LENIENT),
        Arguments.of(
            "identity",
            """
                            [
                              {"plainString": "eOMtThyhVNLWUZNRcBaQKxI"},
                              {"plainString": "Some text"},
                              {"plainString": "Mario"},
                              {"plainString": "Poem"}
                            ]
                            """,
            org.skyscreamer.jsonassert.JSONCompareMode.LENIENT),
        Arguments.of(
            "groupby((plainString))",
            """
                            [
                              {"plainString": "eOMtThyhVNLWUZNRcBaQKxI"},
                              {"plainString": "Some text"},
                              {"plainString": "Mario"},
                              {"plainString": "Poem"}
                            ]
                            """,
            org.skyscreamer.jsonassert.JSONCompareMode.LENIENT),
        Arguments.of(
            "orderby(smallInteger,plainString)/top(2)",
            """
                            [
                              {"plainString": "Mario"},
                              {"smallInteger": -1188957731, "plainString": "Some text"}
                            ]
                            """,
            org.skyscreamer.jsonassert.JSONCompareMode.LENIENT),
        Arguments.of(
            "orderby(smallInteger desc,plainString)/top(1)",
            """
                            [
                              {"smallInteger": -113, "plainString": "Poem"}
                            ]
                            """,
            org.skyscreamer.jsonassert.JSONCompareMode.LENIENT),
        Arguments.of(
            "orderby(smallInteger,plainString)/skip(1)/top(1)",
            """
                            [
                               {"smallInteger": -1188957731, "plainString": "Some text"}
                            ]
                            """,
            org.skyscreamer.jsonassert.JSONCompareMode.LENIENT),
        Arguments.of(
            "filter(plainString eq 'Mario')/groupby((plainString))",
            "[{\"plainString\": \"Mario\"}]",
            org.skyscreamer.jsonassert.JSONCompareMode.LENIENT),
        Arguments.of(
            "filter(plainString eq 'Poem')/groupby((plainString,smallInteger))",
            "[{\"plainString\": \"Poem\", \"smallInteger\": -113}]",
            org.skyscreamer.jsonassert.JSONCompareMode.LENIENT),
        Arguments.of(
            "topcount(2,smallInteger)",
            """
                            [
                              {"smallInteger": -113, "plainString": "Poem"},
                              {"smallInteger": -1188957731, "plainString": "eOMtThyhVNLWUZNRcBaQKxI"}
                            ]
                            """,
            org.skyscreamer.jsonassert.JSONCompareMode.LENIENT),
        Arguments.of(
            "bottomcount(2,smallInteger)",
            """
                            [
                              {"plainString": "Mario"},
                              {"smallInteger": -1188957731, "plainString": "eOMtThyhVNLWUZNRcBaQKxI"}
                            ]
                            """,
            org.skyscreamer.jsonassert.JSONCompareMode.LENIENT));
  }

  private static Stream<Arguments> provideApplyTestCasesForGroupByAndAggregationOperations() {
    return Stream.of(
        Arguments.of(
            "topsum(800,genericInteger)",
            """
                    [
                      {"plainString1": "Science Fiction Book", "genericInteger": 500},
                      {"plainString1": "Fantasy Book", "genericInteger": 300}
                    ]
                    """,
            org.skyscreamer.jsonassert.JSONCompareMode.LENIENT),
        Arguments.of(
            "bottomsum(160,genericInteger)",
            """
                    [
                      {"plainString1": "Laptop", "genericInteger": 50},
                      {"plainString1": "Smartphone", "genericInteger": 100}
                    ]
                    """,
            org.skyscreamer.jsonassert.JSONCompareMode.LENIENT),
        Arguments.of(
            "toppercent(50,genericInteger)",
            """
                    [
                      {"plainString1": "Science Fiction Book", "genericInteger": 500}
                    ]
                    """,
            org.skyscreamer.jsonassert.JSONCompareMode.LENIENT),
        Arguments.of(
            "bottompercent(15,genericInteger)",
            """
                    [
                      {"plainString1": "Laptop", "genericInteger": 50},
                      {"plainString1": "Smartphone", "genericInteger": 100}
                    ]
                    """,
            org.skyscreamer.jsonassert.JSONCompareMode.LENIENT),
        Arguments.of(
            "aggregate($count as totalCount)",
            """
                    [
                      {"totalCount": 6}
                    ]
                    """,
            org.skyscreamer.jsonassert.JSONCompareMode.NON_EXTENSIBLE),
        Arguments.of(
            "groupby((plainString2),aggregate(genericInteger with sum as genericIntegerSum))",
            """
                    [
                      {"plainString2": "Electronics", "genericIntegerSum": 350},
                      {"plainString2": "Books", "genericIntegerSum": 950}
                    ]
                    """,
            org.skyscreamer.jsonassert.JSONCompareMode.NON_EXTENSIBLE),
        Arguments.of(
            "groupby((plainString2),aggregate(genericInteger with max as genericIntegerMax))",
            """
                            [
                              {"plainString2": "Electronics", "genericIntegerMax": 200},
                              {"plainString2": "Books", "genericIntegerMax": 500}
                            ]
                            """,
            org.skyscreamer.jsonassert.JSONCompareMode.NON_EXTENSIBLE),
        Arguments.of(
            "groupby((plainString2),aggregate(genericInteger with min as genericIntegerMin))",
            """
                                    [
                                      {"plainString2": "Electronics", "genericIntegerMin": 50},
                                      {"plainString2": "Books", "genericIntegerMin": 150}
                                    ]
                                    """,
            org.skyscreamer.jsonassert.JSONCompareMode.NON_EXTENSIBLE),
        Arguments.of(
            "groupby((plainString2),aggregate(genericInteger with average as genericIntegerAvg))",
            """
                                            [
                                              {"plainString2": "Electronics", "genericIntegerAvg": 116.66666666666667},
                                              {"plainString2": "Books", "genericIntegerAvg": 316.6666666666667}
                                            ]
                                            """,
            org.skyscreamer.jsonassert.JSONCompareMode.NON_EXTENSIBLE),
        Arguments.of(
            "groupby((plainString2),aggregate(smallInteger1 with countdistinct as smallInteger1Countdistinct))",
            """
                                            [
                                              {"plainString2": "Electronics", "smallInteger1Countdistinct": 2},
                                              {"plainString2": "Books", "smallInteger1Countdistinct": 2}
                                            ]
                                            """,
            org.skyscreamer.jsonassert.JSONCompareMode.NON_EXTENSIBLE),
        Arguments.of(
            "groupby((plainString2),aggregate($count as plainString2Count))",
            """
                                            [
                                              {"plainString2": "Electronics", "plainString2Count": 3},
                                              {"plainString2": "Books", "plainString2Count": 3}
                                            ]
                                            """,
            org.skyscreamer.jsonassert.JSONCompareMode.NON_EXTENSIBLE),
        Arguments.of(
            "groupby((plainString2),aggregate(genericInteger with average as genericIntegerAvg,smallInteger1 with countdistinct as smallInteger1Countdistinct))",
            """
                                            [
                                              {"plainString2": "Electronics", "genericIntegerAvg": 116.66666666666667, "smallInteger1Countdistinct": 2},
                                              {"plainString2": "Books", "genericIntegerAvg": 316.6666666666667, "smallInteger1Countdistinct": 2}
                                            ]
                                            """,
            org.skyscreamer.jsonassert.JSONCompareMode.NON_EXTENSIBLE),
        Arguments.of(
            "compute(genericInteger add 10 as genericIntegerPlus10)",
            """
                    [
                      {"plainString1": "Smartphone", "genericIntegerPlus10": 110},
                      {"plainString1": "Laptop", "genericIntegerPlus10": 60},
                      {"plainString1": "Tablet", "genericIntegerPlus10": 210},
                      {"plainString1": "Science Fiction Book", "genericIntegerPlus10": 510},
                      {"plainString1": "Fantasy Book", "genericIntegerPlus10": 310},
                      {"plainString1": "Programming Book", "genericIntegerPlus10": 160}
                    ]
                    """,
            org.skyscreamer.jsonassert.JSONCompareMode.LENIENT),
        Arguments.of(
            "compute(genericInteger mul 2 add 5 as calcValue)",
            """
                    [
                      {"plainString1": "Smartphone", "calcValue": 205},
                      {"plainString1": "Laptop", "calcValue": 105},
                      {"plainString1": "Tablet", "calcValue": 405},
                      {"plainString1": "Science Fiction Book", "calcValue": 1005},
                      {"plainString1": "Fantasy Book", "calcValue": 605},
                      {"plainString1": "Programming Book", "calcValue": 305}
                    ]
                    """,
            org.skyscreamer.jsonassert.JSONCompareMode.LENIENT),
        Arguments.of(
            "filter(plainString2 eq 'Electronics')/compute(genericInteger sub 5 as calcValue)/groupby((plainString2),aggregate(calcValue with sum as calcValueSum))",
            """
                    [
                      {"plainString2": "Electronics", "calcValueSum": 335}
                    ]
                    """,
            org.skyscreamer.jsonassert.JSONCompareMode.LENIENT),
        Arguments.of(
            "concat(filter(plainString1 eq 'Laptop'),filter(plainString1 eq 'Tablet'))",
            """
                    [
                      {"plainString1": "Laptop"},
                      {"plainString1": "Tablet"}
                    ]
                    """,
            org.skyscreamer.jsonassert.JSONCompareMode.LENIENT),
        Arguments.of(
            "concat(filter(plainString1 eq 'Laptop'),groupby((plainString2),aggregate(genericInteger with sum as calcValueSum)))",
            """
                    [
                      {"plainString1": "Laptop"},
                      {"plainString2": "Electronics", "calcValueSum": 350},
                      {"plainString2": "Books", "calcValueSum": 950}
                    ]
                    """,
            org.skyscreamer.jsonassert.JSONCompareMode.LENIENT));
  }
}
