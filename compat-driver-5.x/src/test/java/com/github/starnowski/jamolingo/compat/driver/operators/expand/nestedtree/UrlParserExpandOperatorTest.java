package com.github.starnowski.jamolingo.compat.driver.operators.expand.nestedtree;

import static com.github.starnowski.jamolingo.AbstractItTest.TEST_DATABASE;
import static com.github.starnowski.jamolingo.compat.driver.operators.expand.nestedtree.ExpandOperatorWithHandlingTreeRelationsTestProperties.*;

import com.github.starnowski.jamolingo.AbstractItTest;
import com.github.starnowski.jamolingo.common.beans.KeyValue;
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
import java.util.Set;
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
import org.skyscreamer.jsonassert.JSONCompareMode;

@MongoSetup(
    batchInsertToCollection = true,
    mongoDocuments = {
      @MongoDocument(
          database = TEST_DATABASE,
          collection = CATEGORY_COLLECTION,
          bsonFilePath = "bson/expand/tree/category1.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = CATEGORY_COLLECTION,
          bsonFilePath = "bson/expand/tree/category2.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE1_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_1.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE1_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_2.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE1_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_3.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE1_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_4.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE1_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_5.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE1_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_6.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE1_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_7.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE1_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_8.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE1_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_10.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE1_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_11_p_t1_10.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE1_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_12_p_t1_10.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE1_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_13_p_t1_10.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE1_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_14_p_t1_11.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE1_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_15_p_t1_11.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE1_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_16_p_t1_11.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE1_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_17_p_t1_12.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE1_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_18_p_t1_12.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE1_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_19_p_t1_12.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE1_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_20_p_t1_13.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE1_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_21_p_t1_14.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE1_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_22_p_t1_14.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE1_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_23_p_t1_14.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE1_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_24_p_t1_14.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE2_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_1_t2_1.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE2_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_1_t2_2.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE2_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_1_t2_3.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE2_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_2_t2_4.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE2_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_2_t2_5.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE2_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_2_t2_6.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE3_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_1_t2_1_t3_1.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE3_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_1_t2_1_t3_2.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE3_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_1_t2_1_t3_3.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE3_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_2_t2_4_t3_4.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE3_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_2_t2_4_t3_5.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE3_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_2_t2_4_t3_6.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE4_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_1_t2_1_t3_1_t4_1.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE4_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_1_t2_1_t3_1_t4_2.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE4_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_1_t2_1_t3_1_t4_3.json")
    })
@QuarkusTest
@QuarkusTestResource(value = EmbeddedMongoResource.class, restrictToAnnotatedClass = true)
public class UrlParserExpandOperatorTest extends AbstractItTest {

  @Inject protected MongoClient mongoClient;

  @ParameterizedTest(name = "{2} - {0} - {1}")
  @MethodSource("provideExpandData")
  public void shouldReturnExpectedDocumentsForExpandOperatorUsingUrlParser(
      KeyValue<String, String> rootMongoCollection,
      Set<Integer> ids,
      String expandQuery,
      String expectedJson,
      JSONCompareMode jsonCompareMode)
      throws UriValidationException,
          UriParserException,
          XMLStreamException,
          ExpressionVisitException,
          ODataApplicationException,
          JSONException {
    // GIVEN
    MongoDatabase database = mongoClient.getDatabase(TEST_DATABASE);
    MongoCollection<Document> collection = database.getCollection(rootMongoCollection.getKey());
    Edm edm = loadEmdProvider("edm/tree_types.xml");
    UriInfo uriInfo =
        new Parser(edm, OData.newInstance())
            .parseUri(rootMongoCollection.getValue(), expandQuery, null, null);
    UrlParserContext context =
        DefaultUrlParserContext.builder().addMode(UrlParserMode.LIST).build();
    UrlParser tested = new UrlParser();

    // WHEN
    List<UrlResult> urlResults = tested.parse(uriInfo, context);
    Assertions.assertEquals(1, urlResults.size());
    UrlResult result = urlResults.get(0);
    Assertions.assertEquals(OlingoOperatorType.URL_LIST, result.getOperatorType());
    Assertions.assertFalse(result.getNestedOperatorResults().isEmpty());
    Assertions.assertTrue(result.getFacetOperatorResults().isEmpty());

    List<Bson> pipeline = new ArrayList<>();
    pipeline.add(new Document("$match", new Document("_id", new Document("$in", ids))));
    pipeline.addAll(result.getStageObjects());
    System.out.println(wrapBsonList(pipeline).toJson());
    List<Document> results = collection.aggregate(pipeline).into(new ArrayList<>());

    // THEN
    String currentResult = wrapDocumentsList(results).toJson();
    System.out.println(currentResult);
    JSONAssert.assertEquals(
        """
            {"value": %s }
            """.formatted(expectedJson),
        currentResult,
        jsonCompareMode);
  }

