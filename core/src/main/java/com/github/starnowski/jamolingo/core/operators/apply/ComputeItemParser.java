package com.github.starnowski.jamolingo.core.operators.apply;

import com.github.starnowski.jamolingo.core.api.EdmPropertyMongoPathResolver;
import org.apache.olingo.server.api.uri.queryoption.ApplyItem;

/** Parser that translates OData $apply compute transformations into MongoDB stages. */
public class ComputeItemParser implements ApplyItemParser {

  /**
   * Parses the compute apply item into an ApplyOperatorResult containing a nested
   * ApplyNestedStageResult for the generated $addFields stage.
   *
   * @param applyItem the compute apply item
   * @param edmMongoContextFacade the resolver for EDM property to MongoDB path
   * @return the apply operator result
   */
  @Override
  public ApplyOperatorResult parse(
      ApplyItem applyItem, EdmPropertyMongoPathResolver edmMongoContextFacade) {
    if (!(applyItem instanceof org.apache.olingo.server.api.uri.queryoption.apply.Compute)) {
      throw new IllegalArgumentException("Expected Compute, got " + applyItem.getClass().getName());
    }
    org.apache.olingo.server.api.uri.queryoption.apply.Compute compute =
        (org.apache.olingo.server.api.uri.queryoption.apply.Compute) applyItem;
    org.bson.Document addFieldsDoc = new org.bson.Document();

    com.github.starnowski.jamolingo.core.operators.filter.MongoFilterVisitor visitor =
        new com.github.starnowski.jamolingo.core.operators.filter.MongoFilterVisitor(
            edmMongoContextFacade,
            com.github.starnowski.jamolingo.core.operators.filter.MongoFilterVisitor
                .MongoFilterVisitorContext.builder()
                .isExprMode(true)
                .isRootContext(true)
                .build(),
            com.github.starnowski.jamolingo.core.operators.filter
                .DefaultMongoFilterVisitorCommonContext.builder()
                .build());

    java.util.List<String> addedProperties = new java.util.ArrayList<>();
    try {
      for (org.apache.olingo.server.api.uri.queryoption.apply.ComputeExpression expr :
          compute.getExpressions()) {
        org.bson.conversions.Bson parsedExpression = expr.getExpression().accept(visitor);
        org.bson.conversions.Bson unwrapped =
            com.github.starnowski.jamolingo.core.operators.filter.MongoFilterVisitor
                .unwrapWrapperIfNeeded(parsedExpression);
        addFieldsDoc.append(expr.getAlias(), unwrapped);
        addedProperties.add(expr.getAlias());
      }
    } catch (org.apache.olingo.server.api.uri.queryoption.expression.ExpressionVisitException
        | org.apache.olingo.server.api.ODataApplicationException e) {
      throw new RuntimeException("Failed to parse compute expression", e);
    }

    java.util.List<org.bson.conversions.Bson> stages =
        java.util.Collections.singletonList(new org.bson.Document("$addFields", addFieldsDoc));
    java.util.List<String> usedProperties =
        new java.util.ArrayList<>(visitor.getUsedMongoDBProperties());
    java.util.List<com.github.starnowski.jamolingo.core.operators.UsedNavigationProperty>
        usedNavigationProperties = new java.util.ArrayList<>(visitor.getUsedNavigationProperties());
    DefaultApplyNestedStageResult nestedStageResult =
        DefaultApplyNestedStageResult.builder()
            .withStageObjects(stages)
            .withUsedMongoDocumentProperties(usedProperties)
            .withWrittenMongoDocumentProperties(addedProperties)
            .withAddedMongoDocumentProperties(addedProperties)
            .withDocumentShapeRedefined(false)
            .withUsedNavigationProperties(usedNavigationProperties)
            .build();

    return DefaultApplyOperatorResult.builder()
        .withStageObjects(stages)
        .withUsedMongoDocumentProperties(usedProperties)
        .withWrittenMongoDocumentProperties(addedProperties)
        .withAddedMongoDocumentProperties(addedProperties)
        .withDocumentShapeRedefined(false)
        .withUsedNavigationProperties(usedNavigationProperties)
        .withNestedOperatorResults(java.util.Collections.singletonList(nestedStageResult))
        .build();
  }
}
