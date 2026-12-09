package com.github.starnowski.jamolingo.core.operators.apply;

import com.github.starnowski.jamolingo.core.api.EdmPropertyMongoPathResolver;
import com.github.starnowski.jamolingo.core.operators.skip.OdataSkipToMongoSkipParser;
import com.github.starnowski.jamolingo.core.operators.skip.SkipOperatorResult;
import java.util.Collections;
import org.apache.olingo.server.api.uri.queryoption.ApplyItem;
import org.apache.olingo.server.api.uri.queryoption.apply.Skip;

/** Parser that translates OData $apply skip transformations into MongoDB stages. */
public class SkipItemParser implements ApplyItemParser {

  private final OdataSkipToMongoSkipParser skipParser = new OdataSkipToMongoSkipParser();

  /**
   * Parses the skip apply item into an ApplyOperatorResult with the delegated SkipOperatorResult as
   * a nested operator result.
   *
   * @param applyItem the skip apply item
   * @param edmMongoContextFacade the resolver for EDM property to MongoDB path
   * @return the apply operator result
   */
  @Override
  public ApplyOperatorResult parse(
      ApplyItem applyItem, EdmPropertyMongoPathResolver edmMongoContextFacade) {
    if (!(applyItem instanceof Skip)) {
      throw new IllegalArgumentException("Expected Skip item");
    }
    Skip skipItem = (Skip) applyItem;

    SkipOperatorResult result = skipParser.parse(skipItem.getSkipOption());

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
