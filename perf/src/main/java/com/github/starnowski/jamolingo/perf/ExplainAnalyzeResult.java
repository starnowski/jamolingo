package com.github.starnowski.jamolingo.perf;

import java.util.List;
import java.util.Set;
import org.bson.conversions.Bson;

/**
 * Represents the result of an explain analyze operation, providing details about index usage and
 * matching stages.
 */
public interface ExplainAnalyzeResult {

  /**
   * Returns the index usage value (e.g., IXSCAN, COLLSCAN).
   *
   * @return the index usage value
   */
  HasIndexValue getIndexValue();

  /**
   * Returns the list of match stages derived from the index scan.
   *
   * <p><b>Note:</b> This method is experimental and its behavior might change in future releases.
   *
   * @return the list of match stages
   */
  List<Bson> getIndexMatchStages();

  /**
   * Returns the exception that occurred during the resolution of index match stages, if any.
   *
   * <p><b>Note:</b> This method is experimental and its behavior might change in future releases.
   *
   * @return the exception, or null if no exception occurred
   */
  Throwable getResolutionIndexMatchStagesException();

  /**
   * Returns the set of raw index scan stage documents (for example, IXSCAN stages) extracted from
   * the query execution plan. Volatile stage-level metadata that differs across MongoDB versions or
   * planner paths (such as the nss field emitted outside SUBPLAN on MongoDB 7/8+) is normalized so
   * equivalent index scans compare equal.
   *
   * @return the set of raw index stage documents, or null if no index scan stage was resolved
   */
  Set<Bson> getRawIndexDocuments();

  /** Interface representing a value that has a string representation. */
  interface HasIndexValue {
    String getValue();
  }

  /** Standard representations of index usage values. */
  enum IndexValueRepresentation implements HasIndexValue {
    IXSCAN,
    FETCH_IXSCAN("FETCH + IXSCAN"),
    COLLSCAN,
    FETCH,
    /** Representation of Atlas Search index usage ($search stage). */
    SEARCH;

    private final String value;

    IndexValueRepresentation() {
      this(null);
    }

    IndexValueRepresentation(String value) {
      this.value = value;
    }

    @Override
    public String getValue() {
      return value == null ? name() : value;
    }
  }
}