  @ParameterizedTest(name = "{1} - {0}")
  @MethodSource("provideCombinedFilterAndExpandData")
  public void shouldReturnExpectedDocumentsForCombinedFilterExpandAndSelectUsingUrlParser(
      KeyValue<String, String> rootMongoCollection,
      String queryString,
      String expectedJson,
      JSONCompareMode jsonCompareMode)
      throws UriValidationException,
          UriParserException,
          XMLStreamException,
          ExpressionVisitException,
          ODataApplicationException,
          JSONException {
    // GIVEN
    MongoDatabase database = mongoClient.getDatabase(TEST_DATABASE);
    MongoCollection<Document> collection = database.getCollection(rootMongoCollection.getKey());
    Edm edm = loadEmdProvider("edm/tree_types.xml");
    UriInfo uriInfo =
        new Parser(edm, OData.newInstance())
            .parseUri(rootMongoCollection.getValue(), queryString, null, null);
    UrlParserContext context =
        DefaultUrlParserContext.builder().addMode(UrlParserMode.LIST).build();
    UrlParser tested = new UrlParser();

    // WHEN
    List<UrlResult> urlResults = tested.parse(uriInfo, context);
    Assertions.assertEquals(1, urlResults.size());
    UrlResult result = urlResults.get(0);
    Assertions.assertEquals(OlingoOperatorType.URL_LIST, result.getOperatorType());
    Assertions.assertFalse(result.getNestedOperatorResults().isEmpty());
    Assertions.assertTrue(result.getFacetOperatorResults().isEmpty());

    List<Bson> pipeline = new ArrayList<>(result.getStageObjects());
    System.out.println(wrapBsonList(pipeline).toJson());
    List<Document> results = collection.aggregate(pipeline).into(new ArrayList<>());

    // THEN
    String currentResult = wrapDocumentsList(results).toJson();
    System.out.println(currentResult);
    JSONAssert.assertEquals(
        """
            {"value": %s }
            """.formatted(expectedJson),
        currentResult,
        jsonCompareMode);
  }

