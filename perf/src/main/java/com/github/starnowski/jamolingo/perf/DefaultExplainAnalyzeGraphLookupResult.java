package com.github.starnowski.jamolingo.perf;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** Default immutable implementation of {@link ExplainAnalyzeGraphLookupResult}. */
public class DefaultExplainAnalyzeGraphLookupResult implements ExplainAnalyzeGraphLookupResult {

  private final List<GraphLookUpStageIndexAnalyzeResult> graphLookUpStagesIndexAnalyzeResults;

  /**
   * Constructs a new DefaultExplainAnalyzeGraphLookupResult.
   *
   * @param graphLookUpStagesIndexAnalyzeResults the list of graph lookup stage index analyze
   *     results
   */
  public DefaultExplainAnalyzeGraphLookupResult(
      List<GraphLookUpStageIndexAnalyzeResult> graphLookUpStagesIndexAnalyzeResults) {
    this.graphLookUpStagesIndexAnalyzeResults =
        graphLookUpStagesIndexAnalyzeResults != null
            ? Collections.unmodifiableList(new ArrayList<>(graphLookUpStagesIndexAnalyzeResults))
            : Collections.emptyList();
  }

  @Override
  public List<GraphLookUpStageIndexAnalyzeResult> getGraphLookUpStagesIndexAnalyzeResults() {
    return graphLookUpStagesIndexAnalyzeResults;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (o == null || getClass() != o.getClass()) return false;
    DefaultExplainAnalyzeGraphLookupResult that = (DefaultExplainAnalyzeGraphLookupResult) o;
    return Objects.equals(
        graphLookUpStagesIndexAnalyzeResults, that.graphLookUpStagesIndexAnalyzeResults);
  }

  @Override
  public int hashCode() {
    return Objects.hash(graphLookUpStagesIndexAnalyzeResults);
  }

  @Override
  public String toString() {
    return "DefaultExplainAnalyzeGraphLookupResult{"
        + "graphLookUpStagesIndexAnalyzeResults="
        + graphLookUpStagesIndexAnalyzeResults
        + '}';
  }

  /**
   * Creates a new builder for DefaultExplainAnalyzeGraphLookupResult.
   *
   * @return a new builder instance
   */
  public static Builder builder() {
    return new Builder();
  }

  /** Builder for DefaultExplainAnalyzeGraphLookupResult. */
  public static class Builder {

    private List<GraphLookUpStageIndexAnalyzeResult> graphLookUpStagesIndexAnalyzeResults =
        new ArrayList<>();

    /** Constructs a new empty Builder. */
    public Builder() {}

    /**
     * Copies all properties from an existing DefaultExplainAnalyzeGraphLookupResult instance.
     *
     * @param defaultExplainAnalyzeGraphLookupResult the existing instance to copy from
     * @return this builder
     */
    public Builder withDefaultExplainAnalyzeGraphLookupResult(
        DefaultExplainAnalyzeGraphLookupResult defaultExplainAnalyzeGraphLookupResult) {
      if (defaultExplainAnalyzeGraphLookupResult != null
          && defaultExplainAnalyzeGraphLookupResult.graphLookUpStagesIndexAnalyzeResults != null) {
        this.graphLookUpStagesIndexAnalyzeResults =
            new ArrayList<>(
                defaultExplainAnalyzeGraphLookupResult.graphLookUpStagesIndexAnalyzeResults);
      } else {
        this.graphLookUpStagesIndexAnalyzeResults = new ArrayList<>();
      }
      return this;
    }

    /**
     * Sets the list of graph lookup stage index analyze results.
     *
     * @param graphLookUpStagesIndexAnalyzeResults the list of graph lookup stage index analyze
     *     results
     * @return this builder
     */
    public Builder withGraphLookUpStagesIndexAnalyzeResults(
        List<GraphLookUpStageIndexAnalyzeResult> graphLookUpStagesIndexAnalyzeResults) {
      this.graphLookUpStagesIndexAnalyzeResults =
          graphLookUpStagesIndexAnalyzeResults != null
              ? new ArrayList<>(graphLookUpStagesIndexAnalyzeResults)
              : new ArrayList<>();
      return this;
    }

