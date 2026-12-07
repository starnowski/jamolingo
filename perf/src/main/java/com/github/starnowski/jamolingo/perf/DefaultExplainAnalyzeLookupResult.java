package com.github.starnowski.jamolingo.perf;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** Default immutable implementation of {@link ExplainAnalyzeLookupResult}. */
public class DefaultExplainAnalyzeLookupResult implements ExplainAnalyzeLookupResult {

  private final List<LookUpStageIndexAnalyzeResult> lookUpStagesIndexAnalyzeResults;

  /**
   * Constructs a new DefaultExplainAnalyzeLookupResult.
   *
   * @param lookUpStagesIndexAnalyzeResults the list of lookup stage index analyze results
   */
  public DefaultExplainAnalyzeLookupResult(
      List<LookUpStageIndexAnalyzeResult> lookUpStagesIndexAnalyzeResults) {
    this.lookUpStagesIndexAnalyzeResults =
        lookUpStagesIndexAnalyzeResults != null
            ? Collections.unmodifiableList(new ArrayList<>(lookUpStagesIndexAnalyzeResults))
            : Collections.emptyList();
  }

  @Override
  public List<LookUpStageIndexAnalyzeResult> getLookUpStagesIndexAnalyzeResults() {
    return lookUpStagesIndexAnalyzeResults;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (o == null || getClass() != o.getClass()) return false;
    DefaultExplainAnalyzeLookupResult that = (DefaultExplainAnalyzeLookupResult) o;
    return Objects.equals(lookUpStagesIndexAnalyzeResults, that.lookUpStagesIndexAnalyzeResults);
  }

  @Override
  public int hashCode() {
    return Objects.hash(lookUpStagesIndexAnalyzeResults);
  }

  @Override
  public String toString() {
    return "DefaultExplainAnalyzeLookupResult{"
        + "lookUpStagesIndexAnalyzeResults="
        + lookUpStagesIndexAnalyzeResults
        + '}';
  }

  /**
   * Creates a new builder for DefaultExplainAnalyzeLookupResult.
   *
   * @return a new builder instance
   */
  public static Builder builder() {
    return new Builder();
  }

  /** Builder for DefaultExplainAnalyzeLookupResult. */
  public static class Builder {

    private List<LookUpStageIndexAnalyzeResult> lookUpStagesIndexAnalyzeResults = new ArrayList<>();

    /** Constructs a new empty Builder. */
    public Builder() {}

    /**
     * Copies all properties from an existing DefaultExplainAnalyzeLookupResult instance.
     *
     * @param defaultExplainAnalyzeLookupResult the existing instance to copy from
     * @return this builder
     */
    public Builder withDefaultExplainAnalyzeLookupResult(
        DefaultExplainAnalyzeLookupResult defaultExplainAnalyzeLookupResult) {
      if (defaultExplainAnalyzeLookupResult != null
          && defaultExplainAnalyzeLookupResult.lookUpStagesIndexAnalyzeResults != null) {
        this.lookUpStagesIndexAnalyzeResults =
            new ArrayList<>(defaultExplainAnalyzeLookupResult.lookUpStagesIndexAnalyzeResults);
      } else {
        this.lookUpStagesIndexAnalyzeResults = new ArrayList<>();
      }
      return this;
    }

    /**
     * Sets the list of lookup stage index analyze results.
     *
     * @param lookUpStagesIndexAnalyzeResults the list of lookup stage index analyze results
     * @return this builder
     */
    public Builder withLookUpStagesIndexAnalyzeResults(
        List<LookUpStageIndexAnalyzeResult> lookUpStagesIndexAnalyzeResults) {
      this.lookUpStagesIndexAnalyzeResults =
          lookUpStagesIndexAnalyzeResults != null
              ? new ArrayList<>(lookUpStagesIndexAnalyzeResults)
              : new ArrayList<>();
      return this;
    }

    /**
     * Adds a single lookup stage index analyze result.
     *
     * @param lookUpStageIndexAnalyzeResult the lookup stage index analyze result to add
     * @return this builder
     */
    public Builder addLookUpStageIndexAnalyzeResult(
        LookUpStageIndexAnalyzeResult lookUpStageIndexAnalyzeResult) {
      if (lookUpStageIndexAnalyzeResult != null) {
        this.lookUpStagesIndexAnalyzeResults.add(lookUpStageIndexAnalyzeResult);
      }
      return this;
    }

    /**
     * Builds a new DefaultExplainAnalyzeLookupResult instance.
     *
     * @return the created DefaultExplainAnalyzeLookupResult
     */
    public DefaultExplainAnalyzeLookupResult build() {
      return new DefaultExplainAnalyzeLookupResult(lookUpStagesIndexAnalyzeResults);
    }
  }

