package com.github.starnowski.jamolingo.core.operators.key;

import com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult;
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType;
import org.bson.conversions.Bson;

/** Represents the result of translating OData entity key predicates into MongoDB BSON filters. */
public interface KeyPredicateOperatorResult extends OlingoOperatorResult {

  /**
   * Returns the raw MongoDB BSON query filter document (suitable for find queries or embedding
   * inside a $match stage), or null if no key predicates were present.
   *
   * @return the MongoDB filter query object, or null when empty
   */
  Bson getQueryObject();

  /**
   * Returns the complete MongoDB $match aggregation stage object, or null if no key predicates were
   * present.
   *
   * @return the MongoDB $match stage object, or null when empty
   */
  Bson getStageObject();

  /**
   * Returns {@link OlingoOperatorType#KEY_PREDICATE}.
   *
   * @return the KEY_PREDICATE operator type
   */
  @Override
  default OlingoOperatorType getOperatorType() {
    return OlingoOperatorType.KEY_PREDICATE;
  }
}
