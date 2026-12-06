package com.github.starnowski.jamolingo.perf;

import com.github.starnowski.jamolingo.junit5.MongoDocument;
import com.github.starnowski.jamolingo.junit5.MongoSetup;
import com.github.starnowski.jamolingo.junit5.QuarkusMongoDataLoaderExtension;
import com.github.starnowski.jamolingo.junit5.SearchIndex;
import com.mongodb.ExplainVerbosity;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoCollection;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.bson.Document;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

@QuarkusTest
@QuarkusTestResource(value = EmbeddedMongoResource.class, restrictToAnnotatedClass = true)
@ExtendWith(QuarkusMongoDataLoaderExtension.class)
public class ExplainAnalyzeResultFactoryLookUpStageTest {

  private static final String TEST_DATABASE = "test_db";
  private static final String TEST_COLLECTION = "docs";
  @Inject MongoClient mongoClient;

  // test data
  // items (parent - child)
  // item 1
  // item 2 -> parent item 1
  // item 3 -> parent item 1
  // item 4 -> parent item 1
  // item 5 -> parent item 2
  // item 6 -> parent item 4

  public static Stream<Arguments> provideShouldResolveCorrectIndexValueWhenIndexWasAdded() {
    return Stream.of(
        // $match with _id equal 1 and $lookup "children" with index on parent
        Arguments.of(
            Arrays.asList(
                Document.parse(
                    """
                {
                    "$lookup": {
                        "from": "%s",
                                   "localField": "_id",
                                   "foreignField": "parent",
                                   "as": "children"
                    }
                }
                """
                        .formatted(TEST_COLLECTION))),
            DefaultExplainAnalyzeLookupResult.builder()
                .addLookUpStageIndexAnalyzeResult(
                    DefaultExplainAnalyzeLookupResult.DefaultLookUpStageIndexAnalyzeResult.builder()
                        .withIndexValue(ExplainAnalyzeResult.IndexValueRepresentation.FETCH_IXSCAN)
                        .withAsField("parent")
                        .withLocalField("_id")
                        .withForeignField("parent")
                        .withStrategy("IndexedLoopJoin")
                        .withForeignCollection("test_db.docs")
                        .withAsField("children")
                        .withIndexName("parent_1")
                        .build())
                .build()),
        // $match with _id equal 1 and $lookup "children" with index on parent and $lookup
        Arguments.of(
            Arrays.asList(
                Document.parse(
                    """
                {
                    "$match": {
                        "_id": 1
                    }
                }
                """
                        .formatted(TEST_COLLECTION)),
                Document.parse(
                    """
                {
                    "$lookup": {
                        "from": "%s",
                                   "localField": "_id",
                                   "foreignField": "parent",
                                   "as": "children"
                    }
                }
                """
                        .formatted(TEST_COLLECTION))),
            DefaultExplainAnalyzeLookupResult.builder().build()));
  }