  @ParameterizedTest(name = "{2} - {0} - {1}")
  @MethodSource("provideApplyExpandData")
  public void shouldReturnExpectedDocumentsForExpandInsideApplyOperatorUsingUrlParser(
      KeyValue<String, String> rootMongoCollection,
      Set<Integer> ids,
      String applyExpandQuery,
      String expectedJson,
      JSONCompareMode jsonCompareMode)
      throws UriValidationException,
          UriParserException,
          XMLStreamException,
          ExpressionVisitException,
          ODataApplicationException,
          JSONException {
    // GIVEN
    MongoDatabase database = mongoClient.getDatabase(TEST_DATABASE);
    MongoCollection<Document> collection = database.getCollection(rootMongoCollection.getKey());
    Edm edm = loadEmdProvider("edm/tree_types.xml");
    UriInfo uriInfo =
        new Parser(edm, OData.newInstance())
            .parseUri(rootMongoCollection.getValue(), applyExpandQuery, null, null);
    UrlParserContext context =
        DefaultUrlParserContext.builder().addMode(UrlParserMode.LIST).build();
    UrlParser tested = new UrlParser();

    // WHEN
    List<UrlResult> urlResults = tested.parse(uriInfo, context);
    Assertions.assertEquals(1, urlResults.size());
    UrlResult result = urlResults.get(0);
    Assertions.assertEquals(OlingoOperatorType.URL_LIST, result.getOperatorType());
    Assertions.assertFalse(result.getNestedOperatorResults().isEmpty());
    Assertions.assertTrue(result.getFacetOperatorResults().isEmpty());

    List<Bson> pipeline = new ArrayList<>();
    pipeline.add(new Document("$match", new Document("_id", new Document("$in", ids))));
    pipeline.addAll(result.getStageObjects());
    System.out.println(wrapBsonList(pipeline).toJson());
    List<Document> results = collection.aggregate(pipeline).into(new ArrayList<>());

    // THEN
    String currentResult = wrapDocumentsList(results).toJson();
    System.out.println(currentResult);
    JSONAssert.assertEquals(
        """
            {"value": %s }
            """.formatted(expectedJson),
        currentResult,
        jsonCompareMode);
  }

  private Document wrapBsonList(List<Bson> docs) {
    return new Document("value", docs);
  }

  private Document wrapDocumentsList(List<Document> docs) {
    return new Document("value", docs);
  }

