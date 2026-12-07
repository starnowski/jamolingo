package com.github.starnowski.jamolingo.perf;

import static com.github.starnowski.jamolingo.perf.ExplainAnalyzeResult.IndexValueRepresentation.COLLSCAN;
import static com.github.starnowski.jamolingo.perf.ExplainAnalyzeResult.IndexValueRepresentation.FETCH_IXSCAN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.starnowski.jamolingo.perf.DefaultExplainAnalyzeGraphLookupResult.DefaultGraphLookUpStageIndexAnalyzeResult;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.bson.Document;
import org.junit.jupiter.api.Test;

class ExplainAnalyzeResultFactoryGraphLookUpStageUnitTest {

  private final ExplainAnalyzeResultFactory factory = new ExplainAnalyzeResultFactory();

  @Test
  void shouldReturnEmptyResultForNullExplainDocument() {
    AtomicInteger supplierCalls = new AtomicInteger();

    ExplainAnalyzeGraphLookupResult resolved = factory.resolveGraphLookUpIndexes(null);
    ExplainAnalyzeGraphLookupResult enriched =
        factory.tryEnrichGraphLookUpIndexesByIndexDefinitions(
            null,
            (db, col, field) -> {
              supplierCalls.incrementAndGet();
              return Document.parse("{\"v\": 2, \"key\": {\"parent\": 1}, \"name\": \"parent_1\"}");
            });

    assertNotNull(resolved);
    assertTrue(resolved.getGraphLookUpStagesIndexAnalyzeResults().isEmpty());
    assertNotNull(enriched);
    assertTrue(enriched.getGraphLookUpStagesIndexAnalyzeResults().isEmpty());
    assertEquals(0, supplierCalls.get());
  }

