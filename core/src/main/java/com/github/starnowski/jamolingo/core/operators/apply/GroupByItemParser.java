package com.github.starnowski.jamolingo.core.operators.apply;

import com.github.starnowski.jamolingo.core.api.EdmPropertyMongoPathResolver;
import com.github.starnowski.jamolingo.core.operators.NavigationPropertyExtractor;
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult;
import com.github.starnowski.jamolingo.core.operators.UsedNavigationProperty;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.apache.olingo.server.api.uri.queryoption.ApplyItem;
import org.apache.olingo.server.api.uri.queryoption.apply.Aggregate;
import org.apache.olingo.server.api.uri.queryoption.apply.AggregateExpression;
import org.apache.olingo.server.api.uri.queryoption.apply.GroupBy;
import org.apache.olingo.server.api.uri.queryoption.apply.GroupByItem;
import org.bson.Document;
import org.bson.conversions.Bson;

/** Parser that translates OData $apply groupby transformations into MongoDB stages. */
public class GroupByItemParser implements ApplyItemParser {

  private final ODataApplyToMongoAggregationPipelineParser applyParser;

  /**
   * Constructs a new GroupByItemParser with the specified apply parser.
   *
   * @param applyParser the parent apply parser used to parse nested transformation sequences
   */
  public GroupByItemParser(ODataApplyToMongoAggregationPipelineParser applyParser) {
    this.applyParser = applyParser;
  }

