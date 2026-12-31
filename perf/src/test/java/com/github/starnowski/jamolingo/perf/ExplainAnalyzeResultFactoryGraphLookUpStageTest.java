package com.github.starnowski.jamolingo.perf;

import com.github.starnowski.jamolingo.junit5.MongoDocument;
import com.github.starnowski.jamolingo.junit5.MongoSetup;
import com.github.starnowski.jamolingo.junit5.QuarkusMongoDataLoaderExtension;
import com.github.starnowski.jamolingo.junit5.SearchIndex;
import com.github.starnowski.jamolingo.test.utils.MongoVersion;
import com.github.starnowski.jamolingo.test.utils.MongoVersionResolver;
import com.github.starnowski.jamolingo.test.utils.quarkus.EmbeddedMongoResource;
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
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

@QuarkusTest
@QuarkusTestResource(value = EmbeddedMongoResource.class, restrictToAnnotatedClass = true)
@ExtendWith(QuarkusMongoDataLoaderExtension.class)
public class ExplainAnalyzeResultFactoryGraphLookUpStageTest {

  private static final String TEST_DATABASE = "test_db";
  private static final String TEST_COLLECTION = "docs";
  @Inject MongoClient mongoClient;

  // test data (data/lookup1.json)
  // items (parent - child)
  // item 1
  // item 2 -> parent item 1
  // item 3 -> parent item 1
  // item 4 -> parent item 1
  // item 5 -> parent item 2
  // item 6 -> parent item 4
  // item 7 -> parent item 5
  // item 8 -> parent item 6

  public static Stream<Arguments>
      provideShouldResolveGraphLookupMetadataWithoutIndexValueWithQueryPlannerWhenIndexWasAdded() {
    return provideGraphLookupArguments(null, null, null, null);
  }

  public static Stream<Arguments>
      provideShouldResolveGraphLookupMetadataWithoutIndexValueWithExecutionStatsWhenIndexWasAdded() {
    return provideGraphLookupArguments(null, null, null, null);
  }

  public static Stream<Arguments>
      provideShouldNotResolveIndexValueWithQueryPlannerButEnrichedIndexValuesByStaticAnalyzeWhenIndexWasAdded() {
    return provideGraphLookupArguments(
        ExplainAnalyzeResult.IndexValueRepresentation.FETCH_IXSCAN,
        "parent_index",
        ExplainAnalyzeResult.IndexValueRepresentation.FETCH_IXSCAN,
        "_id_");
  }

  public static Stream<Arguments>
      provideShouldEnrichOnlyIndexedGraphLookupStagesByStaticAnalyzeWhenIndexWasNotAdded() {
    return provideGraphLookupArguments(
        null, null, ExplainAnalyzeResult.IndexValueRepresentation.FETCH_IXSCAN, "_id_");
  }

