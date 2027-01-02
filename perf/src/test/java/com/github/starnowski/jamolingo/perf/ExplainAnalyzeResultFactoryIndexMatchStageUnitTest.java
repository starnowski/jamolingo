package com.github.starnowski.jamolingo.perf;

import static com.github.starnowski.jamolingo.perf.ExplainAnalyzeResult.IndexValueRepresentation.FETCH_IXSCAN;
import static com.github.starnowski.jamolingo.perf.ExplainAnalyzeResult.IndexValueRepresentation.IXSCAN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class ExplainAnalyzeResultFactoryIndexMatchStageUnitTest {

  private final ExplainAnalyzeResultFactory factory = new ExplainAnalyzeResultFactory();

  static Stream<Arguments> lowerBoundInfinityCases() {
    return Stream.of(
        Arguments.of("[-inf.0, 10)", "$lt", 10),
        Arguments.of("[-inf.0, 10]", "$lte", 10),
        Arguments.of("(-inf.0, 10)", "$lt", 10),
        Arguments.of("[-inf, 10)", "$lt", 10),
        Arguments.of("[-inf, 10]", "$lte", 10),
        Arguments.of("(-inf, 10)", "$lt", 10),
        Arguments.of("[-Infinity, 10)", "$lt", 10));
  }

  @ParameterizedTest
  @MethodSource("lowerBoundInfinityCases")
  void shouldResolveLowerBoundInfinityIndexBoundsAcrossMongoVersions(
      String bound, String expectedOperator, int expectedValue) {
    Document explain = buildSimpleFetchIxscanExplain("nestedObject.numbers", bound, true);

    ExplainAnalyzeResult result = factory.build(explain);

    assertNotNull(result);
    assertEquals(FETCH_IXSCAN, result.getIndexValue());
    assertNull(result.getResolutionIndexMatchStagesException());
    List<Bson> expectedStages =
        List.of(
            new Document(
                "$match",
                new Document(
                    "$and",
                    List.of(
                        new Document(
                            "nestedObject.numbers",
                            new Document(expectedOperator, expectedValue))))));
    assertEquals(expectedStages, result.getIndexMatchStages());
  }

  static Stream<Arguments> upperBoundInfinityCases() {
    return Stream.of(
        Arguments.of("(20, inf.0]", "$gt", 20),
        Arguments.of("[20, inf.0]", "$gte", 20),
        Arguments.of("[20, inf.0)", "$gte", 20),
        Arguments.of("(20, inf]", "$gt", 20),
        Arguments.of("[20, inf]", "$gte", 20),
        Arguments.of("[20, +inf]", "$gte", 20),
        Arguments.of("[20, Infinity]", "$gte", 20));
  }

  @ParameterizedTest
  @MethodSource("upperBoundInfinityCases")
  void shouldResolveUpperBoundInfinityIndexBoundsAcrossMongoVersions(
      String bound, String expectedOperator, int expectedValue) {
    Document explain = buildSimpleFetchIxscanExplain("nestedObject.numbers", bound, true);

    ExplainAnalyzeResult result = factory.build(explain);

    assertNotNull(result);
    assertEquals(FETCH_IXSCAN, result.getIndexValue());
    assertNull(result.getResolutionIndexMatchStagesException());
    List<Bson> expectedStages =
        List.of(
            new Document(
                "$match",
                new Document(
                    "$and",
                    List.of(
                        new Document(
                            "nestedObject.numbers",
                            new Document(expectedOperator, expectedValue))))));
    assertEquals(expectedStages, result.getIndexMatchStages());
  }

  static Stream<String> fullRangeInfinityCases() {
    return Stream.of("[-inf, inf]", "[-inf.0, inf.0]", "[-Infinity, Infinity]");
  }

  @ParameterizedTest
  @MethodSource("fullRangeInfinityCases")
  void shouldReturnEmptyMatchStagesForFullRangeInfinityBounds(String bound) {
    Document explain = buildSimpleFetchIxscanExplain("nestedObject.numbers", bound, false);

    ExplainAnalyzeResult result = factory.build(explain);

    assertNotNull(result);
    assertEquals(FETCH_IXSCAN, result.getIndexValue());
    assertNull(result.getResolutionIndexMatchStagesException());
    assertTrue(result.getIndexMatchStages().isEmpty());
  }

  @Test
  void shouldParseQuotedInfinityStringsAsLiteralStringBounds() {
    Document exactNegInf =
        buildSimpleFetchIxscanExplain("plainString", "[\"-inf\", \"-inf\"]", false);
    Document exactPosInf =
        buildSimpleFetchIxscanExplain("plainString", "[\"inf\", \"inf\"]", false);
    Document rangeToInf = buildSimpleFetchIxscanExplain("plainString", "[\"a\", \"inf\"]", false);

    ExplainAnalyzeResult negInfResult = factory.build(exactNegInf);
    ExplainAnalyzeResult posInfResult = factory.build(exactPosInf);
    ExplainAnalyzeResult rangeResult = factory.build(rangeToInf);

    assertEquals(
        List.of(
            new Document(
                "$match",
                new Document(
                    "$and",
                    List.of(new Document("plainString", new Document("$in", List.of("-inf"))))))),
        negInfResult.getIndexMatchStages());
    assertEquals(
        List.of(
            new Document(
                "$match",
                new Document(
                    "$and",
                    List.of(new Document("plainString", new Document("$in", List.of("inf"))))))),
        posInfResult.getIndexMatchStages());
    assertEquals(
        List.of(
            new Document(
                "$match",
                new Document(
                    "$and",
                    List.of(
                        new Document(
                            "plainString", new Document("$gte", "a").append("$lte", "inf")))))),
        rangeResult.getIndexMatchStages());
  }

  @Test
  void shouldNormalizeNssBetweenSubplanAndRegularFetchIxscanWithoutMutatingInput() {
    Document subplanExplain =
        Document.parse(
            """
            {
              "explainVersion": "1",
              "queryPlanner": {
                "namespace": "test_db.docs",
                "winningPlan": {
                  "stage": "SUBPLAN",
                  "inputStage": {
                    "stage": "FETCH",
                    "inputStage": {
                      "stage": "IXSCAN",
                      "keyPattern": { "tags": 1 },
                      "indexName": "tags_1",
                      "isMultiKey": true,
                      "multiKeyPaths": { "tags": ["tags"] },
                      "isUnique": false,
                      "isSparse": false,
                      "isPartial": false,
                      "indexVersion": 2,
                      "direction": "forward",
                      "indexBounds": { "tags": ["[\\"a\\", \\"a\\"]"] }
                    }
                  }
                }
              }
            }
            """);
    Document regularExplainWithNss =
        Document.parse(
            """
            {
              "explainVersion": "1",
              "queryPlanner": {
                "namespace": "test_db.docs",
                "winningPlan": {
                  "stage": "FETCH",
                  "nss": "test_db.docs",
                  "inputStage": {
                    "stage": "IXSCAN",
                    "nss": "test_db.docs",
                    "keyPattern": { "tags": 1 },
                    "indexName": "tags_1",
                    "isMultiKey": true,
                    "multiKeyPaths": { "tags": ["tags"] },
                    "isUnique": false,
                    "isSparse": false,
                    "isPartial": false,
                    "indexVersion": 2,
                    "direction": "forward",
                    "indexBounds": { "tags": ["[\\"a\\", \\"a\\"]"] }
                  }
                }
              }
            }
            """);

    ExplainAnalyzeResult subplanResult = factory.build(subplanExplain);
    ExplainAnalyzeResult regularResult = factory.build(regularExplainWithNss);

    assertEquals(FETCH_IXSCAN, subplanResult.getIndexValue());
    assertEquals(FETCH_IXSCAN, regularResult.getIndexValue());
    assertEquals(subplanResult.getRawIndexDocuments(), regularResult.getRawIndexDocuments());
    assertEquals(1, regularResult.getRawIndexDocuments().size());
    Document rawIxscan = (Document) regularResult.getRawIndexDocuments().iterator().next();
    assertFalse(rawIxscan.containsKey("nss"));

    // Verify caller's input explain document was not mutated
    Document originalIxscan =
        regularExplainWithNss
            .get("queryPlanner", Document.class)
            .get("winningPlan", Document.class)
            .get("inputStage", Document.class);
    assertEquals("test_db.docs", originalIxscan.getString("nss"));
  }

  @Test
  void shouldNormalizeNssForOrSubplanVersusRegularOrFetchPlan() {
    Document subplanOrExplain =
        Document.parse(
            """
            {
              "explainVersion": "1",
              "queryPlanner": {
                "namespace": "test_db.docs",
                "winningPlan": {
                  "stage": "SUBPLAN",
                  "inputStage": {
                    "stage": "OR",
                    "inputStages": [
                      {
                        "stage": "FETCH",
                        "filter": { "pos1": { "$geoWithin": { "$center": [[10.0, 10.0], 1.0] } } },
                        "inputStage": {
                          "stage": "IXSCAN",
                          "keyPattern": { "pos1": "2d" },
                          "indexName": "pos1_2d",
                          "isMultiKey": false,
                          "indexVersion": 2,
                          "direction": "forward",
                          "indexBounds": { "pos1": ["[0, 1]"] }
                        }
                      },
                      {
                        "stage": "FETCH",
                        "filter": { "pos2": { "$geoWithin": { "$center": [[60.0, 60.0], 1.0] } } },
                        "inputStage": {
                          "stage": "IXSCAN",
                          "keyPattern": { "pos2": "2d" },
                          "indexName": "pos2_2d",
                          "isMultiKey": false,
                          "indexVersion": 2,
                          "direction": "forward",
                          "indexBounds": { "pos2": ["[2, 3]"] }
                        }
                      }
                    ]
                  }
                }
              }
            }
            """);
    Document regularOrExplainWithNss =
        Document.parse(
            """
            {
              "explainVersion": "1",
              "queryPlanner": {
                "namespace": "test_db.docs",
                "winningPlan": {
                  "stage": "FETCH",
                  "nss": "test_db.docs",
                  "inputStage": {
                    "stage": "OR",
                    "inputStages": [
                      {
                        "stage": "FETCH",
                        "nss": "test_db.docs",
                        "filter": { "pos1": { "$geoWithin": { "$center": [[10.0, 10.0], 1.0] } } },
                        "inputStage": {
                          "stage": "IXSCAN",
                          "nss": "test_db.docs",
                          "keyPattern": { "pos1": "2d" },
                          "indexName": "pos1_2d",
                          "isMultiKey": false,
                          "indexVersion": 2,
                          "direction": "forward",
                          "indexBounds": { "pos1": ["[0, 1]"] }
                        }
                      },
                      {
                        "stage": "FETCH",
                        "nss": "test_db.docs",
                        "filter": { "pos2": { "$geoWithin": { "$center": [[60.0, 60.0], 1.0] } } },
                        "inputStage": {
                          "stage": "IXSCAN",
                          "nss": "test_db.docs",
                          "keyPattern": { "pos2": "2d" },
                          "indexName": "pos2_2d",
                          "isMultiKey": false,
                          "indexVersion": 2,
                          "direction": "forward",
                          "indexBounds": { "pos2": ["[2, 3]"] }
                        }
                      }
                    ]
                  }
                }
              }
            }
            """);

    ExplainAnalyzeResult subplanResult = factory.build(subplanOrExplain);
    ExplainAnalyzeResult regularResult = factory.build(regularOrExplainWithNss);

    assertEquals(FETCH_IXSCAN, subplanResult.getIndexValue());
    assertEquals(FETCH_IXSCAN, regularResult.getIndexValue());
    assertEquals(2, subplanResult.getRawIndexDocuments().size());
    assertEquals(subplanResult.getRawIndexDocuments(), regularResult.getRawIndexDocuments());
    for (Bson rawDoc : regularResult.getRawIndexDocuments()) {
      assertFalse(((Document) rawDoc).containsKey("nss"));
    }
  }

  @Test
  void shouldNormalizeNssForCoveredProjectionIxscanPlan() {
    Document coveredExplainWithNss =
        Document.parse(
            """
            {
              "explainVersion": "1",
              "queryPlanner": {
                "namespace": "test_db.docs",
                "winningPlan": {
                  "stage": "PROJECTION_COVERED",
                  "transformBy": { "_id": 0, "plainString": 1 },
                  "inputStage": {
                    "stage": "IXSCAN",
                    "nss": "test_db.docs",
                    "keyPattern": { "plainString": 1 },
                    "indexName": "plainString_1",
                    "isMultiKey": false,
                    "indexVersion": 2,
                    "direction": "forward",
                    "indexBounds": { "plainString": ["[\\"abc\\", \\"abc\\"]"] }
                  }
                }
              }
            }
            """);
    Document coveredExplainMongo6 =
        Document.parse(
            """
            {
              "explainVersion": "1",
              "queryPlanner": {
                "namespace": "test_db.docs",
                "winningPlan": {
                  "stage": "PROJECTION_COVERED",
                  "transformBy": { "_id": 0, "plainString": 1 },
                  "inputStage": {
                    "stage": "IXSCAN",
                    "keyPattern": { "plainString": 1 },
                    "indexName": "plainString_1",
                    "isMultiKey": false,
                    "indexVersion": 2,
                    "direction": "forward",
                    "indexBounds": { "plainString": ["[\\"abc\\", \\"abc\\"]"] }
                  }
                }
              }
            }
            """);

    ExplainAnalyzeResult mongo8Result = factory.build(coveredExplainWithNss);
    ExplainAnalyzeResult mongo6Result = factory.build(coveredExplainMongo6);

    assertEquals(IXSCAN, mongo8Result.getIndexValue());
    assertEquals(IXSCAN, mongo6Result.getIndexValue());
    assertEquals(mongo6Result.getRawIndexDocuments(), mongo8Result.getRawIndexDocuments());
    Set<Bson> rawDocs = mongo8Result.getRawIndexDocuments();
    assertEquals(1, rawDocs.size());
    assertFalse(((Document) rawDocs.iterator().next()).containsKey("nss"));

    // Verify input document was not mutated
    Document originalIxscan =
        coveredExplainWithNss
            .get("queryPlanner", Document.class)
            .get("winningPlan", Document.class)
            .get("inputStage", Document.class);
    assertEquals("test_db.docs", originalIxscan.getString("nss"));
  }

  private Document buildSimpleFetchIxscanExplain(String field, String bound, boolean includeNss) {
    Document ixscan = new Document("stage", "IXSCAN");
    if (includeNss) {
      ixscan.append("nss", "test_db.docs");
    }
    ixscan
        .append("keyPattern", new Document(field, 1))
        .append("indexName", field + "_1")
        .append("isMultiKey", false)
        .append("indexVersion", 2)
        .append("direction", "forward")
        .append("indexBounds", new Document(field, List.of(bound)));

    Document winningPlan = new Document("stage", "FETCH");
    if (includeNss) {
      winningPlan.append("nss", "test_db.docs");
    }
    winningPlan.append("inputStage", ixscan);

    return new Document("explainVersion", "1")
        .append(
            "queryPlanner",
            new Document("namespace", "test_db.docs").append("winningPlan", winningPlan));
  }
}
