package com.github.starnowski.jamolingo.perf;

import com.github.starnowski.jamolingo.junit5.MongoDocument;
import com.github.starnowski.jamolingo.junit5.MongoSetup;
import com.github.starnowski.jamolingo.junit5.QuarkusMongoDataLoaderExtension;
import com.github.starnowski.jamolingo.junit5.SearchIndex;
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
public class ExplainAnalyzeResultFactoryLookUpStageTest extends AbstractTest {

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
  // item 7 -> parent item 5
  // item 8 -> parent item 6

  public static Stream<Arguments> provideShouldResolveCorrectIndexValueWhenIndexWasAdded() {
    return Stream.of(
        // $lookup "children" with index on parent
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
                        .withLocalField("_id")
                        .withForeignField("parent")
                        .withStrategy("IndexedLoopJoin")
                        .withForeignCollection("test_db.docs")
                        .withAsField("children")
                        .withIndexName("parent_1")
                        .build())
                .build()),
        // $match with _id equal 1 and $lookup "children" with index on parent
        Arguments.of(
            Arrays.asList(
                Document.parse(
                    """
                {
                    "$match": {
                        "_id": 1
                    }
                }
                """),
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
                        .withLocalField("_id")
                        .withForeignField("parent")
                        .withStrategy("IndexedLoopJoin")
                        .withForeignCollection("test_db.docs")
                        .withAsField("children")
                        .withIndexName("parent_1")
                        .build())
                .build()),
        // Chained SBE $lookup: "children" followed by "grandchildren" with index on parent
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
                        .formatted(TEST_COLLECTION)),
                Document.parse(
                    """
                {
                    "$lookup": {
                        "from": "%s",
                        "localField": "children._id",
                        "foreignField": "parent",
                        "as": "grandchildren"
                    }
                }
                """
                        .formatted(TEST_COLLECTION))),
            DefaultExplainAnalyzeLookupResult.builder()
                .addLookUpStageIndexAnalyzeResult(
                    DefaultExplainAnalyzeLookupResult.DefaultLookUpStageIndexAnalyzeResult.builder()
                        .withIndexValue(ExplainAnalyzeResult.IndexValueRepresentation.FETCH_IXSCAN)
                        .withLocalField("_id")
                        .withForeignField("parent")
                        .withStrategy("IndexedLoopJoin")
                        .withForeignCollection("test_db.docs")
                        .withAsField("children")
                        .withIndexName("parent_1")
                        .build())
                .addLookUpStageIndexAnalyzeResult(
                    DefaultExplainAnalyzeLookupResult.DefaultLookUpStageIndexAnalyzeResult.builder()
                        .withIndexValue(ExplainAnalyzeResult.IndexValueRepresentation.FETCH_IXSCAN)
                        .withLocalField("children._id")
                        .withForeignField("parent")
                        .withStrategy("IndexedLoopJoin")
                        .withForeignCollection("test_db.docs")
                        .withAsField("grandchildren")
                        .withIndexName("parent_1")
                        .build())
                .build()),
        // $match with _id equal 1 and chained SBE $lookup ("children" + "parentDoc")
        Arguments.of(
            Arrays.asList(
                Document.parse(
                    """
                {
                    "$match": {
                        "_id": 1
                    }
                }
                """),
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
                        .formatted(TEST_COLLECTION)),
                Document.parse(
                    """
                {
                    "$lookup": {
                        "from": "%s",
                        "localField": "parent",
                        "foreignField": "_id",
                        "as": "parentDoc"
                    }
                }
                """
                        .formatted(TEST_COLLECTION))),
            DefaultExplainAnalyzeLookupResult.builder()
                .addLookUpStageIndexAnalyzeResult(
                    DefaultExplainAnalyzeLookupResult.DefaultLookUpStageIndexAnalyzeResult.builder()
                        .withIndexValue(ExplainAnalyzeResult.IndexValueRepresentation.FETCH_IXSCAN)
                        .withLocalField("_id")
                        .withForeignField("parent")
                        .withStrategy("IndexedLoopJoin")
                        .withForeignCollection("test_db.docs")
                        .withAsField("children")
                        .withIndexName("parent_1")
                        .build())
                .addLookUpStageIndexAnalyzeResult(
                    DefaultExplainAnalyzeLookupResult.DefaultLookUpStageIndexAnalyzeResult.builder()
                        .withIndexValue(ExplainAnalyzeResult.IndexValueRepresentation.FETCH_IXSCAN)
                        .withLocalField("parent")
                        .withForeignField("_id")
                        .withStrategy("IndexedLoopJoin")
                        .withForeignCollection("test_db.docs")
                        .withAsField("parentDoc")
                        .withIndexName("_id_")
                        .build())
                .build()),
        // $cursor-nested SBE $lookup followed by $addFields with index on parent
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
                        .formatted(TEST_COLLECTION)),
                Document.parse(
                    """
                {
                    "$addFields": {
                        "extra": 1
                    }
                }
                """)),
            DefaultExplainAnalyzeLookupResult.builder()
                .addLookUpStageIndexAnalyzeResult(
                    DefaultExplainAnalyzeLookupResult.DefaultLookUpStageIndexAnalyzeResult.builder()
                        .withIndexValue(ExplainAnalyzeResult.IndexValueRepresentation.FETCH_IXSCAN)
                        .withLocalField("_id")
                        .withForeignField("parent")
                        .withStrategy("IndexedLoopJoin")
                        .withForeignCollection("test_db.docs")
                        .withAsField("children")
                        .withIndexName("parent_1")
                        .build())
                .build()));
  }

  public static Stream<Arguments> provideShouldResolveCorrectIndexValueWhenIndexWasNotAdded() {
    return Stream.of(
        // $lookup "children" with no index on parent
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
                        .withLocalField("_id")
                        .withForeignField("parent")
                        .withStrategy("HashJoin")
                        .withForeignCollection("test_db.docs")
                        .withAsField("children")
                        .withIndexName(null)
                        .build())
                .build()),
        // $match with _id equal 1 and $lookup "children" with no index on parent
        Arguments.of(
            Arrays.asList(
                Document.parse(
                    """
                {
                    "$match": {
                        "_id": 1
                    }
                }
                """),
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
                        .withLocalField("_id")
                        .withForeignField("parent")
                        .withStrategy("HashJoin")
                        .withForeignCollection("test_db.docs")
                        .withAsField("children")
                        .withIndexName(null)
                        .build())
                .build()),
        // Chained SBE $lookup: "children" followed by "grandchildren" with no index on parent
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
                        .formatted(TEST_COLLECTION)),
                Document.parse(
                    """
                {
                    "$lookup": {
                        "from": "%s",
                        "localField": "children._id",
                        "foreignField": "parent",
                        "as": "grandchildren"
                    }
                }
                """
                        .formatted(TEST_COLLECTION))),
            DefaultExplainAnalyzeLookupResult.builder()
                .addLookUpStageIndexAnalyzeResult(
                    DefaultExplainAnalyzeLookupResult.DefaultLookUpStageIndexAnalyzeResult.builder()
                        .withIndexValue(ExplainAnalyzeResult.IndexValueRepresentation.COLLSCAN)
                        .withLocalField("_id")
                        .withForeignField("parent")
                        .withStrategy("HashJoin")
                        .withForeignCollection("test_db.docs")
                        .withAsField("children")
                        .withIndexName(null)
                        .build())
                .addLookUpStageIndexAnalyzeResult(
                    DefaultExplainAnalyzeLookupResult.DefaultLookUpStageIndexAnalyzeResult.builder()
                        .withIndexValue(ExplainAnalyzeResult.IndexValueRepresentation.COLLSCAN)
                        .withLocalField("children._id")
                        .withForeignField("parent")
                        .withStrategy("HashJoin")
                        .withForeignCollection("test_db.docs")
                        .withAsField("grandchildren")
                        .withIndexName(null)
                        .build())
                .build()),
        // Mixed chained SBE $lookup: unindexed "children" + indexed "parentDoc" (_id_)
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
                        .formatted(TEST_COLLECTION)),
                Document.parse(
                    """
                {
                    "$lookup": {
                        "from": "%s",
                        "localField": "parent",
                        "foreignField": "_id",
                        "as": "parentDoc"
                    }
                }
                """
                        .formatted(TEST_COLLECTION))),
            DefaultExplainAnalyzeLookupResult.builder()
                .addLookUpStageIndexAnalyzeResult(
                    DefaultExplainAnalyzeLookupResult.DefaultLookUpStageIndexAnalyzeResult.builder()
                        .withIndexValue(ExplainAnalyzeResult.IndexValueRepresentation.COLLSCAN)
                        .withLocalField("_id")
                        .withForeignField("parent")
                        .withStrategy("HashJoin")
                        .withForeignCollection("test_db.docs")
                        .withAsField("children")
                        .withIndexName(null)
                        .build())
                .addLookUpStageIndexAnalyzeResult(
                    DefaultExplainAnalyzeLookupResult.DefaultLookUpStageIndexAnalyzeResult.builder()
                        .withIndexValue(ExplainAnalyzeResult.IndexValueRepresentation.FETCH_IXSCAN)
                        .withLocalField("parent")
                        .withForeignField("_id")
                        .withStrategy("IndexedLoopJoin")
                        .withForeignCollection("test_db.docs")
                        .withAsField("parentDoc")
                        .withIndexName("_id_")
                        .build())
                .build()),
        // $cursor-nested SBE $lookup followed by $addFields with no index on parent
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
                        .formatted(TEST_COLLECTION)),
                Document.parse(
                    """
                {
                    "$addFields": {
                        "extra": 1
                    }
                }
                """)),
            DefaultExplainAnalyzeLookupResult.builder()
                .addLookUpStageIndexAnalyzeResult(
                    DefaultExplainAnalyzeLookupResult.DefaultLookUpStageIndexAnalyzeResult.builder()
                        .withIndexValue(ExplainAnalyzeResult.IndexValueRepresentation.COLLSCAN)
                        .withLocalField("_id")
                        .withForeignField("parent")
                        .withStrategy("HashJoin")
                        .withForeignCollection("test_db.docs")
                        .withAsField("children")
                        .withIndexName(null)
                        .build())
                .build()));
  }

  public static Stream<Arguments>
      provideShouldResolveCorrectIndexValueWithExecutionStatsWhenIndexWasAdded() {
    return provideMultiLevelClassicLookupArguments(
        ExplainAnalyzeResult.IndexValueRepresentation.FETCH_IXSCAN, "parent_1");
  }

  public static Stream<Arguments>
      provideShouldNotResolveIndexValueWithQueryPlannerWhenIndexWasAdded() {
    return provideMultiLevelClassicLookupArguments(null, null);
  }

  public static Stream<Arguments>
      provideShouldNotResolveIndexValueWithQueryPlannerButEnrichedIndexValuesByStaticAnalyzeWhenIndexWasAdded() {
    return provideMultiLevelClassicLookupArguments(
        ExplainAnalyzeResult.IndexValueRepresentation.FETCH_IXSCAN, "parent_index");
  }

  private static Stream<Arguments> provideMultiLevelClassicLookupArguments(
      ExplainAnalyzeResult.HasIndexValue expectedIndexValue, String expectedIndexName) {
    Document nestedChildrenLookup =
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
                                "as": "children"
                            }
                        }
                    ],
                    "as": "children"
                }
            }
            """
                .formatted(TEST_COLLECTION, TEST_COLLECTION));

    Document nestedGreatGrandChildrenLookup =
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
                                        "$lookup": {
                                            "from": "%s",
                                            "localField": "_id",
                                            "foreignField": "parent",
                                            "as": "children"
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

    Document matchIdOne = Document.parse("{\"$match\": {\"_id\": 1}}");
    // MongoDB 6.0 only flushes execution stats for a $lookup stage with absorbed $unwind when the
    // sub-cursor closes on a subsequent outer document, so match two documents for that case.
    Document matchIdOneAndTwo = Document.parse("{\"$match\": {\"_id\": {\"$in\": [1, 2]}}}");
    Document childrenLookup =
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
                .formatted(TEST_COLLECTION));
    Document unwindChildren =
        Document.parse(
            "{\"$unwind\": {\"path\": \"$children\", \"preserveNullAndEmptyArrays\": true}}");
    Document grandChildrenLookup =
        Document.parse(
            """
            {
                "$lookup": {
                    "from": "%s",
                    "localField": "children._id",
                    "foreignField": "parent",
                    "as": "children.children"
                }
            }
            """
                .formatted(TEST_COLLECTION));
    Document unwindGrandChildren =
        Document.parse(
            "{\"$unwind\": {\"path\": \"$children.children\","
                + " \"preserveNullAndEmptyArrays\": true}}");
    Document greatGrandChildrenLookup =
        Document.parse(
            """
            {
                "$lookup": {
                    "from": "%s",
                    "localField": "children.children._id",
                    "foreignField": "parent",
                    "as": "children.children.children"
                }
            }
            """
                .formatted(TEST_COLLECTION));

    ExplainAnalyzeLookupResult expectedNested =
        DefaultExplainAnalyzeLookupResult.builder()
            .addLookUpStageIndexAnalyzeResult(
                DefaultExplainAnalyzeLookupResult.DefaultLookUpStageIndexAnalyzeResult.builder()
                    .withIndexValue(expectedIndexValue)
                    .withLocalField("_id")
                    .withForeignField("parent")
                    .withStrategy(null)
                    .withForeignCollection("test_db.docs")
                    .withAsField("children")
                    .withIndexName(expectedIndexName)
                    .build())
            .build();

    ExplainAnalyzeLookupResult expectedUnwoundChained =
        DefaultExplainAnalyzeLookupResult.builder()
            .addLookUpStageIndexAnalyzeResult(
                DefaultExplainAnalyzeLookupResult.DefaultLookUpStageIndexAnalyzeResult.builder()
                    .withIndexValue(expectedIndexValue)
                    .withLocalField("_id")
                    .withForeignField("parent")
                    .withStrategy(null)
                    .withForeignCollection("test_db.docs")
                    .withAsField("children")
                    .withIndexName(expectedIndexName)
                    .build())
            .addLookUpStageIndexAnalyzeResult(
                DefaultExplainAnalyzeLookupResult.DefaultLookUpStageIndexAnalyzeResult.builder()
                    .withIndexValue(expectedIndexValue)
                    .withLocalField("children._id")
                    .withForeignField("parent")
                    .withStrategy(null)
                    .withForeignCollection("test_db.docs")
                    .withAsField("children.children")
                    .withIndexName(expectedIndexName)
                    .build())
            .build();

    ExplainAnalyzeLookupResult expectedThreeLevelUnwoundChained =
        DefaultExplainAnalyzeLookupResult.builder()
            .addLookUpStageIndexAnalyzeResult(
                DefaultExplainAnalyzeLookupResult.DefaultLookUpStageIndexAnalyzeResult.builder()
                    .withIndexValue(expectedIndexValue)
                    .withLocalField("_id")
                    .withForeignField("parent")
                    .withStrategy(null)
                    .withForeignCollection("test_db.docs")
                    .withAsField("children")
                    .withIndexName(expectedIndexName)
                    .build())
            .addLookUpStageIndexAnalyzeResult(
                DefaultExplainAnalyzeLookupResult.DefaultLookUpStageIndexAnalyzeResult.builder()
                    .withIndexValue(expectedIndexValue)
                    .withLocalField("children._id")
                    .withForeignField("parent")
                    .withStrategy(null)
                    .withForeignCollection("test_db.docs")
                    .withAsField("children.children")
                    .withIndexName(expectedIndexName)
                    .build())
            .addLookUpStageIndexAnalyzeResult(
                DefaultExplainAnalyzeLookupResult.DefaultLookUpStageIndexAnalyzeResult.builder()
                    .withIndexValue(expectedIndexValue)
                    .withLocalField("children.children._id")
                    .withForeignField("parent")
                    .withStrategy(null)
                    .withForeignCollection("test_db.docs")
                    .withAsField("children.children.children")
                    .withIndexName(expectedIndexName)
                    .build())
            .build();

    return Stream.of(
        // Nested $lookup "children.children" via sub-pipeline with index on parent
        Arguments.of(Arrays.asList(nestedChildrenLookup), expectedNested),
        // $match with _id equal 1 and nested $lookup "children.children" via sub-pipeline with
        // index on parent
        Arguments.of(Arrays.asList(matchIdOne, nestedChildrenLookup), expectedNested),
        // $lookup "children" + $unwind + $lookup "children.children" with index on parent
        Arguments.of(
            Arrays.asList(childrenLookup, unwindChildren, grandChildrenLookup),
            expectedUnwoundChained),
        // $match with _id in [1, 2] and $lookup "children" + $unwind + $lookup "children.children"
        // with index on parent
        Arguments.of(
            Arrays.asList(matchIdOneAndTwo, childrenLookup, unwindChildren, grandChildrenLookup),
            expectedUnwoundChained),
        // Nested $lookup "children.children.children" via sub-pipeline with index on parent
        Arguments.of(Arrays.asList(nestedGreatGrandChildrenLookup), expectedNested),
        // $match with _id equal 1 and nested $lookup "children.children.children" via sub-pipeline
        // with index on parent
        Arguments.of(Arrays.asList(matchIdOne, nestedGreatGrandChildrenLookup), expectedNested),
        // $lookup "children" + $unwind + $lookup "children.children" + $unwind + $lookup
        // "children.children.children" with index on parent
        Arguments.of(
            Arrays.asList(
                childrenLookup,
                unwindChildren,
                grandChildrenLookup,
                unwindGrandChildren,
                greatGrandChildrenLookup),
            expectedThreeLevelUnwoundChained),
        // $match with _id in [1, 2] and $lookup "children" + $unwind + $lookup "children.children"
        // + $unwind + $lookup "children.children.children" with index on parent
        Arguments.of(
            Arrays.asList(
                matchIdOneAndTwo,
                childrenLookup,
                unwindChildren,
                grandChildrenLookup,
                unwindGrandChildren,
                greatGrandChildrenLookup),
            expectedThreeLevelUnwoundChained));
  }

  public static Stream<Arguments>
      provideShouldResolveCorrectIndexValueWithExecutionStatsWhenIndexWasNotAdded() {
    Document nestedChildrenLookup =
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
                                "as": "children"
                            }
                        }
                    ],
                    "as": "children"
                }
            }
            """
                .formatted(TEST_COLLECTION, TEST_COLLECTION));

    Document matchIdOne = Document.parse("{\"$match\": {\"_id\": 1}}");
    // MongoDB 6.0 only flushes execution stats for a $lookup stage with absorbed $unwind when the
    // sub-cursor closes on a subsequent outer document, so match two documents for that case.
    Document matchIdOneAndTwo = Document.parse("{\"$match\": {\"_id\": {\"$in\": [1, 2]}}}");
    Document childrenLookup =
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
                .formatted(TEST_COLLECTION));
    Document unwindChildren =
        Document.parse(
            "{\"$unwind\": {\"path\": \"$children\", \"preserveNullAndEmptyArrays\": true}}");
    Document grandChildrenLookup =
        Document.parse(
            """
            {
                "$lookup": {
                    "from": "%s",
                    "localField": "children._id",
                    "foreignField": "parent",
                    "as": "children.children"
                }
            }
            """
                .formatted(TEST_COLLECTION));

    ExplainAnalyzeLookupResult expectedNested =
        DefaultExplainAnalyzeLookupResult.builder()
            .addLookUpStageIndexAnalyzeResult(
                DefaultExplainAnalyzeLookupResult.DefaultLookUpStageIndexAnalyzeResult.builder()
                    .withIndexValue(ExplainAnalyzeResult.IndexValueRepresentation.COLLSCAN)
                    .withLocalField("_id")
                    .withForeignField("parent")
                    .withStrategy(null)
                    .withForeignCollection("test_db.docs")
                    .withAsField("children")
                    .withIndexName(null)
                    .build())
            .build();

    ExplainAnalyzeLookupResult expectedUnwoundChained =
        DefaultExplainAnalyzeLookupResult.builder()
            .addLookUpStageIndexAnalyzeResult(
                DefaultExplainAnalyzeLookupResult.DefaultLookUpStageIndexAnalyzeResult.builder()
                    .withIndexValue(ExplainAnalyzeResult.IndexValueRepresentation.COLLSCAN)
                    .withLocalField("_id")
                    .withForeignField("parent")
                    .withStrategy(null)
                    .withForeignCollection("test_db.docs")
                    .withAsField("children")
                    .withIndexName(null)
                    .build())
            .addLookUpStageIndexAnalyzeResult(
                DefaultExplainAnalyzeLookupResult.DefaultLookUpStageIndexAnalyzeResult.builder()
                    .withIndexValue(ExplainAnalyzeResult.IndexValueRepresentation.COLLSCAN)
                    .withLocalField("children._id")
                    .withForeignField("parent")
                    .withStrategy(null)
                    .withForeignCollection("test_db.docs")
                    .withAsField("children.children")
                    .withIndexName(null)
                    .build())
            .build();

    return Stream.of(
        // Nested $lookup "children.children" via sub-pipeline with no index on parent
        Arguments.of(Arrays.asList(nestedChildrenLookup), expectedNested),
        // $match with _id equal 1 and nested $lookup "children.children" via sub-pipeline with no
        // index on parent
        Arguments.of(Arrays.asList(matchIdOne, nestedChildrenLookup), expectedNested),
        // $lookup "children" + $unwind + $lookup "children.children" with no index on parent
        Arguments.of(
            Arrays.asList(childrenLookup, unwindChildren, grandChildrenLookup),
            expectedUnwoundChained),
        // $match with _id in [1, 2] and $lookup "children" + $unwind + $lookup "children.children"
        // with no index on parent
        Arguments.of(
            Arrays.asList(matchIdOneAndTwo, childrenLookup, unwindChildren, grandChildrenLookup),
            expectedUnwoundChained));
  }

  @ParameterizedTest
  @MethodSource("provideShouldResolveCorrectIndexValueWhenIndexWasAdded")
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
    var version = getMongoVersion();
    Assumptions.assumeTrue(version.getMajor() == 6 && version.getPatch() <= 15);
    test(pipeline, explainAnalyzeLookupResult, ExplainVerbosity.QUERY_PLANNER);
  }

  @ParameterizedTest
  @MethodSource("provideShouldResolveCorrectIndexValueWhenIndexWasAdded")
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
  public void shouldResolveCorrectIndexValueWhenIndexWasAddedForMongoVersionWithoutSBE(
      List<Document> pipeline, ExplainAnalyzeLookupResult explainAnalyzeLookupResult)
      throws IOException {
    var version = getMongoVersion();
    Assumptions.assumeTrue(
        (version.getMajor() == 6 && version.getPatch() > 15) || version.getMajor() >= 7);
    test(pipeline, explainAnalyzeLookupResult, ExplainVerbosity.QUERY_PLANNER);
  }

  @ParameterizedTest
  @MethodSource("provideShouldResolveCorrectIndexValueWhenIndexWasNotAdded")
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
    var version = getMongoVersion();
    Assumptions.assumeTrue(version.getMajor() == 6 && version.getPatch() <= 15);
    test(pipeline, explainAnalyzeLookupResult, ExplainVerbosity.QUERY_PLANNER);
  }

  @ParameterizedTest
  @MethodSource("provideShouldResolveCorrectIndexValueWhenIndexWasNotAdded")
  @MongoSetup(
      indexes = {@SearchIndex(database = TEST_DATABASE, collection = TEST_COLLECTION)},
      mongoDocuments = {
        @MongoDocument(
            database = TEST_DATABASE,
            collection = TEST_COLLECTION,
            bsonFilePath = "data/lookup1.json")
      })
  public void shouldResolveCorrectIndexValueWhenIndexWasNotAddedForMongoVersionWithoutSBE(
      List<Document> pipeline, ExplainAnalyzeLookupResult explainAnalyzeLookupResult)
      throws IOException {
    var version = getMongoVersion();
    Assumptions.assumeTrue(
        (version.getMajor() == 6 && version.getPatch() > 15) || version.getMajor() >= 7);
    test(pipeline, explainAnalyzeLookupResult, ExplainVerbosity.QUERY_PLANNER);
  }

  @ParameterizedTest
  @MethodSource("provideShouldResolveCorrectIndexValueWithExecutionStatsWhenIndexWasAdded")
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
  public void shouldResolveCorrectIndexValueWithExecutionStatsWhenIndexWasAdded(
      List<Document> pipeline, ExplainAnalyzeLookupResult explainAnalyzeLookupResult)
      throws IOException {
    test(pipeline, explainAnalyzeLookupResult, ExplainVerbosity.EXECUTION_STATS);
  }

  @ParameterizedTest
  @MethodSource("provideShouldNotResolveIndexValueWithQueryPlannerWhenIndexWasAdded")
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
  public void shouldNotResolveIndexValueWithQueryPlannerWhenIndexWasAdded(
      List<Document> pipeline, ExplainAnalyzeLookupResult explainAnalyzeLookupResult)
      throws IOException {
    test(pipeline, explainAnalyzeLookupResult, ExplainVerbosity.QUERY_PLANNER);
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
          List<Document> pipeline, ExplainAnalyzeLookupResult explainAnalyzeLookupResult)
          throws IOException {
    // GIVEN
    Document explain = getCollection().aggregate(pipeline).explain(ExplainVerbosity.QUERY_PLANNER);
    ExplainAnalyzeResultFactory tested = new ExplainAnalyzeResultFactory();
    System.out.println(explain.toJson());

    // WHEN
    ExplainAnalyzeLookupResult initial = tested.resolveLookUpIndexes(explain);
    Assertions.assertFalse(initial.getLookUpStagesIndexAnalyzeResults().isEmpty());
    initial
        .getLookUpStagesIndexAnalyzeResults()
        .forEach(
            stage -> {
              Assertions.assertNull(stage.getIndexValue());
              Assertions.assertNull(stage.getIndexName());
            });

    ExplainAnalyzeLookupResult current =
        tested.tryEnrichLookUpIndexesByIndexDefinitions(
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
        explainAnalyzeLookupResult.getLookUpStagesIndexAnalyzeResults(),
        current.getLookUpStagesIndexAnalyzeResults());
  }

  @ParameterizedTest
  @MethodSource("provideShouldResolveCorrectIndexValueWithExecutionStatsWhenIndexWasNotAdded")
  @MongoSetup(
      indexes = {@SearchIndex(database = TEST_DATABASE, collection = TEST_COLLECTION)},
      mongoDocuments = {
        @MongoDocument(
            database = TEST_DATABASE,
            collection = TEST_COLLECTION,
            bsonFilePath = "data/lookup1.json")
      })
  public void shouldResolveCorrectIndexValueWithExecutionStatsWhenIndexWasNotAdded(
      List<Document> pipeline, ExplainAnalyzeLookupResult explainAnalyzeLookupResult)
      throws IOException {
    test(pipeline, explainAnalyzeLookupResult, ExplainVerbosity.EXECUTION_STATS);
  }

  private void test(
      List<Document> pipeline,
      ExplainAnalyzeLookupResult explainAnalyzeLookupResult,
      ExplainVerbosity verbosity) {
    // GIVEN
    Document explain = getCollection().aggregate(pipeline).explain(verbosity);
    ExplainAnalyzeResultFactory tested = new ExplainAnalyzeResultFactory();
    System.out.println(explain.toJson());

    // WHEN
    ExplainAnalyzeLookupResult current = tested.resolveLookUpIndexes(explain);

    // THEN
    Assertions.assertEquals(
        explainAnalyzeLookupResult.getLookUpStagesIndexAnalyzeResults(),
        current.getLookUpStagesIndexAnalyzeResults());
  }

  private MongoCollection getCollection() {
    return mongoClient.getDatabase(TEST_DATABASE).getCollection(TEST_COLLECTION);
  }
}
