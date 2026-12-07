package com.github.starnowski.jamolingo.perf;

import static com.github.starnowski.jamolingo.perf.ExplainAnalyzeResult.IndexValueRepresentation.COLLSCAN;
import static com.github.starnowski.jamolingo.perf.ExplainAnalyzeResult.IndexValueRepresentation.FETCH_IXSCAN;
import static com.github.starnowski.jamolingo.perf.ExplainAnalyzeResult.IndexValueRepresentation.IXSCAN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.starnowski.jamolingo.perf.DefaultExplainAnalyzeGraphLookupResult.DefaultGraphLookUpStageIndexAnalyzeResult;
import com.github.starnowski.jamolingo.perf.ExplainAnalyzeGraphLookupResult.GraphLookUpStageIndexAnalyzeResult;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class DefaultExplainAnalyzeGraphLookupResultTest {

  @Test
  void shouldBuildGraphLookupResultWithAllProperties() {
    DefaultGraphLookUpStageIndexAnalyzeResult stageResult =
        DefaultGraphLookUpStageIndexAnalyzeResult.builder()
            .withIndexValue(FETCH_IXSCAN)
            .withForeignCollection("test_db.docs")
            .withStartWith("$_id")
            .withConnectFromField("_id")
            .withConnectToField("parent")
            .withAsField("children")
            .withMaxDepth(4)
            .withDepthField("depth")
            .withIndexName("parent_index")
            .build();

    DefaultExplainAnalyzeGraphLookupResult result =
        DefaultExplainAnalyzeGraphLookupResult.builder()
            .withGraphLookUpStagesIndexAnalyzeResults(List.of(stageResult))
            .build();

    assertEquals(1, result.getGraphLookUpStagesIndexAnalyzeResults().size());
    GraphLookUpStageIndexAnalyzeResult actual =
        result.getGraphLookUpStagesIndexAnalyzeResults().get(0);
    assertEquals(FETCH_IXSCAN, actual.getIndexValue());
    assertEquals("test_db.docs", actual.getForeignCollection());
    assertEquals("$_id", actual.getStartWith());
    assertEquals("_id", actual.getConnectFromField());
    assertEquals("parent", actual.getConnectToField());
    assertEquals("children", actual.getAsField());
    assertEquals(4, actual.getMaxDepth());
    assertEquals("depth", actual.getDepthField());
    assertEquals("parent_index", actual.getIndexName());
  }

  @Test
  void shouldReturnEmptyListWhenNullProvidedOrDefaultBuilderUsed() {
    DefaultExplainAnalyzeGraphLookupResult fromNull =
        new DefaultExplainAnalyzeGraphLookupResult(null);
    DefaultExplainAnalyzeGraphLookupResult fromEmptyBuilder =
        DefaultExplainAnalyzeGraphLookupResult.builder().build();
    DefaultExplainAnalyzeGraphLookupResult fromBuilderNull =
        DefaultExplainAnalyzeGraphLookupResult.builder()
            .withGraphLookUpStagesIndexAnalyzeResults(null)
            .build();

    assertNotNull(fromNull.getGraphLookUpStagesIndexAnalyzeResults());
    assertTrue(fromNull.getGraphLookUpStagesIndexAnalyzeResults().isEmpty());
    assertEquals(fromNull, fromEmptyBuilder);
    assertEquals(fromNull, fromBuilderNull);
  }

  @Test
  void shouldBeImmutableAgainstSourceListAndReturnedListAndBuilderMutations() {
    DefaultGraphLookUpStageIndexAnalyzeResult stage1 =
        DefaultGraphLookUpStageIndexAnalyzeResult.builder()
            .withIndexValue(IXSCAN)
            .withForeignCollection("test_db.docs")
            .withStartWith("$_id")
            .withConnectFromField("_id")
            .withConnectToField("parent")
            .withAsField("children")
            .withMaxDepth(4)
            .withDepthField("depth")
            .withIndexName("parent_1")
            .build();
    DefaultGraphLookUpStageIndexAnalyzeResult stage2 =
        DefaultGraphLookUpStageIndexAnalyzeResult.builder()
            .withIndexValue(COLLSCAN)
            .withForeignCollection("test_db.docs")
            .withStartWith("$parent")
            .withConnectFromField("parent")
            .withConnectToField("_id")
            .withAsField("ancestors")
            .withMaxDepth(null)
            .withDepthField(null)
            .withIndexName(null)
            .build();

    List<GraphLookUpStageIndexAnalyzeResult> mutableSource = new ArrayList<>();
    mutableSource.add(stage1);

    DefaultExplainAnalyzeGraphLookupResult.Builder builder =
        DefaultExplainAnalyzeGraphLookupResult.builder()
            .withGraphLookUpStagesIndexAnalyzeResults(mutableSource);
    DefaultExplainAnalyzeGraphLookupResult result = builder.build();

    // Mutate source list
    mutableSource.add(stage2);
    assertEquals(1, result.getGraphLookUpStagesIndexAnalyzeResults().size());

    // Mutate builder after build
    builder.addGraphLookUpStageIndexAnalyzeResult(stage2);
    assertEquals(1, result.getGraphLookUpStagesIndexAnalyzeResults().size());
    assertEquals(2, builder.build().getGraphLookUpStagesIndexAnalyzeResults().size());

    // Returned list must be unmodifiable
    assertThrows(
        UnsupportedOperationException.class,
        () -> result.getGraphLookUpStagesIndexAnalyzeResults().add(stage2));
  }

  @Test
  void shouldCopyFromExistingInstanceUsingBuilder() {
    DefaultGraphLookUpStageIndexAnalyzeResult stage1 =
        DefaultGraphLookUpStageIndexAnalyzeResult.builder()
            .withIndexValue(FETCH_IXSCAN)
            .withForeignCollection("test_db.docs")
            .withStartWith("$_id")
            .withConnectFromField("_id")
            .withConnectToField("parent")
            .withAsField("children")
            .withMaxDepth(4)
            .withDepthField("depth")
            .withIndexName("parent_1")
            .build();

    DefaultGraphLookUpStageIndexAnalyzeResult stageCopy =
        DefaultGraphLookUpStageIndexAnalyzeResult.builder()
            .withDefaultGraphLookUpStageIndexAnalyzeResult(stage1)
            .build();
    assertEquals(stage1, stageCopy);
    assertEquals(stage1.hashCode(), stageCopy.hashCode());

    DefaultGraphLookUpStageIndexAnalyzeResult modifiedStage =
        DefaultGraphLookUpStageIndexAnalyzeResult.builder()
            .withDefaultGraphLookUpStageIndexAnalyzeResult(stage1)
            .withIndexName("parent_2")
            .build();
    assertNotEquals(stage1, modifiedStage);
    assertEquals("parent_2", modifiedStage.getIndexName());
    assertEquals("test_db.docs", modifiedStage.getForeignCollection());

    DefaultExplainAnalyzeGraphLookupResult original =
        DefaultExplainAnalyzeGraphLookupResult.builder()
            .addGraphLookUpStageIndexAnalyzeResult(stage1)
            .build();
    DefaultExplainAnalyzeGraphLookupResult copied =
        DefaultExplainAnalyzeGraphLookupResult.builder()
            .withDefaultExplainAnalyzeGraphLookupResult(original)
            .build();
    assertEquals(original, copied);
    assertEquals(original.hashCode(), copied.hashCode());
  }

  @Test
  void shouldComputeEqualsHashCodeAndToStringUsingAllProperties() {
    DefaultGraphLookUpStageIndexAnalyzeResult base =
        DefaultGraphLookUpStageIndexAnalyzeResult.builder()
            .withIndexValue(FETCH_IXSCAN)
            .withForeignCollection("test_db.docs")
            .withStartWith("$_id")
            .withConnectFromField("_id")
            .withConnectToField("parent")
            .withAsField("children")
            .withMaxDepth(4)
            .withDepthField("depth")
            .withIndexName("parent_1")
            .build();

    DefaultGraphLookUpStageIndexAnalyzeResult same =
        new DefaultGraphLookUpStageIndexAnalyzeResult(
            FETCH_IXSCAN,
            "test_db.docs",
            "$_id",
            "_id",
            "parent",
            "children",
            4,
            "depth",
            "parent_1");

    assertEquals(base, same);
    assertEquals(base.hashCode(), same.hashCode());
    assertNotEquals(base, null);
    assertNotEquals(base, "other");

    assertNotEquals(
        base,
        DefaultGraphLookUpStageIndexAnalyzeResult.builder()
            .withDefaultGraphLookUpStageIndexAnalyzeResult(base)
            .withIndexValue(COLLSCAN)
            .build());
    assertNotEquals(
        base,
        DefaultGraphLookUpStageIndexAnalyzeResult.builder()
            .withDefaultGraphLookUpStageIndexAnalyzeResult(base)
            .withForeignCollection("other")
            .build());
    assertNotEquals(
        base,
        DefaultGraphLookUpStageIndexAnalyzeResult.builder()
            .withDefaultGraphLookUpStageIndexAnalyzeResult(base)
            .withStartWith("$other")
            .build());
    assertNotEquals(
        base,
        DefaultGraphLookUpStageIndexAnalyzeResult.builder()
            .withDefaultGraphLookUpStageIndexAnalyzeResult(base)
            .withConnectFromField("other")
            .build());
    assertNotEquals(
        base,
        DefaultGraphLookUpStageIndexAnalyzeResult.builder()
            .withDefaultGraphLookUpStageIndexAnalyzeResult(base)
            .withConnectToField("other")
            .build());
    assertNotEquals(
        base,
        DefaultGraphLookUpStageIndexAnalyzeResult.builder()
            .withDefaultGraphLookUpStageIndexAnalyzeResult(base)
            .withAsField("other")
            .build());
    assertNotEquals(
        base,
        DefaultGraphLookUpStageIndexAnalyzeResult.builder()
            .withDefaultGraphLookUpStageIndexAnalyzeResult(base)
            .withMaxDepth(5)
            .build());
    assertNotEquals(
        base,
        DefaultGraphLookUpStageIndexAnalyzeResult.builder()
            .withDefaultGraphLookUpStageIndexAnalyzeResult(base)
            .withDepthField("otherDepth")
            .build());
    assertNotEquals(
        base,
        DefaultGraphLookUpStageIndexAnalyzeResult.builder()
            .withDefaultGraphLookUpStageIndexAnalyzeResult(base)
            .withIndexName("other_1")
            .build());

    String stageToString = base.toString();
    assertTrue(stageToString.contains("indexValue=" + FETCH_IXSCAN));
    assertTrue(stageToString.contains("foreignCollection='test_db.docs'"));
    assertTrue(stageToString.contains("startWith='$_id'"));
    assertTrue(stageToString.contains("connectFromField='_id'"));
    assertTrue(stageToString.contains("connectToField='parent'"));
    assertTrue(stageToString.contains("asField='children'"));
    assertTrue(stageToString.contains("maxDepth=4"));
    assertTrue(stageToString.contains("depthField='depth'"));
    assertTrue(stageToString.contains("indexName='parent_1'"));

    DefaultExplainAnalyzeGraphLookupResult result1 =
        DefaultExplainAnalyzeGraphLookupResult.builder()
            .addGraphLookUpStageIndexAnalyzeResult(base)
            .build();
    DefaultExplainAnalyzeGraphLookupResult result2 =
        DefaultExplainAnalyzeGraphLookupResult.builder()
            .addGraphLookUpStageIndexAnalyzeResult(same)
            .build();
    DefaultExplainAnalyzeGraphLookupResult resultEmpty =
        DefaultExplainAnalyzeGraphLookupResult.builder().build();

    assertEquals(result1, result2);
    assertEquals(result1.hashCode(), result2.hashCode());
    assertNotEquals(result1, resultEmpty);
    assertNotEquals(result1, null);
    assertNotEquals(result1, "other");
    assertTrue(result1.toString().contains("graphLookUpStagesIndexAnalyzeResults="));
    assertTrue(result1.toString().contains(stageToString));
  }
}