  private static Stream<Arguments> provideExpandData() {
    return Stream.of(
        Arguments.of(
            TREETYPE1_MONGO_COLLECTION_USAGE_INFO,
            Set.of(1),
            "$expand=category",
            """
                [{ "_id": 1, "index": 1, "parentId": null, "categoryId": 1,
                 "category": { "_id": 1, "name": "Category 1" }
                }]
                """,
            JSONCompareMode.LENIENT),
        Arguments.of(
            TREETYPE1_MONGO_COLLECTION_USAGE_INFO,
            Set.of(1),
            "$expand=category,children",
            """
                [{ "_id": 1, "index": 1, "parentId": null, "categoryId": 1,
                 "category": { "_id": 1, "name": "Category 1" },
                 "children": [{ "_id": 2, "index": 2, "parentId": 1, "categoryId": 1 },
                  { "_id": 5, "index": 5, "parentId": 1, "categoryId": 1 }
                 ]
                }]
                """,
            JSONCompareMode.LENIENT),
        Arguments.of(
            TREETYPE1_MONGO_COLLECTION_USAGE_INFO,
            Set.of(1),
            "$expand=category,children,treeType2s",
            """
                [{ "_id": 1, "index": 1, "parentId": null, "categoryId": 1,
                 "category": { "_id": 1, "name": "Category 1" },
                 "children": [{ "_id": 2, "index": 2, "parentId": 1, "categoryId": 1 },
                  { "_id": 5, "index": 5, "parentId": 1, "categoryId": 1 }],
                 "treeType2s": [{ "_id": 1, "index": 1, "parentId": null, "categoryId": 1, "treeType1Id": 1 },
                 { "_id": 2, "index": 2, "parentId": 1, "categoryId": 1, "treeType1Id": 1 },
                 { "_id": 3, "index": 3, "parentId": 2, "categoryId": 2, "treeType1Id": 1 }
                 ]
                }]
                """,
            JSONCompareMode.LENIENT),
        Arguments.of(
            TREETYPE1_MONGO_COLLECTION_USAGE_INFO,
            Set.of(1),
            "$expand=children($levels=5)",
            """
                [{ "_id": 1, "index": 1, "parentId": null, "categoryId": 1,
                 "children": [{ "_id": 2, "index": 2, "parentId": 1, "categoryId": 1 },
                 { "_id": 5, "index": 5, "parentId": 1, "categoryId": 1 },
                 { "_id": 3, "index": 3, "parentId": 2, "categoryId": 2 },
                 { "_id": 4, "index": 4, "parentId": 3, "categoryId": 2 },
                 { "_id": 6, "index": 6, "parentId": 4, "categoryId": 2 },
                 { "_id": 7, "index": 7, "parentId": 6, "categoryId": 2 }
                 ]
                }]
                """,
            JSONCompareMode.LENIENT),
        Arguments.of(
            TREETYPE1_MONGO_COLLECTION_USAGE_INFO,
            Set.of(1),
            "$expand=children($levels=max)",
            """
                [{ "_id": 1, "index": 1, "parentId": null, "categoryId": 1,
                 "children": [{ "_id": 2, "index": 2, "parentId": 1, "categoryId": 1 },
                 { "_id": 5, "index": 5, "parentId": 1, "categoryId": 1 },
                 { "_id": 3, "index": 3, "parentId": 2, "categoryId": 2 },
                 { "_id": 4, "index": 4, "parentId": 3, "categoryId": 2 },
                 { "_id": 6, "index": 6, "parentId": 4, "categoryId": 2 },
                 { "_id": 7, "index": 7, "parentId": 6, "categoryId": 2 }
                 ]
                }]
                """,
            JSONCompareMode.LENIENT),
        Arguments.of(
            TREETYPE1_MONGO_COLLECTION_USAGE_INFO,
            Set.of(1, 2),
            "$expand=children($levels=max)",
            """
                [{ "_id": 1, "index": 1, "parentId": null, "categoryId": 1,
                 "children": [
                 { "_id": 2, "index": 2, "parentId": 1, "categoryId": 1 },
                 { "_id": 5, "index": 5, "parentId": 1, "categoryId": 1 },
                 { "_id": 3, "index": 3, "parentId": 2, "categoryId": 2 },
                 { "_id": 4, "index": 4, "parentId": 3, "categoryId": 2 },
                 { "_id": 6, "index": 6, "parentId": 4, "categoryId": 2 },
                 { "_id": 7, "index": 7, "parentId": 6, "categoryId": 2 }
                 ]
                },
                { "_id": 2, "index": 2, "parentId": 1, "categoryId": 1,
                 "children": [
                 { "_id": 3, "index": 3, "parentId": 2, "categoryId": 2 },
                 { "_id": 4, "index": 4, "parentId": 3, "categoryId": 2 },
                 { "_id": 6, "index": 6, "parentId": 4, "categoryId": 2 },
                 { "_id": 7, "index": 7, "parentId": 6, "categoryId": 2 },
                 { "_id": 8, "index": 8, "parentId": 7, "categoryId": 2 }
                 ]
                }
                ]
                """,
            JSONCompareMode.LENIENT),
        Arguments.of(
            TREETYPE1_MONGO_COLLECTION_USAGE_INFO,
            Set.of(1),
            "$expand=treeType2s($levels=5;$filter=index in (1, 2))",
            """
                [{ "_id": 1, "index": 1, "parentId": null, "categoryId": 1,
                 "treeType2s": [{ "_id": 1, "index": 1, "parentId": null, "categoryId": 1, "treeType1Id": 1 },
                 { "_id": 2, "index": 2, "parentId": 1, "categoryId": 1, "treeType1Id": 1 }
                 ]
                }]
                """,
            JSONCompareMode.LENIENT),
        Arguments.of(
            TREETYPE1_MONGO_COLLECTION_USAGE_INFO,
            Set.of(1),
            "$expand=children($levels=3;$filter=index in (2, 3, 4))",
            """
                [{ "_id": 1, "index": 1, "parentId": null, "categoryId": 1,
                 "children": [
                 { "_id": 2, "index": 2, "parentId": 1, "categoryId": 1 },
                 { "_id": 3, "index": 3, "parentId": 2, "categoryId": 2 },
                 { "_id": 4, "index": 4, "parentId": 3, "categoryId": 2 }
                 ]
                }]
                """,
            JSONCompareMode.NON_EXTENSIBLE),
        Arguments.of(
            TREETYPE1_MONGO_COLLECTION_USAGE_INFO,
            Set.of(1),
            "$expand=children($levels=3;$filter=index in (2, 4))",
            """
                [{ "_id": 1, "index": 1, "parentId": null, "categoryId": 1,
                 "children": [
                 { "_id": 2, "index": 2, "parentId": 1, "categoryId": 1 }
                 ]
                }]
                """,
            JSONCompareMode.NON_EXTENSIBLE),
        Arguments.of(
            TREETYPE1_MONGO_COLLECTION_USAGE_INFO,
            Set.of(1),
            "$expand=children($levels=3;$filter=index in (3, 4))",
            """
                [{ "_id": 1, "index": 1, "parentId": null, "categoryId": 1,
                 "children": [
                 ]
                }]
                """,
            JSONCompareMode.NON_EXTENSIBLE),
        Arguments.of(
            TREETYPE1_MONGO_COLLECTION_USAGE_INFO,
            Set.of(1),
            "$expand=children($levels=max;$orderby=index asc)",
            """
                [{ "_id": 1, "index": 1, "parentId": null, "categoryId": 1,
                 "children": [
                 { "_id": 2, "index": 2, "parentId": 1, "categoryId": 1 },
                 { "_id": 5, "index": 5, "parentId": 1, "categoryId": 1 },
                 { "_id": 3, "index": 3, "parentId": 2, "categoryId": 2 },
                 { "_id": 4, "index": 4, "parentId": 3, "categoryId": 2 },
                 { "_id": 6, "index": 6, "parentId": 4, "categoryId": 2 },
                 { "_id": 7, "index": 7, "parentId": 6, "categoryId": 2 }
                 ]
                }]
                """,
            JSONCompareMode.STRICT_ORDER),
        Arguments.of(
            TREETYPE1_MONGO_COLLECTION_USAGE_INFO,
            Set.of(1),
            "$expand=treeType2s($orderby=index asc)",
            """
                [{ "_id": 1, "index": 1, "parentId": null, "categoryId": 1,
                 "treeType2s": [
                 { "_id": 1, "index": 1, "parentId": null, "categoryId": 1, "treeType1Id": 1 },
                 { "_id": 2, "index": 2, "parentId": 1, "categoryId": 1, "treeType1Id": 1 },
                 { "_id": 3, "index": 3, "parentId": 2, "categoryId": 2, "treeType1Id": 1 }
                 ]
                }]
                """,
            JSONCompareMode.STRICT_ORDER),
        Arguments.of(
            TREETYPE1_MONGO_COLLECTION_USAGE_INFO,
            Set.of(1),
            "$expand=treeType2s($orderby=index desc)",
            """
                [{ "_id": 1, "index": 1, "parentId": null, "categoryId": 1,
                 "treeType2s": [
                 { "_id": 3, "index": 3, "parentId": 2, "categoryId": 2, "treeType1Id": 1 },
                 { "_id": 2, "index": 2, "parentId": 1, "categoryId": 1, "treeType1Id": 1 },
                 { "_id": 1, "index": 1, "parentId": null, "categoryId": 1, "treeType1Id": 1 }
                 ]
                }]
                """,
            JSONCompareMode.STRICT_ORDER),
        Arguments.of(
            TREETYPE1_MONGO_COLLECTION_USAGE_INFO,
            Set.of(1),
            "$expand=treeType2s($apply=concat(filter(categoryId eq 2),groupby((categoryId)));$orderby=categoryId asc)",
            """
                [{ "_id": 1, "index": 1, "parentId": null, "categoryId": 1,
                 "treeType2s": [
                 { "categoryId": 1 },
                 { "_id": 3, "index": 3, "parentId": 2, "categoryId": 2, "treeType1Id": 1 },
                 { "categoryId": 2 }
                 ]
                }]
                """,
            JSONCompareMode.NON_EXTENSIBLE),
        Arguments.of(
            TREETYPE1_MONGO_COLLECTION_USAGE_INFO,
            Set.of(1),
            "$expand=treeType2s($apply=groupby((categoryId),aggregate($count as totalCount))/filter(totalCount eq 1))",
            """
                [{ "_id": 1, "index": 1, "parentId": null, "categoryId": 1,
                 "treeType2s": [
                 { "categoryId": 2, "totalCount": 1 }
                 ]
                }]
                """,
            JSONCompareMode.NON_EXTENSIBLE),
        Arguments.of(
            TREETYPE1_MONGO_COLLECTION_USAGE_INFO,
            Set.of(10),
            "$expand=children($levels=max)",
            """
                [{ "_id": 10, "index": 10, "parentId": null, "categoryId": 1,
                 "children": [
                 { "_id": 11, "index": 11, "parentId": 10, "categoryId": 1 },
                 { "_id": 20, "index": 20, "parentId": 13, "categoryId": 1 },
                 { "_id": 23, "index": 23, "parentId": 14, "categoryId": 1 },
                 { "_id": 19, "index": 19, "parentId": 12, "categoryId": 1 },
                 { "_id": 12, "index": 12, "parentId": 10, "categoryId": 1 },
                 { "_id": 16, "index": 16, "parentId": 11, "categoryId": 1 },
                 { "_id": 24, "index": 24, "parentId": 14, "categoryId": 1 },
                 { "_id": 18, "index": 18, "parentId": 12, "categoryId": 1 },
                 { "_id": 13, "index": 13, "parentId": 10, "categoryId": 1 },
                 { "_id": 21, "index": 21, "parentId": 14, "categoryId": 1 },
                 { "_id": 17, "index": 17, "parentId": 12, "categoryId": 1 },
                 { "_id": 15, "index": 15, "parentId": 11, "categoryId": 1 },
                 { "_id": 22, "index": 22, "parentId": 14, "categoryId": 1 },
                 { "_id": 14, "index": 14, "parentId": 11, "categoryId": 1 }
                 ]
                }]
                """,
            JSONCompareMode.NON_EXTENSIBLE),
        Arguments.of(
            TREETYPE1_MONGO_COLLECTION_USAGE_INFO,
            Set.of(10),
            "$expand=children($levels=max;$top=2;$orderby=index asc)",
            """
                [{ "_id": 10, "index": 10, "parentId": null, "categoryId": 1,
                 "children": [
                 { "_id": 11, "index": 11, "parentId": 10, "categoryId": 1 },
                 { "_id": 12, "index": 12, "parentId": 10, "categoryId": 1 },
                 { "_id": 14, "index": 14, "parentId": 11, "categoryId": 1 },
                 { "_id": 15, "index": 15, "parentId": 11, "categoryId": 1 },
                 { "_id": 17, "index": 17, "parentId": 12, "categoryId": 1 },
                 { "_id": 18, "index": 18, "parentId": 12, "categoryId": 1 },
                 { "_id": 21, "index": 21, "parentId": 14, "categoryId": 1 },
                 { "_id": 22, "index": 22, "parentId": 14, "categoryId": 1 }
                 ]
                }]
                """,
            JSONCompareMode.STRICT));
  }

