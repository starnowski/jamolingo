package com.github.starnowski.jamolingo.core.operators.apply;

import com.github.starnowski.jamolingo.core.api.EdmPropertyMongoPathResolver;
import com.github.starnowski.jamolingo.core.operators.filter.FilterOperatorResult;
import com.github.starnowski.jamolingo.core.operators.filter.ODataFilterToMongoMatchParser;
import java.util.Collections;
import org.apache.olingo.server.api.ODataApplicationException;
import org.apache.olingo.server.api.uri.queryoption.ApplyItem;
import org.apache.olingo.server.api.uri.queryoption.apply.Filter;
import org.apache.olingo.server.api.uri.queryoption.expression.ExpressionVisitException;

/** Parser that translates OData $apply filter transformations into MongoDB stages. */
public class FilterItemParser implements ApplyItemParser {

  private final ODataFilterToMongoMatchParser filterParser = new ODataFilterToMongoMatchParser();

  /**
   * Parses the filter apply item into an ApplyOperatorResult with the delegated
   * FilterOperatorResult as a nested operator result.
   *
   * @param applyItem the filter apply item
   * @param edmMongoContextFacade the resolver for EDM property to MongoDB path
   * @return the apply operator result
   */
  @Override
  public ApplyOperatorResult parse(
      ApplyItem applyItem, EdmPropertyMongoPathResolver edmMongoContextFacade) {
    if (!(applyItem instanceof Filter)) {
      throw new IllegalArgumentException("Expected Filter item");
    }
    Filter filterItem = (Filter) applyItem;

    try {
      FilterOperatorResult result =
          filterParser.parse(filterItem.getFilterOption(), edmMongoContextFacade);
      return DefaultApplyOperatorResult.builder()
          .withStageObjects(result.getStageObjects())
          .withUsedMongoDocumentProperties(result.getUsedMongoDocumentProperties())
          .withWrittenMongoDocumentProperties(result.getWrittenMongoDocumentProperties())
          .withAddedMongoDocumentProperties(result.getAddedMongoDocumentProperties())
          .withRemovedMongoDocumentProperties(result.getRemovedMongoDocumentProperties())
          .withDocumentShapeRedefined(result.isDocumentShapeRedefined())
          .withUsedNavigationProperties(result.getUsedNavigationProperties())
          .withNestedOperatorResults(Collections.singletonList(result))
          .build();
    } catch (ODataApplicationException | ExpressionVisitException e) {
      throw new RuntimeException("Failed to parse filter item", e);
    }
  }
}
