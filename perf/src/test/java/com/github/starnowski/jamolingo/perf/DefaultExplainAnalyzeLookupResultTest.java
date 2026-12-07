package com.github.starnowski.jamolingo.perf;

import static com.github.starnowski.jamolingo.perf.ExplainAnalyzeResult.IndexValueRepresentation.COLLSCAN;
import static com.github.starnowski.jamolingo.perf.ExplainAnalyzeResult.IndexValueRepresentation.FETCH_IXSCAN;
import static com.github.starnowski.jamolingo.perf.ExplainAnalyzeResult.IndexValueRepresentation.IXSCAN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.starnowski.jamolingo.perf.DefaultExplainAnalyzeLookupResult.DefaultLookUpStageIndexAnalyzeResult;
import com.github.starnowski.jamolingo.perf.ExplainAnalyzeLookupResult.LookUpStageIndexAnalyzeResult;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class DefaultExplainAnalyzeLookupResultTest {

  @Test
  void shouldBuildLookupResultWithAllProperties() {
    DefaultLookUpStageIndexAnalyzeResult stageResult =
        DefaultLookUpStageIndexAnalyzeResult.builder()
            .withIndexValue(FETCH_IXSCAN)
            .withForeignCollection("docs")
            .withLocalField("_id")
            .withForeignField("parent")
            .withAsField("children")
            .withStrategy("IndexedLoopJoin")
            .withIndexName("parent_1")
            .build();

    DefaultExplainAnalyzeLookupResult result =
        DefaultExplainAnalyzeLookupResult.builder()
            .withLookUpStagesIndexAnalyzeResults(List.of(stageResult))
            .build();

    assertEquals(1, result.getLookUpStagesIndexAnalyzeResults().size());
    LookUpStageIndexAnalyzeResult actual = result.getLookUpStagesIndexAnalyzeResults().get(0);
    assertEquals(FETCH_IXSCAN, actual.getIndexValue());
    assertEquals("docs", actual.getForeignCollection());
    assertEquals("_id", actual.getLocalField());
    assertEquals("parent", actual.getForeignField());
    assertEquals("children", actual.getAsField());
    assertEquals("IndexedLoopJoin", actual.getStrategy());
    assertEquals("parent_1", actual.getIndexName());
  }

  @Test
  void shouldReturnEmptyListWhenNullProvidedOrDefaultBuilderUsed() {
    DefaultExplainAnalyzeLookupResult fromNull = new DefaultExplainAnalyzeLookupResult(null);
    DefaultExplainAnalyzeLookupResult fromEmptyBuilder =
        DefaultExplainAnalyzeLookupResult.builder().build();
    DefaultExplainAnalyzeLookupResult fromBuilderNull =
        DefaultExplainAnalyzeLookupResult.builder()
            .withLookUpStagesIndexAnalyzeResults(null)
            .build();

    assertNotNull(fromNull.getLookUpStagesIndexAnalyzeResults());
    assertTrue(fromNull.getLookUpStagesIndexAnalyzeResults().isEmpty());
    assertEquals(fromNull, fromEmptyBuilder);
    assertEquals(fromNull, fromBuilderNull);
  }

  @Test
  void shouldBeImmutableAgainstSourceListAndReturnedListAndBuilderMutations() {
    DefaultLookUpStageIndexAnalyzeResult stage1 =
        DefaultLookUpStageIndexAnalyzeResult.builder()
            .withIndexValue(IXSCAN)
            .withForeignCollection("orders")
            .withLocalField("_id")
            .withForeignField("customerId")
            .withAsField("orders")
            .withStrategy("IndexedLoopJoin")
            .withIndexName("customerId_1")
            .build();
    DefaultLookUpStageIndexAnalyzeResult stage2 =
        DefaultLookUpStageIndexAnalyzeResult.builder()
            .withIndexValue(COLLSCAN)
            .withForeignCollection("items")
            .withLocalField("orders._id")
            .withForeignField("orderId")
            .withAsField("items")
            .withStrategy("NestedLoopJoin")
            .withIndexName(null)
            .build();

    List<LookUpStageIndexAnalyzeResult> mutableSource = new ArrayList<>();
    mutableSource.add(stage1);

    DefaultExplainAnalyzeLookupResult.Builder builder =
        DefaultExplainAnalyzeLookupResult.builder()
            .withLookUpStagesIndexAnalyzeResults(mutableSource);
    DefaultExplainAnalyzeLookupResult result = builder.build();

    // Mutate source list
    mutableSource.add(stage2);
    assertEquals(1, result.getLookUpStagesIndexAnalyzeResults().size());

    // Mutate builder after build
    builder.addLookUpStageIndexAnalyzeResult(stage2);
    assertEquals(1, result.getLookUpStagesIndexAnalyzeResults().size());
    assertEquals(2, builder.build().getLookUpStagesIndexAnalyzeResults().size());

    // Returned list must be unmodifiable
    assertThrows(
        UnsupportedOperationException.class,
        () -> result.getLookUpStagesIndexAnalyzeResults().add(stage2));
  }

  @Test
  void shouldCopyFromExistingInstanceUsingBuilder() {
    DefaultLookUpStageIndexAnalyzeResult stage1 =
        DefaultLookUpStageIndexAnalyzeResult.builder()
            .withIndexValue(FETCH_IXSCAN)
            .withForeignCollection("docs")
            .withLocalField("_id")
            .withForeignField("parent")
            .withAsField("children")
            .withStrategy("IndexedLoopJoin")
            .withIndexName("parent_1")
            .build();

    DefaultLookUpStageIndexAnalyzeResult stageCopy =
        DefaultLookUpStageIndexAnalyzeResult.builder()
            .withDefaultLookUpStageIndexAnalyzeResult(stage1)
            .build();
    assertEquals(stage1, stageCopy);
    assertEquals(stage1.hashCode(), stageCopy.hashCode());

    DefaultLookUpStageIndexAnalyzeResult modifiedStage =
        DefaultLookUpStageIndexAnalyzeResult.builder()
            .withDefaultLookUpStageIndexAnalyzeResult(stage1)
            .withIndexName("parent_2")
            .build();
    assertNotEquals(stage1, modifiedStage);
    assertEquals("parent_2", modifiedStage.getIndexName());
    assertEquals("docs", modifiedStage.getForeignCollection());

    DefaultExplainAnalyzeLookupResult original =
        DefaultExplainAnalyzeLookupResult.builder()
            .addLookUpStageIndexAnalyzeResult(stage1)
            .build();
    DefaultExplainAnalyzeLookupResult copied =
        DefaultExplainAnalyzeLookupResult.builder()
            .withDefaultExplainAnalyzeLookupResult(original)
            .build();
    assertEquals(original, copied);
    assertEquals(original.hashCode(), copied.hashCode());
  }

  @Test
  void shouldComputeEqualsHashCodeAndToStringUsingAllProperties() {
    DefaultLookUpStageIndexAnalyzeResult base =
        DefaultLookUpStageIndexAnalyzeResult.builder()
            .withIndexValue(FETCH_IXSCAN)
            .withForeignCollection("docs")
            .withLocalField("_id")
            .withForeignField("parent")
            .withAsField("children")
            .withStrategy("IndexedLoopJoin")
            .withIndexName("parent_1")
            .build();

    DefaultLookUpStageIndexAnalyzeResult same =
        new DefaultLookUpStageIndexAnalyzeResult(
            FETCH_IXSCAN, "docs", "_id", "parent", "children", "IndexedLoopJoin", "parent_1");

    assertEquals(base, same);
    assertEquals(base.hashCode(), same.hashCode());
    assertNotEquals(base, null);
    assertNotEquals(base, "other");

    assertNotEquals(
        base,
        DefaultLookUpStageIndexAnalyzeResult.builder()
            .withDefaultLookUpStageIndexAnalyzeResult(base)
            .withIndexValue(COLLSCAN)
            .build());
    assertNotEquals(
        base,
        DefaultLookUpStageIndexAnalyzeResult.builder()
            .withDefaultLookUpStageIndexAnalyzeResult(base)
            .withForeignCollection("other")
            .build());
    assertNotEquals(
        base,
        DefaultLookUpStageIndexAnalyzeResult.builder()
            .withDefaultLookUpStageIndexAnalyzeResult(base)
            .withLocalField("other")
            .build());
    assertNotEquals(
        base,
        DefaultLookUpStageIndexAnalyzeResult.builder()
            .withDefaultLookUpStageIndexAnalyzeResult(base)
            .withForeignField("other")
            .build());
    assertNotEquals(
        base,
        DefaultLookUpStageIndexAnalyzeResult.builder()
            .withDefaultLookUpStageIndexAnalyzeResult(base)
            .withAsField("other")
            .build());
    assertNotEquals(
        base,
        DefaultLookUpStageIndexAnalyzeResult.builder()
            .withDefaultLookUpStageIndexAnalyzeResult(base)
            .withStrategy("NestedLoopJoin")
            .build());
    assertNotEquals(
        base,
        DefaultLookUpStageIndexAnalyzeResult.builder()
            .withDefaultLookUpStageIndexAnalyzeResult(base)
            .withIndexName("other_1")
            .build());

    String stageToString = base.toString();
    assertTrue(stageToString.contains("indexValue=" + FETCH_IXSCAN));
    assertTrue(stageToString.contains("foreignCollection='docs'"));
    assertTrue(stageToString.contains("localField='_id'"));
    assertTrue(stageToString.contains("foreignField='parent'"));
    assertTrue(stageToString.contains("asField='children'"));
    assertTrue(stageToString.contains("strategy='IndexedLoopJoin'"));
    assertTrue(stageToString.contains("indexName='parent_1'"));

    DefaultExplainAnalyzeLookupResult result1 =
        DefaultExplainAnalyzeLookupResult.builder().addLookUpStageIndexAnalyzeResult(base).build();
    DefaultExplainAnalyzeLookupResult result2 =
        DefaultExplainAnalyzeLookupResult.builder().addLookUpStageIndexAnalyzeResult(same).build();
    DefaultExplainAnalyzeLookupResult resultEmpty =
        DefaultExplainAnalyzeLookupResult.builder().build();

    assertEquals(result1, result2);
    assertEquals(result1.hashCode(), result2.hashCode());
    assertNotEquals(result1, resultEmpty);
    assertNotEquals(result1, null);
    assertNotEquals(result1, "other");
    assertTrue(result1.toString().contains("lookUpStagesIndexAnalyzeResults="));
    assertTrue(result1.toString().contains(stageToString));
  }
}
