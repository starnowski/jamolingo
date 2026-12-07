package com.github.starnowski.jamolingo.perf;

import static com.github.starnowski.jamolingo.perf.ExplainAnalyzeResult.IndexValueRepresentation.COLLSCAN;
import static com.github.starnowski.jamolingo.perf.ExplainAnalyzeResult.IndexValueRepresentation.FETCH_IXSCAN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.starnowski.jamolingo.perf.DefaultExplainAnalyzeLookupResult.DefaultLookUpStageIndexAnalyzeResult;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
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

  @Test
  void shouldReturnEmptyResultWhenEnrichingNullExplainDocument() {
    AtomicInteger supplierCalls = new AtomicInteger();

    ExplainAnalyzeLookupResult result =
        factory.tryEnrichLookUpIndexesByIndexDefinitions(
            null,
            (db, col, field) -> {
              supplierCalls.incrementAndGet();
              return Document.parse("{\"v\": 2, \"key\": {\"parent\": 1}, \"name\": \"parent_1\"}");
            });

    assertNotNull(result);
    assertTrue(result.getLookUpStagesIndexAnalyzeResults().isEmpty());
    assertEquals(0, supplierCalls.get());
  }

  @Test
  void shouldReturnUnenrichedClassicLookupWhenIndexDefinitionSupplierIsNull() {
    Document explain = classicQueryPlannerSingleLookupExplain();

    ExplainAnalyzeLookupResult result =
        factory.tryEnrichLookUpIndexesByIndexDefinitions(explain, null);

    assertEquals(
        List.of(
            DefaultLookUpStageIndexAnalyzeResult.builder()
                .withIndexValue(null)
                .withForeignCollection("test_db.docs")
                .withLocalField("_id")
                .withForeignField("parent")
                .withAsField("children")
                .withStrategy(null)
                .withIndexName(null)
                .build()),
        result.getLookUpStagesIndexAnalyzeResults());
  }

  @Test
  void shouldNotInvokeSupplierForAlreadyResolvedSbeAndClassicExecutionStatsStages() {
    Document sbeExplain =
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
                    "strategy": "HashJoin",
                    "inputStage": { "stage": "COLLSCAN", "planNodeId": 1 }
                  }
                }
              }
            }
            """);
    Document classicWithStatsExplain =
        Document.parse(
            """
            {
              "explainVersion": "1",
              "stages": [
                {
                  "$cursor": {
                    "queryPlanner": {
                      "namespace": "test_db.docs",
                      "winningPlan": { "stage": "COLLSCAN" }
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
                  "collectionScans": 4,
                  "indexesUsed": []
                }
              ]
            }
            """);
    AtomicInteger supplierCalls = new AtomicInteger();
    ExplainAnalyzeResultFactory.IndexDefinitionSupplier supplier =
        (db, col, field) -> {
          supplierCalls.incrementAndGet();
          return Document.parse("{\"v\": 2, \"key\": {\"parent\": 1}, \"name\": \"parent_index\"}");
        };

    ExplainAnalyzeLookupResult sbeResult =
        factory.tryEnrichLookUpIndexesByIndexDefinitions(sbeExplain, supplier);
    ExplainAnalyzeLookupResult classicResult =
        factory.tryEnrichLookUpIndexesByIndexDefinitions(classicWithStatsExplain, supplier);

    assertEquals(0, supplierCalls.get());
    assertEquals(COLLSCAN, sbeResult.getLookUpStagesIndexAnalyzeResults().get(0).getIndexValue());
    assertEquals(
        COLLSCAN, classicResult.getLookUpStagesIndexAnalyzeResults().get(0).getIndexValue());
    assertNull(classicResult.getLookUpStagesIndexAnalyzeResults().get(0).getIndexName());
  }

  @Test
  void shouldEnrichClassicLookupForAscendingDescendingCompoundLeadingAndHashedIndexes() {
    Document explain = classicQueryPlannerSingleLookupExplain();
    List<Document> validIndexDefs =
        List.of(
            Document.parse("{\"v\": 2, \"key\": {\"parent\": 1}, \"name\": \"parent_asc\"}"),
            Document.parse("{\"v\": 2, \"key\": {\"parent\": -1}, \"name\": \"parent_desc\"}"),
            Document.parse(
                "{\"v\": 2, \"key\": {\"parent\": 1, \"createdAt\": -1}, \"name\":"
                    + " \"parent_compound\"}"),
            Document.parse(
                "{\"v\": 2, \"key\": {\"parent\": \"hashed\"}, \"name\": \"parent_hashed\"}"));

    for (Document indexDef : validIndexDefs) {
      ExplainAnalyzeLookupResult result =
          factory.tryEnrichLookUpIndexesByIndexDefinitions(
              explain,
              (db, col, field) -> {
                assertEquals("test_db", db);
                assertEquals("docs", col);
                assertEquals("parent", field);
                return indexDef;
              });

      assertEquals(
          List.of(
              DefaultLookUpStageIndexAnalyzeResult.builder()
                  .withIndexValue(FETCH_IXSCAN)
                  .withForeignCollection("test_db.docs")
                  .withLocalField("_id")
                  .withForeignField("parent")
                  .withAsField("children")
                  .withStrategy(null)
                  .withIndexName(indexDef.getString("name"))
                  .build()),
          result.getLookUpStagesIndexAnalyzeResults());
    }
  }

  @Test
  void shouldNotEnrichClassicLookupWhenIndexDefinitionIsInvalidOrDoesNotMatchForeignField() {
    Document explain = classicQueryPlannerSingleLookupExplain();
    List<Document> invalidOrNonMatchingIndexDefs =
        List.of(
            Document.parse("{\"v\": 2, \"key\": {\"_id\": 1}, \"name\": \"_id_\"}"),
            Document.parse(
                "{\"v\": 2, \"key\": {\"other\": 1, \"parent\": 1}, \"name\": \"other_parent\"}"),
            Document.parse(
                "{\"v\": 2, \"key\": {\"parent\": \"text\"}, \"name\": \"parent_text\"}"),
            Document.parse(
                "{\"v\": 2, \"key\": {\"parent\": \"2dsphere\"}, \"name\": \"parent_geo\"}"),
            Document.parse(
                "{\"v\": 2, \"key\": {\"parent\": 1}, \"name\": \"parent_partial\","
                    + " \"partialFilterExpression\": {\"active\": true}}"));

    ExplainAnalyzeLookupResult nullDefResult =
        factory.tryEnrichLookUpIndexesByIndexDefinitions(explain, (db, col, field) -> null);
    assertNull(nullDefResult.getLookUpStagesIndexAnalyzeResults().get(0).getIndexValue());
    assertNull(nullDefResult.getLookUpStagesIndexAnalyzeResults().get(0).getIndexName());

    for (Document invalidDef : invalidOrNonMatchingIndexDefs) {
      ExplainAnalyzeLookupResult result =
          factory.tryEnrichLookUpIndexesByIndexDefinitions(explain, (db, col, field) -> invalidDef);

      assertNull(result.getLookUpStagesIndexAnalyzeResults().get(0).getIndexValue());
      assertNull(result.getLookUpStagesIndexAnalyzeResults().get(0).getIndexName());
    }
  }

  @Test
  void shouldEnrichNestedPipelineLookupOnlyWhenAllNestedLookupsHaveMatchingIndexes() {
    Document nestedExplain =
        Document.parse(
            """
            {
              "explainVersion": "1",
              "stages": [
                {
                  "$cursor": {
                    "queryPlanner": {
                      "namespace": "test_db.docs",
                      "winningPlan": { "stage": "COLLSCAN" }
                    }
                  }
                },
                {
                  "$lookup": {
                    "from": "docs",
                    "localField": "_id",
                    "foreignField": "parent",
                    "as": "children",
                    "pipeline": [
                      {
                        "$lookup": {
                          "from": "other_docs",
                          "localField": "_id",
                          "foreignField": "refId",
                          "as": "details"
                        }
                      }
                    ]
                  }
                }
              ],
              "command": { "aggregate": "docs", "$db": "test_db" }
            }
            """);

    ExplainAnalyzeLookupResult bothIndexedResult =
        factory.tryEnrichLookUpIndexesByIndexDefinitions(
            nestedExplain,
            (db, col, field) -> {
              if ("docs".equals(col) && "parent".equals(field)) {
                return Document.parse(
                    "{\"v\": 2, \"key\": {\"parent\": 1}, \"name\": \"parent_index\"}");
              }
              if ("other_docs".equals(col) && "refId".equals(field)) {
                return Document.parse(
                    "{\"v\": 2, \"key\": {\"refId\": 1}, \"name\": \"refId_index\"}");
              }
              return null;
            });

    assertEquals(
        List.of(
            DefaultLookUpStageIndexAnalyzeResult.builder()
                .withIndexValue(FETCH_IXSCAN)
                .withForeignCollection("test_db.docs")
                .withLocalField("_id")
                .withForeignField("parent")
                .withAsField("children")
                .withStrategy(null)
                .withIndexName("parent_index, refId_index")
                .build()),
        bothIndexedResult.getLookUpStagesIndexAnalyzeResults());

    ExplainAnalyzeLookupResult partiallyIndexedResult =
        factory.tryEnrichLookUpIndexesByIndexDefinitions(
            nestedExplain,
            (db, col, field) -> {
              if ("docs".equals(col) && "parent".equals(field)) {
                return Document.parse(
                    "{\"v\": 2, \"key\": {\"parent\": 1}, \"name\": \"parent_index\"}");
              }
              return null;
            });

    assertNull(partiallyIndexedResult.getLookUpStagesIndexAnalyzeResults().get(0).getIndexValue());
    assertNull(partiallyIndexedResult.getLookUpStagesIndexAnalyzeResults().get(0).getIndexName());
  }

  @Test
  void shouldNotEnrichCorrelatedPipelineLookupWithoutForeignField() {
    Document correlatedExplain =
        Document.parse(
            """
            {
              "explainVersion": "1",
              "stages": [
                {
                  "$cursor": {
                    "queryPlanner": {
                      "namespace": "test_db.docs",
                      "winningPlan": { "stage": "COLLSCAN" }
                    }
                  }
                },
                {
                  "$lookup": {
                    "from": "docs",
                    "let": { "id": "$_id" },
                    "pipeline": [],
                    "as": "children"
                  }
                }
              ],
              "command": { "aggregate": "docs", "$db": "test_db" }
            }
            """);
    AtomicInteger supplierCalls = new AtomicInteger();

    ExplainAnalyzeLookupResult result =
        factory.tryEnrichLookUpIndexesByIndexDefinitions(
            correlatedExplain,
            (db, col, field) -> {
              supplierCalls.incrementAndGet();
              return Document.parse("{\"v\": 2, \"key\": {\"parent\": 1}, \"name\": \"parent_1\"}");
            });

    assertEquals(0, supplierCalls.get());
    assertNull(result.getLookUpStagesIndexAnalyzeResults().get(0).getIndexValue());
    assertNull(result.getLookUpStagesIndexAnalyzeResults().get(0).getIndexName());
  }

  @Test
  void shouldEnrichOnlyIndexedStagesInChainedClassicLookups() {
    Document chainedExplain =
        Document.parse(
            """
            {
              "explainVersion": "1",
              "stages": [
                {
                  "$cursor": {
                    "queryPlanner": {
                      "namespace": "test_db.docs",
                      "winningPlan": { "stage": "COLLSCAN" }
                    }
                  }
                },
                {
                  "$lookup": {
                    "from": "docs",
                    "localField": "_id",
                    "foreignField": "parent",
                    "as": "children"
                  }
                },
                {
                  "$lookup": {
                    "from": "other_docs",
                    "localField": "children._id",
                    "foreignField": "unindexedField",
                    "as": "children.details"
                  }
                }
              ],
              "command": { "aggregate": "docs", "$db": "test_db" }
            }
            """);

    ExplainAnalyzeLookupResult result =
        factory.tryEnrichLookUpIndexesByIndexDefinitions(
            chainedExplain,
            (db, col, field) -> {
              if ("docs".equals(col) && "parent".equals(field)) {
                return Document.parse(
                    "{\"v\": 2, \"key\": {\"parent\": 1}, \"name\": \"parent_index\"}");
              }
              return null;
            });

    assertEquals(
        List.of(
            DefaultLookUpStageIndexAnalyzeResult.builder()
                .withIndexValue(FETCH_IXSCAN)
                .withForeignCollection("test_db.docs")
                .withLocalField("_id")
                .withForeignField("parent")
                .withAsField("children")
                .withStrategy(null)
                .withIndexName("parent_index")
                .build(),
            DefaultLookUpStageIndexAnalyzeResult.builder()
                .withIndexValue(null)
                .withForeignCollection("test_db.other_docs")
                .withLocalField("children._id")
                .withForeignField("unindexedField")
                .withAsField("children.details")
                .withStrategy(null)
                .withIndexName(null)
                .build()),
        result.getLookUpStagesIndexAnalyzeResults());
  }

  private Document classicQueryPlannerSingleLookupExplain() {
    return Document.parse(
        """
        {
          "explainVersion": "1",
          "stages": [
            {
              "$cursor": {
                "queryPlanner": {
                  "namespace": "test_db.docs",
                  "winningPlan": { "stage": "COLLSCAN" }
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
  }
}