  private static Stream<Arguments> provideGraphLookupArguments(
      ExplainAnalyzeResult.HasIndexValue parentIndexValue,
      String parentIndexName,
      ExplainAnalyzeResult.HasIndexValue idIndexValue,
      String idIndexName) {
    Document matchIdOne = Document.parse("{\"$match\": {\"_id\": 1}}");
    Document addFieldsExtra = Document.parse("{\"$addFields\": {\"extra\": 1}}");

    Document graphLookupChildren =
        Document.parse(
            """
            {
                "$graphLookup": {
                    "from": "%s",
                    "startWith": "$_id",
                    "connectFromField": "_id",
                    "connectToField": "parent",
                    "as": "children"
                }
            }
            """
                .formatted(TEST_COLLECTION));

    Document graphLookupChildrenWithDepth =
        Document.parse(
            """
            {
                "$graphLookup": {
                    "from": "%s",
                    "startWith": "$_id",
                    "connectFromField": "_id",
                    "connectToField": "parent",
                    "maxDepth": 4,
                    "depthField": "depth",
                    "as": "children"
                }
            }
            """
                .formatted(TEST_COLLECTION));

    Document graphLookupAncestors =
        Document.parse(
            """
            {
                "$graphLookup": {
                    "from": "%s",
                    "startWith": "$parent",
                    "connectFromField": "parent",
                    "connectToField": "_id",
                    "as": "ancestors"
                }
            }
            """
                .formatted(TEST_COLLECTION));

    Document lookupWithNestedGraphLookupWithDepth =
        Document.parse(
            """
            {
                "$lookup": {
                    "from": "%s",
                    "localField": "_id",
                    "foreignField": "parent",
                    "pipeline": [
                        {
                            "$graphLookup": {
                                "from": "%s",
                                "startWith": "$_id",
                                "connectFromField": "_id",
                                "connectToField": "parent",
                                "maxDepth": 4,
                                "depthField": "depth",
                                "as": "descendants"
                            }
                        }
                    ],
                    "as": "children"
                }
            }
            """
                .formatted(TEST_COLLECTION, TEST_COLLECTION));

    Document lookupWithNestedGraphLookup =
        Document.parse(
            """
            {
                "$lookup": {
                    "from": "%s",
                    "localField": "_id",
                    "foreignField": "parent",
                    "pipeline": [
                        {
                            "$graphLookup": {
                                "from": "%s",
                                "startWith": "$_id",
                                "connectFromField": "_id",
                                "connectToField": "parent",
                                "as": "descendants"
                            }
                        }
                    ],
                    "as": "children"
                }
            }
            """
                .formatted(TEST_COLLECTION, TEST_COLLECTION));

    Document lookupParentWithNestedGraphLookup =
        Document.parse(
            """
            {
                "$lookup": {
                    "from": "%s",
                    "localField": "parent",
                    "foreignField": "_id",
                    "pipeline": [
                        {
                            "$graphLookup": {
                                "from": "%s",
                                "startWith": "$_id",
                                "connectFromField": "_id",
                                "connectToField": "parent",
                                "as": "descendants"
                            }
                        }
                    ],
                    "as": "parentDoc"
                }
            }
            """
                .formatted(TEST_COLLECTION, TEST_COLLECTION));

    Document deeplyNestedLookupWithGraphLookup =
        Document.parse(
            """
            {
                "$lookup": {
                    "from": "%s",
                    "localField": "_id",
                    "foreignField": "parent",
                    "pipeline": [
                        {
                            "$lookup": {
                                "from": "%s",
                                "localField": "_id",
                                "foreignField": "parent",
                                "pipeline": [
                                    {
                                        "$graphLookup": {
                                            "from": "%s",
                                            "startWith": "$_id",
                                            "connectFromField": "_id",
                                            "connectToField": "parent",
                                            "as": "descendants"
                                        }
                                    }
                                ],
                                "as": "children"
                            }
                        }
                    ],
                    "as": "children"
                }
            }
            """
                .formatted(TEST_COLLECTION, TEST_COLLECTION, TEST_COLLECTION));

    ExplainAnalyzeGraphLookupResult.GraphLookUpStageIndexAnalyzeResult childrenStage =
        DefaultExplainAnalyzeGraphLookupResult.DefaultGraphLookUpStageIndexAnalyzeResult.builder()
            .withIndexValue(parentIndexValue)
            .withForeignCollection("test_db.docs")
            .withStartWith("$_id")
            .withConnectFromField("_id")
            .withConnectToField("parent")
            .withAsField("children")
            .withMaxDepth(null)
            .withDepthField(null)
            .withIndexName(parentIndexName)
            .build();

    ExplainAnalyzeGraphLookupResult.GraphLookUpStageIndexAnalyzeResult childrenWithDepthStage =
        DefaultExplainAnalyzeGraphLookupResult.DefaultGraphLookUpStageIndexAnalyzeResult.builder()
            .withIndexValue(parentIndexValue)
            .withForeignCollection("test_db.docs")
            .withStartWith("$_id")
            .withConnectFromField("_id")
            .withConnectToField("parent")
            .withAsField("children")
            .withMaxDepth(4)
            .withDepthField("depth")
            .withIndexName(parentIndexName)
            .build();

    ExplainAnalyzeGraphLookupResult.GraphLookUpStageIndexAnalyzeResult ancestorsStage =
        DefaultExplainAnalyzeGraphLookupResult.DefaultGraphLookUpStageIndexAnalyzeResult.builder()
            .withIndexValue(idIndexValue)
            .withForeignCollection("test_db.docs")
            .withStartWith("$parent")
            .withConnectFromField("parent")
            .withConnectToField("_id")
            .withAsField("ancestors")
            .withMaxDepth(null)
            .withDepthField(null)
            .withIndexName(idIndexName)
            .build();

    ExplainAnalyzeGraphLookupResult.GraphLookUpStageIndexAnalyzeResult descendantsWithDepthStage =
        DefaultExplainAnalyzeGraphLookupResult.DefaultGraphLookUpStageIndexAnalyzeResult.builder()
            .withIndexValue(parentIndexValue)
            .withForeignCollection("test_db.docs")
            .withStartWith("$_id")
            .withConnectFromField("_id")
            .withConnectToField("parent")
            .withAsField("descendants")
            .withMaxDepth(4)
            .withDepthField("depth")
            .withIndexName(parentIndexName)
            .build();

    ExplainAnalyzeGraphLookupResult.GraphLookUpStageIndexAnalyzeResult descendantsStage =
        DefaultExplainAnalyzeGraphLookupResult.DefaultGraphLookUpStageIndexAnalyzeResult.builder()
            .withIndexValue(parentIndexValue)
            .withForeignCollection("test_db.docs")
            .withStartWith("$_id")
            .withConnectFromField("_id")
            .withConnectToField("parent")
            .withAsField("descendants")
            .withMaxDepth(null)
            .withDepthField(null)
            .withIndexName(parentIndexName)
            .build();

    ExplainAnalyzeGraphLookupResult expectedChildren =
        DefaultExplainAnalyzeGraphLookupResult.builder()
            .addGraphLookUpStageIndexAnalyzeResult(childrenStage)
            .build();

    ExplainAnalyzeGraphLookupResult expectedChildrenWithDepth =
        DefaultExplainAnalyzeGraphLookupResult.builder()
            .addGraphLookUpStageIndexAnalyzeResult(childrenWithDepthStage)
            .build();

    ExplainAnalyzeGraphLookupResult expectedChained =
        DefaultExplainAnalyzeGraphLookupResult.builder()
            .addGraphLookUpStageIndexAnalyzeResult(childrenStage)
            .addGraphLookUpStageIndexAnalyzeResult(ancestorsStage)
            .build();

    ExplainAnalyzeGraphLookupResult expectedDescendantsWithDepth =
        DefaultExplainAnalyzeGraphLookupResult.builder()
            .addGraphLookUpStageIndexAnalyzeResult(descendantsWithDepthStage)
            .build();

    ExplainAnalyzeGraphLookupResult expectedDescendants =
        DefaultExplainAnalyzeGraphLookupResult.builder()
            .addGraphLookUpStageIndexAnalyzeResult(descendantsStage)
            .build();

    ExplainAnalyzeGraphLookupResult expectedNestedAndTopLevel =
        DefaultExplainAnalyzeGraphLookupResult.builder()
            .addGraphLookUpStageIndexAnalyzeResult(descendantsStage)
            .addGraphLookUpStageIndexAnalyzeResult(ancestorsStage)
            .build();

    return Stream.of(
        // 1. Standalone $graphLookup "children"
        Arguments.of(Arrays.asList(graphLookupChildren), expectedChildren),
        // 2. $match with _id equal 1 and $graphLookup "children" with maxDepth and depthField
        Arguments.of(
            Arrays.asList(matchIdOne, graphLookupChildrenWithDepth), expectedChildrenWithDepth),
        // 3. Chained $graphLookup: "children" (parent) + "ancestors" (_id)
        Arguments.of(Arrays.asList(graphLookupChildren, graphLookupAncestors), expectedChained),
        // 4. $match with _id equal 1 and chained $graphLookup ("children" + "ancestors")
        Arguments.of(
            Arrays.asList(matchIdOne, graphLookupChildren, graphLookupAncestors), expectedChained),
        // 5. $graphLookup "children" followed by $addFields
        Arguments.of(Arrays.asList(graphLookupChildren, addFieldsExtra), expectedChildren),
        // 6. $lookup "children" with nested $graphLookup "descendants" (maxDepth + depthField)
        Arguments.of(
            Arrays.asList(lookupWithNestedGraphLookupWithDepth), expectedDescendantsWithDepth),
        // 7. $match with _id equal 1 and $lookup "children" with nested $graphLookup "descendants"
        Arguments.of(Arrays.asList(matchIdOne, lookupWithNestedGraphLookup), expectedDescendants),
        // 8. $lookup "parentDoc" with nested $graphLookup "descendants" + top-level $graphLookup
        // "ancestors"
        Arguments.of(
            Arrays.asList(lookupParentWithNestedGraphLookup, graphLookupAncestors),
            expectedNestedAndTopLevel),
        // 9. $match with _id equal 1 and 2-level nested $lookup containing $graphLookup
        // "descendants"
        Arguments.of(
            Arrays.asList(matchIdOne, deeplyNestedLookupWithGraphLookup), expectedDescendants));
  }

