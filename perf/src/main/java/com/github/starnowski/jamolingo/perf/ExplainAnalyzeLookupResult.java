package com.github.starnowski.jamolingo.perf;

import java.util.List;

/**
 * Result of analyzing MongoDB explain output for $lookup aggregation stages and their index usage.
 */
public interface ExplainAnalyzeLookupResult {

  /**
   * Returns the list of analyzed $lookup stage results in pipeline execution order.
   *
   * @return the list of lookup stage index analyze results
   */
  List<LookUpStageIndexAnalyzeResult> getLookUpStagesIndexAnalyzeResults();

  /** Index analysis metadata for a single $lookup stage. */
  interface LookUpStageIndexAnalyzeResult {

    /**
     * Returns the resolved index usage value for the $lookup stage, or null if indeterminate.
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
     * Returns the local field name used in the $lookup stage.
     *
     * @return the local field name
     */
    String getLocalField();

    /**
     * Returns the foreign field name matched in the foreign collection.
     *
     * @return the foreign field name
     */
    String getForeignField();

    /**
     * Returns the output field name populated by the $lookup stage.
     *
     * @return the output field name
     */
    String getAsField();

    /**
     * Returns the execution strategy reported by MongoDB SBE for the $lookup stage, or null for
     * classic engine stages.
     *
     * @return the execution strategy, or null
     */
    String getStrategy();

    /**
     * Returns the name of the index (or comma-separated index names) used or matched for the
     * $lookup stage, if any.
     *
     * @return the index name, or null
     */
    String getIndexName();
  }
}