    /**
     * Adds a single graph lookup stage index analyze result.
     *
     * @param graphLookUpStageIndexAnalyzeResult the graph lookup stage index analyze result to add
     * @return this builder
     */
    public Builder addGraphLookUpStageIndexAnalyzeResult(
        GraphLookUpStageIndexAnalyzeResult graphLookUpStageIndexAnalyzeResult) {
      if (graphLookUpStageIndexAnalyzeResult != null) {
        this.graphLookUpStagesIndexAnalyzeResults.add(graphLookUpStageIndexAnalyzeResult);
      }
      return this;
    }

    /**
     * Builds a new DefaultExplainAnalyzeGraphLookupResult instance.
     *
     * @return the created DefaultExplainAnalyzeGraphLookupResult
     */
    public DefaultExplainAnalyzeGraphLookupResult build() {
      return new DefaultExplainAnalyzeGraphLookupResult(graphLookUpStagesIndexAnalyzeResults);
    }
  }

  /** Default immutable implementation of {@link GraphLookUpStageIndexAnalyzeResult}. */
  public static class DefaultGraphLookUpStageIndexAnalyzeResult
      implements GraphLookUpStageIndexAnalyzeResult {

    private final ExplainAnalyzeResult.HasIndexValue indexValue;
    private final String foreignCollection;
    private final String startWith;
    private final String connectFromField;
    private final String connectToField;
    private final String asField;
    private final Integer maxDepth;
    private final String depthField;
    private final String indexName;

    /**
     * Constructs a new DefaultGraphLookUpStageIndexAnalyzeResult.
     *
     * @param indexValue the index usage value for the graph lookup stage
     * @param foreignCollection the name of the foreign collection
     * @param startWith the startWith expression
     * @param connectFromField the field whose value is used to recursively match connectToField
     * @param connectToField the target field in the foreign collection
     * @param asField the output array field name
     * @param maxDepth the optional maximum recursion depth
     * @param depthField the optional depth field name
     * @param indexName the name of the index used, if any
     */
    public DefaultGraphLookUpStageIndexAnalyzeResult(
        ExplainAnalyzeResult.HasIndexValue indexValue,
        String foreignCollection,
        String startWith,
        String connectFromField,
        String connectToField,
        String asField,
        Integer maxDepth,
        String depthField,
        String indexName) {
      this.indexValue = indexValue;
      this.foreignCollection = foreignCollection;
      this.startWith = startWith;
      this.connectFromField = connectFromField;
      this.connectToField = connectToField;
      this.asField = asField;
      this.maxDepth = maxDepth;
      this.depthField = depthField;
      this.indexName = indexName;
    }

    @Override
    public ExplainAnalyzeResult.HasIndexValue getIndexValue() {
      return indexValue;
    }

    @Override
    public String getForeignCollection() {
      return foreignCollection;
    }

    @Override
    public String getStartWith() {
      return startWith;
    }

    @Override
    public String getConnectFromField() {
      return connectFromField;
    }

    @Override
    public String getConnectToField() {
      return connectToField;
    }

    @Override
    public String getAsField() {
      return asField;
    }

    @Override
    public Integer getMaxDepth() {
      return maxDepth;
    }

    @Override
    public String getDepthField() {
      return depthField;
    }

    @Override
    public String getIndexName() {
      return indexName;
    }

    @Override
    public boolean equals(Object o) {
      if (this == o) return true;
      if (o == null || getClass() != o.getClass()) return false;
      DefaultGraphLookUpStageIndexAnalyzeResult that =
          (DefaultGraphLookUpStageIndexAnalyzeResult) o;
      return Objects.equals(indexValue, that.indexValue)
          && Objects.equals(foreignCollection, that.foreignCollection)
          && Objects.equals(startWith, that.startWith)
          && Objects.equals(connectFromField, that.connectFromField)
          && Objects.equals(connectToField, that.connectToField)
          && Objects.equals(asField, that.asField)
          && Objects.equals(maxDepth, that.maxDepth)
          && Objects.equals(depthField, that.depthField)
          && Objects.equals(indexName, that.indexName);
    }

    @Override
    public int hashCode() {
      return Objects.hash(
          indexValue,
          foreignCollection,
          startWith,
          connectFromField,
          connectToField,
          asField,
          maxDepth,
          depthField,
          indexName);
    }

    @Override
    public String toString() {
      return "DefaultGraphLookUpStageIndexAnalyzeResult{"
          + "indexValue="
          + indexValue
          + ", foreignCollection='"
          + foreignCollection
          + '\''
          + ", startWith='"
          + startWith
          + '\''
          + ", connectFromField='"
          + connectFromField
          + '\''
          + ", connectToField='"
          + connectToField
          + '\''
          + ", asField='"
          + asField
          + '\''
          + ", maxDepth="
          + maxDepth
          + ", depthField='"
          + depthField
          + '\''
          + ", indexName='"
          + indexName
          + '\''
          + '}';
    }

    /**
     * Creates a new builder for DefaultGraphLookUpStageIndexAnalyzeResult.
     *
     * @return a new builder instance
     */
    public static Builder builder() {
      return new Builder();
    }

    /** Builder for DefaultGraphLookUpStageIndexAnalyzeResult. */
    public static class Builder {

      private ExplainAnalyzeResult.HasIndexValue indexValue;
      private String foreignCollection;
      private String startWith;
      private String connectFromField;
      private String connectToField;
      private String asField;
      private Integer maxDepth;
      private String depthField;
      private String indexName;

      /** Constructs a new empty Builder. */
      public Builder() {}

      /**
       * Copies all properties from an existing DefaultGraphLookUpStageIndexAnalyzeResult instance.
       *
       * @param result the existing instance to copy from
       * @return this builder
       */
      public Builder withDefaultGraphLookUpStageIndexAnalyzeResult(
          DefaultGraphLookUpStageIndexAnalyzeResult result) {
        if (result != null) {
          this.indexValue = result.indexValue;
          this.foreignCollection = result.foreignCollection;
          this.startWith = result.startWith;
          this.connectFromField = result.connectFromField;
          this.connectToField = result.connectToField;
          this.asField = result.asField;
          this.maxDepth = result.maxDepth;
          this.depthField = result.depthField;
          this.indexName = result.indexName;
        }
        return this;
      }

      /**
       * Sets the index usage value.
       *
       * @param indexValue the index usage value
       * @return this builder
       */
      public Builder withIndexValue(ExplainAnalyzeResult.HasIndexValue indexValue) {
        this.indexValue = indexValue;
        return this;
      }

      /**
       * Sets the foreign collection name.
       *
       * @param foreignCollection the foreign collection name
       * @return this builder
       */
      public Builder withForeignCollection(String foreignCollection) {
        this.foreignCollection = foreignCollection;
        return this;
      }

      /**
       * Sets the startWith expression.
       *
       * @param startWith the startWith expression
       * @return this builder
       */
      public Builder withStartWith(String startWith) {
        this.startWith = startWith;
        return this;
      }

      /**
       * Sets the connectFromField name.
       *
       * @param connectFromField the connectFromField name
       * @return this builder
       */
      public Builder withConnectFromField(String connectFromField) {
        this.connectFromField = connectFromField;
        return this;
      }

      /**
       * Sets the connectToField name.
       *
       * @param connectToField the connectToField name
       * @return this builder
       */
      public Builder withConnectToField(String connectToField) {
        this.connectToField = connectToField;
        return this;
      }

      /**
       * Sets the output field name.
       *
       * @param asField the output field name
       * @return this builder
       */
      public Builder withAsField(String asField) {
        this.asField = asField;
        return this;
      }

      /**
       * Sets the maximum recursion depth.
       *
       * @param maxDepth the maximum recursion depth
       * @return this builder
       */
      public Builder withMaxDepth(Integer maxDepth) {
        this.maxDepth = maxDepth;
        return this;
      }

      /**
       * Sets the depth field name.
       *
       * @param depthField the depth field name
       * @return this builder
       */
      public Builder withDepthField(String depthField) {
        this.depthField = depthField;
        return this;
      }

      /**
       * Sets the index name.
       *
       * @param indexName the index name
       * @return this builder
       */
      public Builder withIndexName(String indexName) {
        this.indexName = indexName;
        return this;
      }

      /**
       * Builds a new DefaultGraphLookUpStageIndexAnalyzeResult instance.
       *
       * @return the created DefaultGraphLookUpStageIndexAnalyzeResult
       */
      public DefaultGraphLookUpStageIndexAnalyzeResult build() {
        return new DefaultGraphLookUpStageIndexAnalyzeResult(
            indexValue,
            foreignCollection,
            startWith,
            connectFromField,
            connectToField,
            asField,
            maxDepth,
            depthField,
            indexName);
      }
    }
  }
}
