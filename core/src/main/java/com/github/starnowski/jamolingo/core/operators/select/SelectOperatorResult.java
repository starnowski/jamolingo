package com.github.starnowski.jamolingo.core.operators.select;

import com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult;
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType;
import java.util.Set;
import org.bson.conversions.Bson;

/** Represents the result of processing an OData $select system query option. */
public interface SelectOperatorResult extends OlingoOperatorResult {

  /**
   * Returns the set of fields selected by the client.
   *
   * @return set of selected fields
   */
  Set<String> getSelectedFields();

  /**
   * Indicates if the selection includes all fields (wildcard selection).
   *
   * @return true if all fields are selected, false otherwise
   */
  boolean isWildCard();

  /**
   * Returns the BSON object representing the $project stage of the aggregation pipeline.
   *
   * @return the BSON project object
   */
  Bson getProjectObject();

  /**
   * Returns the complete aggregation stage object including the $project operator.
   *
   * @return the BSON stage object
   */
  Bson getStageObject();

  /**
   * Returns the root Mongo path to prefix to all resolved paths.
   *
   * @return the root Mongo path
   */
  String getRootMongoPath();

  /**
   * Returns the set of fields requested in the URL.
   *
   * @return set of requested fields
   */
  Set<String> getRequestedFields();

  /**
   * Returns the set of additional fields.
   *
   * @return set of additional fields
   */
  Set<String> getAdditionalFields();

  /**
   * Returns {@link OlingoOperatorType#SELECT}.
   *
   * @return the SELECT operator type
   */
  @Override
  default OlingoOperatorType getOperatorType() {
    return OlingoOperatorType.SELECT;
  }
}
