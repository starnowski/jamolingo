package com.github.starnowski.jamolingo.core.operators.apply;

import com.github.starnowski.jamolingo.core.api.EdmPropertyMongoPathResolver;
import com.github.starnowski.jamolingo.core.operators.top.OdataTopToMongoLimitParser;
import com.github.starnowski.jamolingo.core.operators.top.TopOperatorResult;
import java.util.Collections;
import org.apache.olingo.server.api.uri.queryoption.ApplyItem;
import org.apache.olingo.server.api.uri.queryoption.apply.Top;

/** Parser that translates OData $apply top transformations into MongoDB stages. */
public class TopItemParser implements ApplyItemParser {

  private final OdataTopToMongoLimitParser topParser = new OdataTopToMongoLimitParser();

  /**
   * Parses the top apply item into an ApplyOperatorResult with the delegated TopOperatorResult as a
   * nested operator result.
   *
   * @param applyItem the top apply item
   * @param edmMongoContextFacade the resolver for EDM property to MongoDB path
   * @return the apply operator result
   */
  @Override
  public ApplyOperatorResult parse(
      ApplyItem applyItem, EdmPropertyMongoPathResolver edmMongoContextFacade) {
    if (!(applyItem instanceof Top)) {
      throw new IllegalArgumentException("Expected Top item");
    }
    Top topItem = (Top) applyItem;

    TopOperatorResult result = topParser.parse(topItem.getTopOption());

    return DefaultApplyOperatorResult.builder()
        .withStageObjects(result.getStageObjects())
        .withUsedMongoDocumentProperties(result.getUsedMongoDocumentProperties())
        .withWrittenMongoDocumentProperties(result.getWrittenMongoDocumentProperties())
        .withAddedMongoDocumentProperties(result.getAddedMongoDocumentProperties())
        .withRemovedMongoDocumentProperties(result.getRemovedMongoDocumentProperties())
        .withDocumentShapeRedefined(result.isDocumentShapeRedefined())
        .withNestedOperatorResults(Collections.singletonList(result))
        .build();
  }
}
