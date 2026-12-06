package com.github.starnowski.jamolingo.perf;

import static com.github.starnowski.jamolingo.perf.ExplainAnalyzeResult.IndexValueRepresentation.COLLSCAN;
import static com.github.starnowski.jamolingo.perf.ExplainAnalyzeResult.IndexValueRepresentation.FETCH_IXSCAN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.starnowski.jamolingo.perf.DefaultExplainAnalyzeLookupResult.DefaultLookUpStageIndexAnalyzeResult;
import java.util.List;
import org.bson.Document;
import org.junit.jupiter.api.Test;

class ExplainAnalyzeResultFactoryLookUpStageUnitTest {

  private final ExplainAnalyzeResultFactory factory = new ExplainAnalyzeResultFactory();

  @Test
  void shouldReturnEmptyResultForNullExplainDocument() {
    ExplainAnalyzeLookupResult result = factory.resolveLookUpIndexes(null);

    assertNotNull(result);
    assertTrue(result.getLookUpStagesIndexAnalyzeResults().isEmpty());
  }

  @Test
  void shouldReturnEmptyResultForNonLookupExplainDocuments() {
    Document emptyExplain = new Document();
    Document collscanExplain =
        Document.parse(
            """
            {
              "explainVersion": "1",
              "queryPlanner": {
                "namespace": "test_db.docs",
                "winningPlan": {
                  "stage": "COLLSCAN",
                  "direction": "forward"
                }
              }
            }
            """);
    Document ixscanExplain =
        Document.parse(
            """
            {
              "explainVersion": "1",
              "queryPlanner": {
                "namespace": "test_db.docs",
                "winningPlan": {
                  "stage": "FETCH",
                  "inputStage": {
                    "stage": "IXSCAN",
                    "indexName": "_id_"
                  }
                }
              }
            }
            """);

    assertTrue(
        factory.resolveLookUpIndexes(emptyExplain).getLookUpStagesIndexAnalyzeResults().isEmpty());
    assertTrue(
        factory
            .resolveLookUpIndexes(collscanExplain)
            .getLookUpStagesIndexAnalyzeResults()
            .isEmpty());
    assertTrue(
        factory.resolveLookUpIndexes(ixscanExplain).getLookUpStagesIndexAnalyzeResults().isEmpty());
  }

  @Test
  void shouldResolveNestedLoopJoinStrategyAsCollscanWithNullIndexName() {
    Document explain =
        Document.parse(
            """
            {
              "explainVersion": "2",
              "queryPlanner": {
                "namespace": "test_db.docs",
                "winningPlan": {
                  "queryPlan": {
                    "stage": "EQ_LOOKUP",
                    "planNodeId": 2,
                    "foreignCollection": "test_db.docs",
                    "localField": "_id",
                    "foreignField": "parent",
                    "asField": "children",
                    "strategy": "NestedLoopJoin",
                    "inputStage": {
                      "stage": "COLLSCAN",
                      "planNodeId": 1
                    }
                  }
                }
              }
            }
            """);

    ExplainAnalyzeLookupResult result = factory.resolveLookUpIndexes(explain);

    assertEquals(
        List.of(
            DefaultLookUpStageIndexAnalyzeResult.builder()
                .withIndexValue(COLLSCAN)
                .withForeignCollection("test_db.docs")
                .withLocalField("_id")
                .withForeignField("parent")
                .withAsField("children")
                .withStrategy("NestedLoopJoin")
                .withIndexName(null)
                .build()),
        result.getLookUpStagesIndexAnalyzeResults());
  }

  @Test
  void shouldResolveDynamicIndexedLoopJoinStrategyAsFetchIxscan() {
    Document explain =
        Document.parse(
            """
            {
              "explainVersion": "2",
              "queryPlanner": {
                "namespace": "test_db.docs",
                "winningPlan": {
                  "queryPlan": {
                    "stage": "EQ_LOOKUP",
                    "planNodeId": 2,
                    "foreignCollection": "test_db.docs",
                    "localField": "_id",
                    "foreignField": "parent",
                    "asField": "children",
                    "strategy": "DynamicIndexedLoopJoin",
                    "indexName": "parent_1",
                    "inputStage": {
                      "stage": "COLLSCAN",
                      "planNodeId": 1
                    }
                  }
                }
              }
            }
            """);

    ExplainAnalyzeLookupResult result = factory.resolveLookUpIndexes(explain);

    assertEquals(
        List.of(
            DefaultLookUpStageIndexAnalyzeResult.builder()
                .withIndexValue(FETCH_IXSCAN)
                .withForeignCollection("test_db.docs")
                .withLocalField("_id")
                .withForeignField("parent")
                .withAsField("children")
                .withStrategy("DynamicIndexedLoopJoin")
                .withIndexName("parent_1")
                .build()),
        result.getLookUpStagesIndexAnalyzeResults());
  }