  @Test
  void shouldReturnEmptyResultForNonGraphLookupExplainDocuments() {
    Document emptyExplain = new Document();
    Document collscanExplain =
        Document.parse(
            """
            {
              "explainVersion": "1",
              "queryPlanner": {
                "namespace": "test_db.docs",
                "winningPlan": { "stage": "COLLSCAN" }
              }
            }
            """);
    Document lookupOnlyExplain =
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
                }
              ],
              "command": { "aggregate": "docs", "$db": "test_db" }
            }
            """);

    assertTrue(
        factory
            .resolveGraphLookUpIndexes(emptyExplain)
            .getGraphLookUpStagesIndexAnalyzeResults()
            .isEmpty());
    assertTrue(
        factory
            .resolveGraphLookUpIndexes(collscanExplain)
            .getGraphLookUpStagesIndexAnalyzeResults()
            .isEmpty());
    assertTrue(
        factory
            .resolveGraphLookUpIndexes(lookupOnlyExplain)
            .getGraphLookUpStagesIndexAnalyzeResults()
            .isEmpty());
  }

  @Test
  void shouldReturnUnenrichedMetadataWhenIndexDefinitionSupplierIsNull() {
    Document explain = singleGraphLookupExplain();

    ExplainAnalyzeGraphLookupResult result =
        factory.tryEnrichGraphLookUpIndexesByIndexDefinitions(explain, null);

    assertEquals(
        List.of(
            DefaultGraphLookUpStageIndexAnalyzeResult.builder()
                .withIndexValue(null)
                .withForeignCollection("test_db.docs")
                .withStartWith("$_id")
                .withConnectFromField("_id")
                .withConnectToField("parent")
                .withAsField("children")
                .withMaxDepth(4)
                .withDepthField("depth")
                .withIndexName(null)
                .build()),
        result.getGraphLookUpStagesIndexAnalyzeResults());
  }

  @Test
  void shouldResolveRuntimeStatsWhenPresentAndNotInvokeSupplier() {
    Document indexedExplain =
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
                  "$graphLookup": {
                    "from": "docs",
                    "startWith": "$_id",
                    "connectFromField": "_id",
                    "connectToField": "parent",
                    "as": "children"
                  },
                  "collectionScans": 0,
                  "indexesUsed": ["parent_1"]
                }
              ],
              "command": { "aggregate": "docs", "$db": "test_db" }
            }
            """);
    Document collscanExplain =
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
                  "$graphLookup": {
                    "from": "docs",
                    "startWith": "$_id",
                    "connectFromField": "_id",
                    "connectToField": "parent",
                    "as": "children"
                  },
                  "collectionScans": 3,
                  "indexesUsed": ["parent_1"]
                }
              ],
              "command": { "aggregate": "docs", "$db": "test_db" }
            }
            """);
    AtomicInteger supplierCalls = new AtomicInteger();
    ExplainAnalyzeResultFactory.IndexDefinitionSupplier supplier =
        (db, col, field) -> {
          supplierCalls.incrementAndGet();
          return Document.parse("{\"v\": 2, \"key\": {\"parent\": 1}, \"name\": \"parent_index\"}");
        };

    ExplainAnalyzeGraphLookupResult indexedResult =
        factory.tryEnrichGraphLookUpIndexesByIndexDefinitions(indexedExplain, supplier);
    ExplainAnalyzeGraphLookupResult collscanResult =
        factory.tryEnrichGraphLookUpIndexesByIndexDefinitions(collscanExplain, supplier);

    assertEquals(0, supplierCalls.get());
    assertEquals(
        FETCH_IXSCAN,
        indexedResult.getGraphLookUpStagesIndexAnalyzeResults().get(0).getIndexValue());
    assertEquals(
        "parent_1", indexedResult.getGraphLookUpStagesIndexAnalyzeResults().get(0).getIndexName());
    assertEquals(
        COLLSCAN, collscanResult.getGraphLookUpStagesIndexAnalyzeResults().get(0).getIndexValue());
    assertEquals(
        "parent_1", collscanResult.getGraphLookUpStagesIndexAnalyzeResults().get(0).getIndexName());
  }

  @Test
  void shouldEnrichGraphLookupForAscendingDescendingCompoundLeadingAndHashedIndexes() {
    Document explain = singleGraphLookupExplain();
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
      ExplainAnalyzeGraphLookupResult result =
          factory.tryEnrichGraphLookUpIndexesByIndexDefinitions(
              explain,
              (db, col, field) -> {
                assertEquals("test_db", db);
                assertEquals("docs", col);
                assertEquals("parent", field);
                return indexDef;
              });

      assertEquals(
          List.of(
              DefaultGraphLookUpStageIndexAnalyzeResult.builder()
                  .withIndexValue(FETCH_IXSCAN)
                  .withForeignCollection("test_db.docs")
                  .withStartWith("$_id")
                  .withConnectFromField("_id")
                  .withConnectToField("parent")
                  .withAsField("children")
                  .withMaxDepth(4)
                  .withDepthField("depth")
                  .withIndexName(indexDef.getString("name"))
                  .build()),
          result.getGraphLookUpStagesIndexAnalyzeResults());
    }
  }

  @Test
  void shouldNotEnrichGraphLookupWhenIndexDefinitionIsInvalidOrDoesNotMatchConnectToField() {
    Document explain = singleGraphLookupExplain();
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

    ExplainAnalyzeGraphLookupResult nullDefResult =
        factory.tryEnrichGraphLookUpIndexesByIndexDefinitions(explain, (db, col, field) -> null);
    assertNull(nullDefResult.getGraphLookUpStagesIndexAnalyzeResults().get(0).getIndexValue());
    assertNull(nullDefResult.getGraphLookUpStagesIndexAnalyzeResults().get(0).getIndexName());

    for (Document invalidDef : invalidOrNonMatchingIndexDefs) {
      ExplainAnalyzeGraphLookupResult result =
          factory.tryEnrichGraphLookUpIndexesByIndexDefinitions(
              explain, (db, col, field) -> invalidDef);

      assertNull(result.getGraphLookUpStagesIndexAnalyzeResults().get(0).getIndexValue());
      assertNull(result.getGraphLookUpStagesIndexAnalyzeResults().get(0).getIndexName());
    }
  }

  @Test
  void shouldDiscoverNestedGraphLookupInsideLookupPipelineWithoutInheritingOuterLookupStats() {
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
                    "localField": "parent",
                    "foreignField": "_id",
                    "as": "parentDoc",
                    "pipeline": [
                      {
                        "$lookup": {
                          "from": "docs",
                          "localField": "_id",
                          "foreignField": "parent",
                          "as": "siblings",
                          "pipeline": [
                            {
                              "$graphLookup": {
                                "from": "docs",
                                "startWith": "$_id",
                                "connectFromField": "_id",
                                "connectToField": "parent",
                                "maxDepth": 3,
                                "depthField": "level",
                                "as": "descendants"
                              }
                            }
                          ]
                        }
                      }
                    ]
                  },
                  "collectionScans": 0,
                  "indexesUsed": ["_id_"]
                }
              ],
              "command": { "aggregate": "docs", "$db": "test_db" }
            }
            """);

    ExplainAnalyzeGraphLookupResult unenriched = factory.resolveGraphLookUpIndexes(nestedExplain);
    assertEquals(
        List.of(
            DefaultGraphLookUpStageIndexAnalyzeResult.builder()
                .withIndexValue(null)
                .withForeignCollection("test_db.docs")
                .withStartWith("$_id")
                .withConnectFromField("_id")
                .withConnectToField("parent")
                .withAsField("descendants")
                .withMaxDepth(3)
                .withDepthField("level")
                .withIndexName(null)
                .build()),
        unenriched.getGraphLookUpStagesIndexAnalyzeResults());

    ExplainAnalyzeGraphLookupResult enriched =
        factory.tryEnrichGraphLookUpIndexesByIndexDefinitions(
            nestedExplain,
            (db, col, field) -> {
              if ("test_db".equals(db) && "docs".equals(col) && "parent".equals(field)) {
                return Document.parse(
                    "{\"v\": 2, \"key\": {\"parent\": 1}, \"name\": \"parent_index\"}");
              }
              return null;
            });

    assertEquals(
        List.of(
            DefaultGraphLookUpStageIndexAnalyzeResult.builder()
                .withIndexValue(FETCH_IXSCAN)
                .withForeignCollection("test_db.docs")
                .withStartWith("$_id")
                .withConnectFromField("_id")
                .withConnectToField("parent")
                .withAsField("descendants")
                .withMaxDepth(3)
                .withDepthField("level")
                .withIndexName("parent_index")
                .build()),
        enriched.getGraphLookUpStagesIndexAnalyzeResults());
  }

  @Test
  void shouldEnrichOnlyIndexedStagesInChainedGraphLookupsAndHandleDocumentStartWith() {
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
                  "$graphLookup": {
                    "from": "docs",
                    "startWith": { "$ifNull": ["$parent", "$_id"] },
                    "connectFromField": "_id",
                    "connectToField": "parent",
                    "as": "children"
                  }
                },
                {
                  "$graphLookup": {
                    "from": "other_docs",
                    "startWith": "$ref",
                    "connectFromField": "ref",
                    "connectToField": "unindexedField",
                    "as": "related"
                  }
                }
              ],
              "command": { "aggregate": "docs", "$db": "test_db" }
            }
            """);

    ExplainAnalyzeGraphLookupResult result =
        factory.tryEnrichGraphLookUpIndexesByIndexDefinitions(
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
            DefaultGraphLookUpStageIndexAnalyzeResult.builder()
                .withIndexValue(FETCH_IXSCAN)
                .withForeignCollection("test_db.docs")
                .withStartWith(
                    Document.parse("{\"$ifNull\": [\"$parent\", \"$_id\"]}").toJson())
                .withConnectFromField("_id")
                .withConnectToField("parent")
                .withAsField("children")
                .withMaxDepth(null)
                .withDepthField(null)
                .withIndexName("parent_index")
                .build(),
            DefaultGraphLookUpStageIndexAnalyzeResult.builder()
                .withIndexValue(null)
                .withForeignCollection("test_db.other_docs")
                .withStartWith("$ref")
                .withConnectFromField("ref")
                .withConnectToField("unindexedField")
                .withAsField("related")
                .withMaxDepth(null)
                .withDepthField(null)
                .withIndexName(null)
                .build()),
        result.getGraphLookUpStagesIndexAnalyzeResults());
  }

  private Document singleGraphLookupExplain() {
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
              "$graphLookup": {
                "from": "docs",
                "startWith": "$_id",
                "connectFromField": "_id",
                "connectToField": "parent",
                "maxDepth": 4,
                "depthField": "depth",
                "as": "children"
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