  /** Default immutable implementation of {@link LookUpStageIndexAnalyzeResult}. */
  public static class DefaultLookUpStageIndexAnalyzeResult
      implements LookUpStageIndexAnalyzeResult {

    private final ExplainAnalyzeResult.HasIndexValue indexValue;
    private final String foreignCollection;
    private final String localField;
    private final String foreignField;
    private final String asField;
    private final String strategy;
    private final String indexName;

    /**
     * Constructs a new DefaultLookUpStageIndexAnalyzeResult.
     *
     * @param indexValue the index usage value for the lookup stage
     * @param foreignCollection the name of the foreign collection
     * @param localField the local field used in the lookup
     * @param foreignField the foreign field used in the lookup
     * @param asField the output array field name
     * @param strategy the execution strategy used by MongoDB for the lookup stage
     * @param indexName the name of the index used, if any
     */
    public DefaultLookUpStageIndexAnalyzeResult(
        ExplainAnalyzeResult.HasIndexValue indexValue,
        String foreignCollection,
        String localField,
        String foreignField,
        String asField,
        String strategy,
        String indexName) {
      this.indexValue = indexValue;
      this.foreignCollection = foreignCollection;
      this.localField = localField;
      this.foreignField = foreignField;
      this.asField = asField;
      this.strategy = strategy;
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
    public String getLocalField() {
      return localField;
    }

    @Override
    public String getForeignField() {
      return foreignField;
    }

    @Override
    public String getAsField() {
      return asField;
    }

    @Override
    public String getStrategy() {
      return strategy;
    }

    @Override
    public String getIndexName() {
      return indexName;
    }

    @Override
    public boolean equals(Object o) {
      if (this == o) return true;
      if (o == null || getClass() != o.getClass()) return false;
      DefaultLookUpStageIndexAnalyzeResult that = (DefaultLookUpStageIndexAnalyzeResult) o;
      return Objects.equals(indexValue, that.indexValue)
          && Objects.equals(foreignCollection, that.foreignCollection)
          && Objects.equals(localField, that.localField)
          && Objects.equals(foreignField, that.foreignField)
          && Objects.equals(asField, that.asField)
          && Objects.equals(strategy, that.strategy)
          && Objects.equals(indexName, that.indexName);
    }

    @Override
    public int hashCode() {
      return Objects.hash(
          indexValue, foreignCollection, localField, foreignField, asField, strategy, indexName);
    }

    @Override
    public String toString() {
      return "DefaultLookUpStageIndexAnalyzeResult{"
          + "indexValue="
          + indexValue
          + ", foreignCollection='"
          + foreignCollection
          + '\''
          + ", localField='"
          + localField
          + '\''
          + ", foreignField='"
          + foreignField
          + '\''
          + ", asField='"
          + asField
          + '\''
          + ", strategy='"
          + strategy
          + '\''
          + ", indexName='"
          + indexName
          + '\''
          + '}';
    }

    /**
     * Creates a new builder for DefaultLookUpStageIndexAnalyzeResult.
     *
     * @return a new builder instance
     */
    public static Builder builder() {
      return new Builder();
    }

    /** Builder for DefaultLookUpStageIndexAnalyzeResult. */
    public static class Builder {

      private ExplainAnalyzeResult.HasIndexValue indexValue;
      private String foreignCollection;
      private String localField;
      private String foreignField;
      private String asField;
      private String strategy;
      private String indexName;

      /** Constructs a new empty Builder. */
      public Builder() {}

      /**
       * Copies all properties from an existing DefaultLookUpStageIndexAnalyzeResult instance.
       *
       * @param result the existing instance to copy from
       * @return this builder
       */
      public Builder withDefaultLookUpStageIndexAnalyzeResult(
          DefaultLookUpStageIndexAnalyzeResult result) {
        if (result != null) {
          this.indexValue = result.indexValue;
          this.foreignCollection = result.foreignCollection;
          this.localField = result.localField;
          this.foreignField = result.foreignField;
          this.asField = result.asField;
          this.strategy = result.strategy;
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
       * Sets the local field name.
       *
       * @param localField the local field name
       * @return this builder
       */
      public Builder withLocalField(String localField) {
        this.localField = localField;
        return this;
      }

      /**
       * Sets the foreign field name.
       *
       * @param foreignField the foreign field name
       * @return this builder
       */
      public Builder withForeignField(String foreignField) {
        this.foreignField = foreignField;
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
       * Sets the lookup execution strategy.
       *
       * @param strategy the execution strategy
       * @return this builder
       */
      public Builder withStrategy(String strategy) {
        this.strategy = strategy;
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
       * Builds a new DefaultLookUpStageIndexAnalyzeResult instance.
       *
       * @return the created DefaultLookUpStageIndexAnalyzeResult
       */
      public DefaultLookUpStageIndexAnalyzeResult build() {
        return new DefaultLookUpStageIndexAnalyzeResult(
            indexValue, foreignCollection, localField, foreignField, asField, strategy, indexName);
      }
    }
  }
}