  /**
   * Parses the groupby apply item into an ApplyOperatorResult containing a nested
   * ApplyNestedStageResult for the $group and $project stages, followed by the nested
   * ApplyOperatorResult when additional inner transformations are present.
   *
   * @param applyItem the groupby apply item
   * @param edmMongoContextFacade the resolver for EDM property to MongoDB path
   * @return the apply operator result
   */
  @Override
  public ApplyOperatorResult parse(
      ApplyItem applyItem, EdmPropertyMongoPathResolver edmMongoContextFacade) {
    if (!(applyItem instanceof GroupBy)) {
      throw new IllegalArgumentException("Expected GroupBy item");
    }
    GroupBy groupBy = (GroupBy) applyItem;

    Document idDoc = new Document();
    List<String> groupedMongoPaths = new ArrayList<>();
    Set<UsedNavigationProperty> usedNavigationProperties = new LinkedHashSet<>();

    collectGroupByItems(
        groupBy.getGroupByItems(),
        edmMongoContextFacade,
        idDoc,
        groupedMongoPaths,
        usedNavigationProperties);

    Document groupStageDoc = new Document("_id", idDoc);
    Document projectStageDoc = new Document("_id", 0);
    for (String mongoPath : groupedMongoPaths) {
      projectStageDoc.put(mongoPath, "$_id." + mongoPath);
    }

    List<String> usedProperties = new ArrayList<>(groupedMongoPaths);
    List<String> addedProperties = new ArrayList<>();

    List<ApplyItem> remainingItems = new ArrayList<>();
    if (groupBy.getApplyOption() != null) {
      for (ApplyItem item : groupBy.getApplyOption().getApplyItems()) {
        if (item instanceof Aggregate) {
          Aggregate aggregate = (Aggregate) item;
          for (AggregateExpression expr : aggregate.getExpressions()) {
            AggregateItemParser.processAggregateExpression(
                expr,
                null,
                edmMongoContextFacade,
                groupStageDoc,
                projectStageDoc,
                usedProperties,
                addedProperties,
                usedNavigationProperties);
          }
        } else {
          remainingItems.add(item);
        }
      }
    }

    Document groupStage = new Document("$group", groupStageDoc);
    Document projectStage = new Document("$project", projectStageDoc);

    List<Bson> groupByDirectStages = new ArrayList<>();
    groupByDirectStages.add(groupStage);
    groupByDirectStages.add(projectStage);

    List<String> groupByWrittenProperties = new ArrayList<>(addedProperties);
    groupByWrittenProperties.addAll(groupedMongoPaths);

    DefaultApplyNestedStageResult groupByDirectStageResult =
        DefaultApplyNestedStageResult.builder()
            .withStageObjects(groupByDirectStages)
            .withUsedMongoDocumentProperties(new ArrayList<>(usedProperties))
            .withWrittenMongoDocumentProperties(groupByWrittenProperties)
            .withAddedMongoDocumentProperties(new ArrayList<>(addedProperties))
            .withDocumentShapeRedefined(true)
            .withUsedNavigationProperties(new ArrayList<>(usedNavigationProperties))
            .build();

    List<OlingoOperatorResult> nestedOperatorResults = new ArrayList<>();
    nestedOperatorResults.add(groupByDirectStageResult);

    List<Bson> stages = new ArrayList<>(groupByDirectStages);

    List<String> finalUsedProperties = new ArrayList<>(usedProperties);
    List<String> finalWrittenProperties = new ArrayList<>(groupByWrittenProperties);
    List<String> finalAddedProperties = new ArrayList<>(addedProperties);
    List<String> finalRemovedProperties = new ArrayList<>();

    if (!remainingItems.isEmpty()) {
      ApplyOperatorResult innerResult = applyParser.parse(remainingItems, edmMongoContextFacade);
      stages.addAll(innerResult.getStageObjects());
      nestedOperatorResults.add(innerResult);
      if (innerResult.getUsedMongoDocumentProperties() != null) {
        finalUsedProperties.addAll(innerResult.getUsedMongoDocumentProperties());
      }
      if (innerResult.getWrittenMongoDocumentProperties() != null) {
        finalWrittenProperties.addAll(innerResult.getWrittenMongoDocumentProperties());
      }
      if (innerResult.getAddedMongoDocumentProperties() != null) {
        finalAddedProperties.addAll(innerResult.getAddedMongoDocumentProperties());
      }
      if (innerResult.getRemovedMongoDocumentProperties() != null) {
        finalRemovedProperties.addAll(innerResult.getRemovedMongoDocumentProperties());
      }
      if (innerResult.getUsedNavigationProperties() != null) {
        usedNavigationProperties.addAll(innerResult.getUsedNavigationProperties());
      }
    }

    return DefaultApplyOperatorResult.builder()
        .withStageObjects(stages)
        .withUsedMongoDocumentProperties(finalUsedProperties)
        .withWrittenMongoDocumentProperties(finalWrittenProperties)
        .withAddedMongoDocumentProperties(finalAddedProperties)
        .withRemovedMongoDocumentProperties(finalRemovedProperties)
        .withDocumentShapeRedefined(true)
        .withUsedNavigationProperties(new ArrayList<>(usedNavigationProperties))
        .withNestedOperatorResults(nestedOperatorResults)
        .build();
  }

  private void collectGroupByItems(
      List<GroupByItem> items,
      EdmPropertyMongoPathResolver edmMongoContextFacade,
      Document idDoc,
      List<String> groupedMongoPaths,
      Set<UsedNavigationProperty> usedNavigationProperties) {
    if (items == null) {
      return;
    }
    for (GroupByItem item : items) {
      if (item.getPath() != null && !item.getPath().isEmpty()) {
        String edmPath = NavigationPropertyExtractor.extractPath(item.getPath(), "/");
        usedNavigationProperties.addAll(
            NavigationPropertyExtractor.extract(item.getPath(), edmMongoContextFacade));
        String mongoPath = edmMongoContextFacade.resolveMongoPathForEDMPath(edmPath).getMongoPath();
        idDoc.put(mongoPath, "$" + mongoPath);
        groupedMongoPaths.add(mongoPath);
      }
      if (item.getRollup() != null && !item.getRollup().isEmpty()) {
        collectGroupByItems(
            item.getRollup(),
            edmMongoContextFacade,
            idDoc,
            groupedMongoPaths,
            usedNavigationProperties);
      }
    }
  }
}