  @ParameterizedTest
  @MethodSource(
      "provideShouldResolveGraphLookupMetadataWithoutIndexValueWithQueryPlannerWhenIndexWasAdded")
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
  public void shouldResolveGraphLookupMetadataWithoutIndexValueWithQueryPlannerWhenIndexWasAdded(
      List<Document> pipeline, ExplainAnalyzeGraphLookupResult expectedResult) throws IOException {
    MongoVersion mongoVersion = MongoVersionResolver.resolve(mongoClient);
    Assumptions.assumeTrue(mongoVersion.getMajor() == 6 && mongoVersion.getMinor() < 18);
    testResolve(pipeline, expectedResult, ExplainVerbosity.QUERY_PLANNER);
  }

  @ParameterizedTest
  @MethodSource(
      "provideShouldResolveGraphLookupMetadataWithoutIndexValueWithExecutionStatsWhenIndexWasAdded")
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
  public void shouldResolveGraphLookupMetadataWithoutIndexValueWithExecutionStatsWhenIndexWasAdded(
      List<Document> pipeline, ExplainAnalyzeGraphLookupResult expectedResult) throws IOException {
    testResolve(pipeline, expectedResult, ExplainVerbosity.EXECUTION_STATS);
  }

  @ParameterizedTest
  @MethodSource(
      "provideShouldNotResolveIndexValueWithQueryPlannerButEnrichedIndexValuesByStaticAnalyzeWhenIndexWasAdded")
  @MongoSetup(
      indexes = {
        @SearchIndex(
            database = TEST_DATABASE,
            collection = TEST_COLLECTION,
            fieldName = "parent",
            indexName = "parent_index")
      },
      mongoDocuments = {
        @MongoDocument(
            database = TEST_DATABASE,
            collection = TEST_COLLECTION,
            bsonFilePath = "data/lookup1.json")
      })
  public void
      shouldNotResolveIndexValueWithQueryPlannerButEnrichedIndexValuesByStaticAnalyzeWhenIndexWasAdded(
          List<Document> pipeline, ExplainAnalyzeGraphLookupResult expectedResult)
          throws IOException {
    testEnrich(pipeline, expectedResult);
  }