  private static Stream<Arguments> provideCombinedFilterAndExpandData() {
    return Stream.of(
        Arguments.of(
            TREETYPE1_MONGO_COLLECTION_USAGE_INFO,
            "$filter=_id eq 1&$expand=category,children",
            """
                [{ "_id": 1, "index": 1, "parentId": null, "categoryId": 1,
                 "category": { "_id": 1, "name": "Category 1" },
                 "children": [
                 { "_id": 2, "index": 2, "parentId": 1, "categoryId": 1 },
                 { "_id": 5, "index": 5, "parentId": 1, "categoryId": 1 }
                 ]
                }]
                """,
            JSONCompareMode.LENIENT),
        Arguments.of(
            TREETYPE1_MONGO_COLLECTION_USAGE_INFO,
            "$filter=_id eq 1&$expand=category&$select=index",
            """
                [{ "index": 1,
                 "category": { "_id": 1, "name": "Category 1" }
                }]
                """,
            JSONCompareMode.NON_EXTENSIBLE));
  }

  private static Stream<Arguments> provideApplyExpandData() {
    return Stream.of(
        Arguments.of(
            TREETYPE1_MONGO_COLLECTION_USAGE_INFO,
            Set.of(1),
            "$apply=expand(children,expand(treeType2s))",
            """
                [{ "_id": 1, "index": 1, "parentId": null, "categoryId": 1,
                 "children": [
                  { "_id": 2, "index": 2, "parentId": 1, "categoryId": 1,
                   "treeType2s": [
                    { "_id": 4, "index": 4, "categoryId": 1 },
                    { "_id": 5, "index": 5, "parentId": 4, "categoryId": 1, "treeType1Id": 2 },
                    { "_id": 6, "index": 6, "parentId": 5, "categoryId": 2, "treeType1Id": 2 }
                   ]
                  },
                  { "_id": 5, "index": 5, "parentId": 1, "categoryId": 1 }
                 ]
                }]
                """,
            JSONCompareMode.LENIENT),
        Arguments.of(
            TREETYPE1_MONGO_COLLECTION_USAGE_INFO,
            Set.of(2, 5, 3, 4, 6, 7),
            "$apply=expand(treeType2s)",
            """
                [
                 { "_id": 2, "index": 2, "parentId": 1, "categoryId": 1,
                  "treeType2s": [
                   { "_id": 4, "index": 4, "categoryId": 1 },
                   { "_id": 5, "index": 5, "parentId": 4, "categoryId": 1, "treeType1Id": 2 },
                   { "_id": 6, "index": 6, "parentId": 5, "categoryId": 2, "treeType1Id": 2 }
                  ]
                 },
                 { "_id": 5, "index": 5, "parentId": 1, "categoryId": 1 },
                 { "_id": 3, "index": 3, "parentId": 2, "categoryId": 2 },
                 { "_id": 4, "index": 4, "parentId": 3, "categoryId": 2 },
                 { "_id": 6, "index": 6, "parentId": 4, "categoryId": 2 },
                 { "_id": 7, "index": 7, "parentId": 6, "categoryId": 2 }
                ]
                """,
            JSONCompareMode.LENIENT),
        Arguments.of(
            TREETYPE1_MONGO_COLLECTION_USAGE_INFO,
            Set.of(2, 5, 6, 7),
            "$apply=expand(treeType2s,filter(index gt 5))",
            """
                [
                 { "_id": 2, "index": 2, "parentId": 1, "categoryId": 1,
                  "treeType2s": [
                   { "_id": 6, "index": 6, "parentId": 5, "categoryId": 2, "treeType1Id": 2 }
                  ]
                 },
                 { "_id": 5, "index": 5, "parentId": 1, "categoryId": 1 },
                 { "_id": 6, "index": 6, "parentId": 4, "categoryId": 2 },
                 { "_id": 7, "index": 7, "parentId": 6, "categoryId": 2 }
                ]
                """,
            JSONCompareMode.LENIENT),
        Arguments.of(
            TREETYPE1_MONGO_COLLECTION_USAGE_INFO,
            Set.of(2, 5),
            "$apply=expand(parent)",
            """
                [
                 { "_id": 2, "index": 2, "parentId": 1, "categoryId": 1,
                  "parent": { "_id": 1, "index": 1, "parentId": null, "categoryId": 1 }
                 },
                 { "_id": 5, "index": 5, "parentId": 1, "categoryId": 1,
                  "parent": { "_id": 1, "index": 1, "parentId": null, "categoryId": 1 }
                 }
                ]
                """,
            JSONCompareMode.LENIENT));
  }
}
