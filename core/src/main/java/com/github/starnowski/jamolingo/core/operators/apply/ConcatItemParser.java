package com.github.starnowski.jamolingo.core.operators.apply;

import com.github.starnowski.jamolingo.core.api.EdmPropertyMongoPathResolver;
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult;
import com.github.starnowski.jamolingo.core.operators.UsedNavigationProperty;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.olingo.server.api.uri.queryoption.ApplyItem;
import org.apache.olingo.server.api.uri.queryoption.ApplyOption;
import org.apache.olingo.server.api.uri.queryoption.apply.Concat;
import org.bson.Document;
import org.bson.conversions.Bson;

/** Parser that translates OData $apply concat transformations into MongoDB stages. */
public class ConcatItemParser implements ApplyItemParser {

  private final ODataApplyToMongoAggregationPipelineParser applyParser;

  /**
   * Constructs a new ConcatItemParser with the specified apply parser.
   *
   * @param applyParser the parent apply parser used to parse inner transformation sequences
   */
  public ConcatItemParser(ODataApplyToMongoAggregationPipelineParser applyParser) {
    this.applyParser = applyParser;
  }

  /**
   * Parses the concat apply item into an ApplyOperatorResult containing nested
   * ApplyNestedStageResult entries for $facet (including per-branch ApplyOperatorResult instances
   * in nestedOperatorResults and keyed by facet branch name in facetOperatorResults), $project,
   * $unwind, and $replaceRoot stages.
   *
   * @param applyItem the concat apply item
   * @param edmMongoContextFacade the resolver for EDM property to MongoDB path
   * @return the apply operator result
   */
  @Override
  public ApplyOperatorResult parse(
      ApplyItem applyItem, EdmPropertyMongoPathResolver edmMongoContextFacade) {
    if (!(applyItem instanceof Concat)) {
      throw new IllegalArgumentException("Expected Concat item");
    }
    Concat concat = (Concat) applyItem;

    Document facetDoc = new Document();
    List<String> facetFields = new ArrayList<>();

    java.util.Set<String> usedProperties = new java.util.LinkedHashSet<>();
    java.util.Set<String> writtenProperties = new java.util.LinkedHashSet<>();
    java.util.Set<String> addedProperties = new java.util.LinkedHashSet<>();
    java.util.Set<String> removedProperties = new java.util.LinkedHashSet<>();
    java.util.Set<UsedNavigationProperty> usedNavigationProperties =
        new java.util.LinkedHashSet<>();
    List<OlingoOperatorResult> branchResults = new ArrayList<>();
    Map<String, List<OlingoOperatorResult>> facetOperatorResults = new LinkedHashMap<>();
    boolean shapeRedefined = false;

    int index = 0;
    for (ApplyOption applyOption : concat.getApplyOptions()) {
      String facetKey = "concat_" + index++;
      ApplyOperatorResult innerResult =
          applyParser.parse(applyOption.getApplyItems(), edmMongoContextFacade);
      branchResults.add(innerResult);
      facetOperatorResults.put(facetKey, Collections.singletonList(innerResult));
      facetDoc.put(facetKey, innerResult.getStageObjects());
      facetFields.add("$" + facetKey);

      if (innerResult.getUsedMongoDocumentProperties() != null) {
        usedProperties.addAll(innerResult.getUsedMongoDocumentProperties());
      }
      if (innerResult.getWrittenMongoDocumentProperties() != null) {
        writtenProperties.addAll(innerResult.getWrittenMongoDocumentProperties());
      }
      if (innerResult.getAddedMongoDocumentProperties() != null) {
        addedProperties.addAll(innerResult.getAddedMongoDocumentProperties());
      }
      if (innerResult.getRemovedMongoDocumentProperties() != null) {
        removedProperties.addAll(innerResult.getRemovedMongoDocumentProperties());
      }
      if (innerResult.getUsedNavigationProperties() != null) {
        usedNavigationProperties.addAll(innerResult.getUsedNavigationProperties());
      }
      shapeRedefined = shapeRedefined || innerResult.isDocumentShapeRedefined();
    }

    Document facetStage = new Document("$facet", facetDoc);

    Document projectStage =
        new Document(
            "$project",
            new Document("_combinedResult", new Document("$concatArrays", facetFields)));

    Document unwindStage = new Document("$unwind", "$_combinedResult");

    Document replaceRootStage =
        new Document("$replaceRoot", new Document("newRoot", "$_combinedResult"));

    List<Bson> stages = Arrays.asList(facetStage, projectStage, unwindStage, replaceRootStage);

    List<String> usedPropertiesList = new ArrayList<>(usedProperties);
    List<String> writtenPropertiesList = new ArrayList<>(writtenProperties);
    List<String> addedPropertiesList = new ArrayList<>(addedProperties);
    List<String> removedPropertiesList = new ArrayList<>(removedProperties);
    List<UsedNavigationProperty> usedNavigationPropertiesList =
        new ArrayList<>(usedNavigationProperties);

    DefaultApplyNestedStageResult facetStageResult =
        DefaultApplyNestedStageResult.builder()
            .withStageObjects(Collections.singletonList(facetStage))
            .withUsedMongoDocumentProperties(usedPropertiesList)
            .withWrittenMongoDocumentProperties(writtenPropertiesList)
            .withAddedMongoDocumentProperties(addedPropertiesList)
            .withRemovedMongoDocumentProperties(removedPropertiesList)
            .withDocumentShapeRedefined(shapeRedefined)
            .withUsedNavigationProperties(usedNavigationPropertiesList)
            .withNestedOperatorResults(branchResults)
            .withFacetOperatorResults(facetOperatorResults)
            .build();
    DefaultApplyNestedStageResult projectStageResult =
        DefaultApplyNestedStageResult.builder()
            .withStageObjects(Collections.singletonList(projectStage))
            .build();
    DefaultApplyNestedStageResult unwindStageResult =
        DefaultApplyNestedStageResult.builder()
            .withStageObjects(Collections.singletonList(unwindStage))
            .build();
    DefaultApplyNestedStageResult replaceRootStageResult =
        DefaultApplyNestedStageResult.builder()
            .withStageObjects(Collections.singletonList(replaceRootStage))
            .build();

    return DefaultApplyOperatorResult.builder()
        .withStageObjects(stages)
        .withUsedMongoDocumentProperties(usedPropertiesList)
        .withWrittenMongoDocumentProperties(writtenPropertiesList)
        .withAddedMongoDocumentProperties(addedPropertiesList)
        .withRemovedMongoDocumentProperties(removedPropertiesList)
        .withDocumentShapeRedefined(shapeRedefined)
        .withUsedNavigationProperties(usedNavigationPropertiesList)
        .withNestedOperatorResults(
            Arrays.asList(
                facetStageResult, projectStageResult, unwindStageResult, replaceRootStageResult))
        .build();
  }
}