  @ParameterizedTest
  @MethodSource(
      "provideShouldEnrichOnlyIndexedGraphLookupStagesByStaticAnalyzeWhenIndexWasNotAdded")
  @MongoSetup(
      indexes = {@SearchIndex(database = TEST_DATABASE, collection = TEST_COLLECTION)},
      mongoDocuments = {
        @MongoDocument(
            database = TEST_DATABASE,
            collection = TEST_COLLECTION,
            bsonFilePath = "data/lookup1.json")
      })
  public void shouldEnrichOnlyIndexedGraphLookupStagesByStaticAnalyzeWhenIndexWasNotAdded(
      List<Document> pipeline, ExplainAnalyzeGraphLookupResult expectedResult) throws IOException {
    testEnrich(pipeline, expectedResult);
  }

  private void testResolve(
      List<Document> pipeline,
      ExplainAnalyzeGraphLookupResult expectedResult,
      ExplainVerbosity verbosity) {
    // GIVEN
    Document explain = getCollection().aggregate(pipeline).explain(verbosity);
    ExplainAnalyzeResultFactory tested = new ExplainAnalyzeResultFactory();
    System.out.println(explain.toJson());

    // WHEN
    ExplainAnalyzeGraphLookupResult current = tested.resolveGraphLookUpIndexes(explain);

    // THEN
    Assertions.assertEquals(
        expectedResult.getGraphLookUpStagesIndexAnalyzeResults(),
        current.getGraphLookUpStagesIndexAnalyzeResults());
  }

  private void testEnrich(List<Document> pipeline, ExplainAnalyzeGraphLookupResult expectedResult) {
    // GIVEN
    Document explain = getCollection().aggregate(pipeline).explain(ExplainVerbosity.QUERY_PLANNER);
    ExplainAnalyzeResultFactory tested = new ExplainAnalyzeResultFactory();
    System.out.println(explain.toJson());

    // WHEN
    ExplainAnalyzeGraphLookupResult initial = tested.resolveGraphLookUpIndexes(explain);
    Assertions.assertFalse(initial.getGraphLookUpStagesIndexAnalyzeResults().isEmpty());
    initial
        .getGraphLookUpStagesIndexAnalyzeResults()
        .forEach(
            stage -> {
              Assertions.assertNull(stage.getIndexValue());
              Assertions.assertNull(stage.getIndexName());
            });

    ExplainAnalyzeGraphLookupResult current =
        tested.tryEnrichGraphLookUpIndexesByIndexDefinitions(
            explain,
            (database, collection, foreignField) -> {
              for (Document indexDoc :
                  mongoClient.getDatabase(database).getCollection(collection).listIndexes()) {
                Document key = indexDoc.get("key", Document.class);
                if (key != null && !key.isEmpty()) {
                  String firstKey = key.keySet().iterator().next();
                  if (foreignField.equals(firstKey)) {
                    return indexDoc;
                  }
                }
              }
              return null;
            });

    // THEN
    Assertions.assertEquals(
        expectedResult.getGraphLookUpStagesIndexAnalyzeResults(),
        current.getGraphLookUpStagesIndexAnalyzeResults());
  }

  private MongoCollection getCollection() {
    return mongoClient.getDatabase(TEST_DATABASE).getCollection(TEST_COLLECTION);
  }
}