  public static Stream<Arguments> provideShouldResolveCorrectIndexValueWhenIndexWasNotAdded() {
    return Stream.of(
        // $match with _id equal 1 and $lookup "children" with index on parent
        Arguments.of(
            Arrays.asList(
                Document.parse(
                    """
                                {
                                    "$lookup": {
                                        "from": "%s",
                                                   "localField": "_id",
                                                   "foreignField": "parent",
                                                   "as": "children"
                                    }
                                }
                                """
                        .formatted(TEST_COLLECTION))),
            DefaultExplainAnalyzeLookupResult.builder()
                .addLookUpStageIndexAnalyzeResult(
                    DefaultExplainAnalyzeLookupResult.DefaultLookUpStageIndexAnalyzeResult.builder()
                        .withIndexValue(ExplainAnalyzeResult.IndexValueRepresentation.COLLSCAN)
                        .withAsField("parent")
                        .withLocalField("_id")
                        .withForeignField("parent")
                        .withStrategy("IndexedLoopJoin")
                        .withForeignCollection("test_db.docs")
                        .withAsField("children")
                        .withIndexName("parent_1")
                        .build())
                .build()),
        // $match with _id equal 1 and $lookup "children" with index on parent and $lookup
        Arguments.of(
            Arrays.asList(
                Document.parse(
                    """
                                {
                                    "$match": {
                                        "_id": 1
                                    }
                                }
                                """
                        .formatted(TEST_COLLECTION)),
                Document.parse(
                    """
                                {
                                    "$lookup": {
                                        "from": "%s",
                                                   "localField": "_id",
                                                   "foreignField": "parent",
                                                   "as": "children"
                                    }
                                }
                                """
                        .formatted(TEST_COLLECTION))),
            DefaultExplainAnalyzeLookupResult.builder()
                .addLookUpStageIndexAnalyzeResult(
                    DefaultExplainAnalyzeLookupResult.DefaultLookUpStageIndexAnalyzeResult.builder()
                        .withIndexValue(ExplainAnalyzeResult.IndexValueRepresentation.COLLSCAN)
                        .withAsField("parent")
                        .withLocalField("_id")
                        .withForeignField("parent")
                        .withStrategy("IndexedLoopJoin")
                        .withForeignCollection("test_db.docs")
                        .withAsField("children")
                        .withIndexName("parent_1")
                        .build())
                .build()));
  }

  @ParameterizedTest
  @MethodSource("provideShouldResolveCorrectIndexValueWhenIndexWasAdded")
  //  @Test
  @MongoSetup(
      indexes = {
        @SearchIndex(database = TEST_DATABASE, collection = TEST_COLLECTION, fieldName = "parent")
      },
      mongoDocuments = {
        @MongoDocument(
            database = TEST_DATABASE,
            collection = TEST_COLLECTION,
            bsonFilePath = "data/lookup1.json")
      })
  public void shouldResolveCorrectIndexValueWhenIndexWasAdded(
      List<Document> pipeline, ExplainAnalyzeLookupResult explainAnalyzeLookupResult)
      throws IOException {
    test(pipeline, explainAnalyzeLookupResult);
  }

  private void test(
      List<Document> pipeline, ExplainAnalyzeLookupResult explainAnalyzeLookupResult) {
    // GIVEN TODO
    Document explain = getCollection().aggregate(pipeline).explain(ExplainVerbosity.QUERY_PLANNER);
    ExplainAnalyzeResultFactory tested = new ExplainAnalyzeResultFactory();

    // WHEN
    ExplainAnalyzeLookupResult current = tested.resolveLookUpIndexes(explain);

    // THEN TODO
    System.out.println(explain.toJson());
    Assertions.assertEquals(
        explainAnalyzeLookupResult.getLookUpStagesIndexAnalyzeResults(),
        current.getLookUpStagesIndexAnalyzeResults());
  }

  @ParameterizedTest
  @MethodSource("provideShouldResolveCorrectIndexValueWhenIndexWasNotAdded")
  //  @Test
  @MongoSetup(
      indexes = {@SearchIndex(database = TEST_DATABASE, collection = TEST_COLLECTION)},
      mongoDocuments = {
        @MongoDocument(
            database = TEST_DATABASE,
            collection = TEST_COLLECTION,
            bsonFilePath = "data/lookup1.json")
      })
  public void shouldResolveCorrectIndexValueWhenIndexWasNotAdded(
      List<Document> pipeline, ExplainAnalyzeLookupResult explainAnalyzeLookupResult)
      throws IOException {
    test(pipeline, explainAnalyzeLookupResult);
  }

  private MongoCollection getCollection() {
    return mongoClient.getDatabase(TEST_DATABASE).getCollection(TEST_COLLECTION);
  }

  // test case
  // $match with _id equal 1 and $lookup "children" with no index on parent
  // $lookup "children" with index on parent
  // $lookup "children" with no index on parent
  // "children.children" with index on parent
  // $match with _id equal 1 and $lookup "children.children" with no index on parent
  // $lookup "children.children" with index on parent
  // $lookup "children.children" with no index on parent
}