  @Test
  void shouldResolveClassicLookupMetadataWithNullIndexValueWhenExecutionStatsAbsent() {
    Document explain =
        Document.parse(
            """
            {
              "explainVersion": "1",
              "stages": [
                {
                  "$cursor": {
                    "queryPlanner": {
                      "namespace": "test_db.docs",
                      "winningPlan": {
                        "stage": "COLLSCAN"
                      }
                    }
                  }
                },
                {
                  "$lookup": {
                    "from": "docs",
                    "localField": "_id",
                    "foreignField": "parent",
                    "as": "children",
                    "pipeline": []
                  }
                }
              ],
              "command": {
                "aggregate": "docs",
                "$db": "test_db"
              }
            }
            """);

    ExplainAnalyzeLookupResult result = factory.resolveLookUpIndexes(explain);

    assertEquals(1, result.getLookUpStagesIndexAnalyzeResults().size());
    ExplainAnalyzeLookupResult.LookUpStageIndexAnalyzeResult stage =
        result.getLookUpStagesIndexAnalyzeResults().get(0);
    assertNull(stage.getIndexValue());
    assertNull(stage.getStrategy());
    assertNull(stage.getIndexName());
    assertEquals("test_db.docs", stage.getForeignCollection());
    assertEquals("_id", stage.getLocalField());
    assertEquals("parent", stage.getForeignField());
    assertEquals("children", stage.getAsField());
  }

  @Test
  void shouldResolveClassicLookupAsCollscanWhenCollectionScansPositiveDespiteIndexesUsed() {
    Document explain =
        Document.parse(
            """
            {
              "explainVersion": "1",
              "stages": [
                {
                  "$cursor": {
                    "queryPlanner": {
                      "namespace": "test_db.docs",
                      "winningPlan": {
                        "stage": "COLLSCAN"
                      }
                    }
                  }
                },
                {
                  "$lookup": {
                    "from": "docs",
                    "localField": "_id",
                    "foreignField": "parent",
                    "as": "children"
                  },
                  "collectionScans": 3,
                  "indexesUsed": ["parent_1"]
                }
              ]
            }
            """);

    ExplainAnalyzeLookupResult result = factory.resolveLookUpIndexes(explain);

    assertEquals(
        List.of(
            DefaultLookUpStageIndexAnalyzeResult.builder()
                .withIndexValue(COLLSCAN)
                .withForeignCollection("test_db.docs")
                .withLocalField("_id")
                .withForeignField("parent")
                .withAsField("children")
                .withStrategy(null)
                .withIndexName("parent_1")
                .build()),
        result.getLookUpStagesIndexAnalyzeResults());
  }

  @Test
  void shouldResolveHybridSbeCursorAndClassicStagesInExecutionOrder() {
    Document explain =
        Document.parse(
            """
            {
              "explainVersion": "2",
              "stages": [
                {
                  "$cursor": {
                    "queryPlanner": {
                      "namespace": "test_db.docs",
                      "winningPlan": {
                        "queryPlan": {
                          "stage": "EQ_LOOKUP",
                          "planNodeId": 2,
                          "foreignCollection": "test_db.docs",
                          "localField": "_id",
                          "foreignField": "parent",
                          "asField": "children",
                          "strategy": "IndexedLoopJoin",
                          "indexName": "parent_1",
                          "inputStage": {
                            "stage": "COLLSCAN",
                            "planNodeId": 1
                          }
                        }
                      }
                    }
                  }
                },
                {
                  "$lookup": {
                    "from": "other_docs",
                    "localField": "children._id",
                    "foreignField": "refId",
                    "as": "children.details"
                  },
                  "collectionScans": 2,
                  "indexesUsed": []
                }
              ],
              "command": {
                "aggregate": "docs",
                "$db": "test_db"
              }
            }
            """);

    ExplainAnalyzeLookupResult result = factory.resolveLookUpIndexes(explain);

    assertEquals(
        List.of(
            DefaultLookUpStageIndexAnalyzeResult.builder()
                .withIndexValue(FETCH_IXSCAN)
                .withForeignCollection("test_db.docs")
                .withLocalField("_id")
                .withForeignField("parent")
                .withAsField("children")
                .withStrategy("IndexedLoopJoin")
                .withIndexName("parent_1")
                .build(),
            DefaultLookUpStageIndexAnalyzeResult.builder()
                .withIndexValue(COLLSCAN)
                .withForeignCollection("test_db.other_docs")
                .withLocalField("children._id")
                .withForeignField("refId")
                .withAsField("children.details")
                .withStrategy(null)
                .withIndexName(null)
                .build()),
        result.getLookUpStagesIndexAnalyzeResults());
  }
}
