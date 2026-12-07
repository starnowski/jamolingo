package com.github.starnowski.jamolingo.perf;

import java.util.List;

/**
 * Result of analyzing MongoDB explain output for $graphLookup aggregation stages and their index
 * usage.
 */
public interface ExplainAnalyzeGraphLookupResult {

  /**
   * Returns the list of analyzed $graphLookup stage results in pipeline execution order.
   *
   * @return the list of graph lookup stage index analyze results
   */
  List<GraphLookUpStageIndexAnalyzeResult> getGraphLookUpStagesIndexAnalyzeResults();

  /** Index analysis metadata for a single $graphLookup stage. */
  interface GraphLookUpStageIndexAnalyzeResult {

    /**
     * Returns the resolved index usage value for the $graphLookup stage, or null if indeterminate.
     *
     * @return the index usage value, or null
     */
    ExplainAnalyzeResult.HasIndexValue getIndexValue();

    /**
     * Returns the foreign collection name (qualified with database name when available).
     *
     * @return the foreign collection name
     */
    String getForeignCollection();

    /**
     * Returns the startWith expression for the recursive search.
     *
     * @return the startWith expression
     */
    String getStartWith();

    /**
     * Returns the field name whose value is recursively matched against connectToField.
     *
     * @return the connectFromField name
     */
    String getConnectFromField();

    /**
     * Returns the target field name in the foreign collection matched during recursion.
     *
     * @return the connectToField name
     */
    String getConnectToField();

    /**
     * Returns the output array field name populated by the $graphLookup stage.
     *
     * @return the output field name
     */
    String getAsField();

    /**
     * Returns the optional maximum recursion depth configured on the $graphLookup stage.
     *
     * @return the maximum recursion depth, or null if unrestricted
     */
    Integer getMaxDepth();

    /**
     * Returns the optional depth field name configured on the $graphLookup stage.
     *
     * @return the depth field name, or null if not configured
     */
    String getDepthField();

    /**
     * Returns the name of the index used or matched for the $graphLookup stage, if any.
     *
     * @return the index name, or null
     */
    String getIndexName();
  }
}
