package com.github.starnowski.jamolingo.core.operators.expand;

import com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult;
import com.github.starnowski.jamolingo.core.operators.UsedNavigationProperty;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.bson.conversions.Bson;

/** Default immutable implementation of ExpandNestedStageResult. */
public class DefaultExpandNestedStageResult implements ExpandNestedStageResult {

  private final List<Bson> stageObjects;
  private final List<String> usedMongoDocumentProperties;
  private final List<String> writtenMongoDocumentProperties;
  private final List<String> addedMongoDocumentProperties;
  private final List<String> removedMongoDocumentProperties;
  private final boolean documentShapeRedefined;
  private final List<UsedNavigationProperty> usedNavigationProperties;
  private final List<OlingoOperatorResult> nestedOperatorResults;
  private final Map<String, List<OlingoOperatorResult>> facetOperatorResults;

  /**
   * Constructs a new DefaultExpandNestedStageResult.
   *
   * @param stageObjects the list of MongoDB aggregation pipeline stages
   * @param usedMongoDocumentProperties the list of MongoDB document properties read by this stage
   * @param writtenMongoDocumentProperties the list of MongoDB document properties written by this
   *     stage
   * @param addedMongoDocumentProperties the list of MongoDB document properties added by this stage
   * @param removedMongoDocumentProperties the list of MongoDB document properties removed by this
   *     stage
   * @param documentShapeRedefined true if the document shape is redefined, false otherwise
   * @param usedNavigationProperties the list of navigation properties referenced by this stage
   * @param nestedOperatorResults the list of nested operator results contributing to this stage
   */
  public DefaultExpandNestedStageResult(
      List<Bson> stageObjects,
      List<String> usedMongoDocumentProperties,
      List<String> writtenMongoDocumentProperties,
      List<String> addedMongoDocumentProperties,
      List<String> removedMongoDocumentProperties,
      boolean documentShapeRedefined,
      List<UsedNavigationProperty> usedNavigationProperties,
      List<OlingoOperatorResult> nestedOperatorResults) {
    this(
        stageObjects,
        usedMongoDocumentProperties,
        writtenMongoDocumentProperties,
        addedMongoDocumentProperties,
        removedMongoDocumentProperties,
        documentShapeRedefined,
        usedNavigationProperties,
        nestedOperatorResults,
        Collections.emptyMap());
  }

  /**
   * Constructs a new DefaultExpandNestedStageResult including facet operator results.
   *
   * @param stageObjects the list of MongoDB aggregation pipeline stages
   * @param usedMongoDocumentProperties the list of MongoDB document properties read by this stage
   * @param writtenMongoDocumentProperties the list of MongoDB document properties written by this
   *     stage
   * @param addedMongoDocumentProperties the list of MongoDB document properties added by this stage
   * @param removedMongoDocumentProperties the list of MongoDB document properties removed by this
   *     stage
   * @param documentShapeRedefined true if the document shape is redefined, false otherwise
   * @param usedNavigationProperties the list of navigation properties referenced by this stage
   * @param nestedOperatorResults the list of nested operator results contributing to this stage
   * @param facetOperatorResults the map of facet branch names to ordered operator results
   */
  public DefaultExpandNestedStageResult(
      List<Bson> stageObjects,
      List<String> usedMongoDocumentProperties,
      List<String> writtenMongoDocumentProperties,
      List<String> addedMongoDocumentProperties,
      List<String> removedMongoDocumentProperties,
      boolean documentShapeRedefined,
      List<UsedNavigationProperty> usedNavigationProperties,
      List<OlingoOperatorResult> nestedOperatorResults,
      Map<String, List<OlingoOperatorResult>> facetOperatorResults) {
    this.stageObjects =
        stageObjects != null
            ? Collections.unmodifiableList(new ArrayList<>(stageObjects))
            : Collections.emptyList();
    this.usedMongoDocumentProperties =
        usedMongoDocumentProperties != null
            ? Collections.unmodifiableList(new ArrayList<>(usedMongoDocumentProperties))
            : Collections.emptyList();
    this.writtenMongoDocumentProperties =
        writtenMongoDocumentProperties != null
            ? Collections.unmodifiableList(new ArrayList<>(writtenMongoDocumentProperties))
            : Collections.emptyList();
    this.addedMongoDocumentProperties =
        addedMongoDocumentProperties != null
            ? Collections.unmodifiableList(new ArrayList<>(addedMongoDocumentProperties))
            : Collections.emptyList();
    this.removedMongoDocumentProperties =
        removedMongoDocumentProperties != null
            ? Collections.unmodifiableList(new ArrayList<>(removedMongoDocumentProperties))
            : Collections.emptyList();
    this.documentShapeRedefined = documentShapeRedefined;
    this.usedNavigationProperties =
        usedNavigationProperties != null
            ? Collections.unmodifiableList(new ArrayList<>(usedNavigationProperties))
            : Collections.emptyList();
    this.nestedOperatorResults =
        nestedOperatorResults != null
            ? Collections.unmodifiableList(new ArrayList<>(nestedOperatorResults))
            : Collections.emptyList();
    this.facetOperatorResults = copyFacetOperatorResults(facetOperatorResults);
  }

  private static Map<String, List<OlingoOperatorResult>> copyFacetOperatorResults(
      Map<String, List<OlingoOperatorResult>> facetOperatorResults) {
    if (facetOperatorResults == null || facetOperatorResults.isEmpty()) {
      return Collections.emptyMap();
    }
    Map<String, List<OlingoOperatorResult>> copy = new LinkedHashMap<>();
    for (Map.Entry<String, List<OlingoOperatorResult>> entry : facetOperatorResults.entrySet()) {
      List<OlingoOperatorResult> value = entry.getValue();
      copy.put(
          entry.getKey(),
          value != null
              ? Collections.unmodifiableList(new ArrayList<>(value))
              : Collections.emptyList());
    }
    return Collections.unmodifiableMap(copy);
  }

  @Override
  public List<Bson> getStageObjects() {
    return stageObjects;
  }

  @Override
  public List<String> getUsedMongoDocumentProperties() {
    return usedMongoDocumentProperties;
  }

  @Override
  public List<String> getWrittenMongoDocumentProperties() {
    return writtenMongoDocumentProperties;
  }

  @Override
  public List<String> getAddedMongoDocumentProperties() {
    return addedMongoDocumentProperties;
  }

  @Override
  public List<String> getRemovedMongoDocumentProperties() {
    return removedMongoDocumentProperties;
  }

  @Override
  public boolean isDocumentShapeRedefined() {
    return documentShapeRedefined;
  }

  @Override
  public List<UsedNavigationProperty> getUsedNavigationProperties() {
    return usedNavigationProperties;
  }

  @Override
  public List<OlingoOperatorResult> getNestedOperatorResults() {
    return nestedOperatorResults;
  }

  @Override
  public Map<String, List<OlingoOperatorResult>> getFacetOperatorResults() {
    return facetOperatorResults;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (o == null || getClass() != o.getClass()) return false;
    DefaultExpandNestedStageResult that = (DefaultExpandNestedStageResult) o;
    return documentShapeRedefined == that.documentShapeRedefined
        && Objects.equals(stageObjects, that.stageObjects)
        && Objects.equals(usedMongoDocumentProperties, that.usedMongoDocumentProperties)
        && Objects.equals(writtenMongoDocumentProperties, that.writtenMongoDocumentProperties)
        && Objects.equals(addedMongoDocumentProperties, that.addedMongoDocumentProperties)
        && Objects.equals(removedMongoDocumentProperties, that.removedMongoDocumentProperties)
        && Objects.equals(usedNavigationProperties, that.usedNavigationProperties)
        && Objects.equals(nestedOperatorResults, that.nestedOperatorResults)
        && Objects.equals(facetOperatorResults, that.facetOperatorResults);
  }

  @Override
  public int hashCode() {
    return Objects.hash(
        stageObjects,
        usedMongoDocumentProperties,
        writtenMongoDocumentProperties,
        addedMongoDocumentProperties,
        removedMongoDocumentProperties,
        documentShapeRedefined,
        usedNavigationProperties,
        nestedOperatorResults,
        facetOperatorResults);
  }

  @Override
  public String toString() {
    return "DefaultExpandNestedStageResult{"
        + "stageObjects="
        + stageObjects
        + ", usedMongoDocumentProperties="
        + usedMongoDocumentProperties
        + ", writtenMongoDocumentProperties="
        + writtenMongoDocumentProperties
        + ", addedMongoDocumentProperties="
        + addedMongoDocumentProperties
        + ", removedMongoDocumentProperties="
        + removedMongoDocumentProperties
        + ", documentShapeRedefined="
        + documentShapeRedefined
        + ", usedNavigationProperties="
        + usedNavigationProperties
        + ", nestedOperatorResults="
        + nestedOperatorResults
        + ", facetOperatorResults="
        + facetOperatorResults
        + '}';
  }

  /**
   * Creates a new Builder for DefaultExpandNestedStageResult.
   *
   * @return a new builder instance
   */
  public static Builder builder() {
    return new Builder();
  }

  /** Builder for DefaultExpandNestedStageResult. */
  public static class Builder {
    private List<Bson> stageObjects = Collections.emptyList();
    private List<String> usedMongoDocumentProperties = Collections.emptyList();
    private List<String> writtenMongoDocumentProperties = Collections.emptyList();
    private List<String> addedMongoDocumentProperties = Collections.emptyList();
    private List<String> removedMongoDocumentProperties = Collections.emptyList();
    private boolean documentShapeRedefined = false;
    private List<UsedNavigationProperty> usedNavigationProperties = Collections.emptyList();
    private List<OlingoOperatorResult> nestedOperatorResults = Collections.emptyList();
    private Map<String, List<OlingoOperatorResult>> facetOperatorResults = Collections.emptyMap();

    /** Creates a new Builder instance. */
    public Builder() {}

    /**
     * Copies all properties from an existing DefaultExpandNestedStageResult.
     *
     * @param defaultExpandNestedStageResult the instance to copy from
     * @return this builder
     */
    public Builder withDefaultExpandNestedStageResult(
        DefaultExpandNestedStageResult defaultExpandNestedStageResult) {
      this.stageObjects = defaultExpandNestedStageResult.stageObjects;
      this.usedMongoDocumentProperties = defaultExpandNestedStageResult.usedMongoDocumentProperties;
      this.writtenMongoDocumentProperties =
          defaultExpandNestedStageResult.writtenMongoDocumentProperties;
      this.addedMongoDocumentProperties =
          defaultExpandNestedStageResult.addedMongoDocumentProperties;
      this.removedMongoDocumentProperties =
          defaultExpandNestedStageResult.removedMongoDocumentProperties;
      this.documentShapeRedefined = defaultExpandNestedStageResult.documentShapeRedefined;
      this.usedNavigationProperties = defaultExpandNestedStageResult.usedNavigationProperties;
      this.nestedOperatorResults = defaultExpandNestedStageResult.nestedOperatorResults;
      this.facetOperatorResults = defaultExpandNestedStageResult.facetOperatorResults;
      return this;
    }

    /**
     * Sets the list of MongoDB aggregation pipeline stages.
     *
     * @param stageObjects the list of stage objects
     * @return this builder
     */
    public Builder withStageObjects(List<Bson> stageObjects) {
      this.stageObjects = stageObjects;
      return this;
    }

    /**
     * Sets the list of MongoDB document properties read by this stage.
     *
     * @param usedMongoDocumentProperties the list of used document properties
     * @return this builder
     */
    public Builder withUsedMongoDocumentProperties(List<String> usedMongoDocumentProperties) {
      this.usedMongoDocumentProperties = usedMongoDocumentProperties;
      return this;
    }

    /**
     * Sets the list of MongoDB document properties written by this stage.
     *
     * @param writtenMongoDocumentProperties the list of written document properties
     * @return this builder
     */
    public Builder withWrittenMongoDocumentProperties(List<String> writtenMongoDocumentProperties) {
      this.writtenMongoDocumentProperties = writtenMongoDocumentProperties;
      return this;
    }

    /**
     * Sets the list of MongoDB document properties added by this stage.
     *
     * @param addedMongoDocumentProperties the list of added document properties
     * @return this builder
     */
    public Builder withAddedMongoDocumentProperties(List<String> addedMongoDocumentProperties) {
      this.addedMongoDocumentProperties = addedMongoDocumentProperties;
      return this;
    }

    /**
     * Sets the list of MongoDB document properties removed by this stage.
     *
     * @param removedMongoDocumentProperties the list of removed document properties
     * @return this builder
     */
    public Builder withRemovedMongoDocumentProperties(List<String> removedMongoDocumentProperties) {
      this.removedMongoDocumentProperties = removedMongoDocumentProperties;
      return this;
    }

    /**
     * Sets whether the document shape is redefined by this stage.
     *
     * @param documentShapeRedefined true if the document shape is redefined, false otherwise
     * @return this builder
     */
    public Builder withDocumentShapeRedefined(boolean documentShapeRedefined) {
      this.documentShapeRedefined = documentShapeRedefined;
      return this;
    }

    /**
     * Sets the list of navigation properties referenced by this stage.
     *
     * @param usedNavigationProperties the list of used navigation properties
     * @return this builder
     */
    public Builder withUsedNavigationProperties(
        List<UsedNavigationProperty> usedNavigationProperties) {
      this.usedNavigationProperties = usedNavigationProperties;
      return this;
    }

    /**
     * Sets the list of nested operator results contributing to this stage.
     *
     * @param nestedOperatorResults the list of nested operator results
     * @return this builder
     */
    public Builder withNestedOperatorResults(List<OlingoOperatorResult> nestedOperatorResults) {
      this.nestedOperatorResults = nestedOperatorResults;
      return this;
    }

    /**
     * Sets the map of facet branch names to ordered operator results.
     *
     * @param facetOperatorResults the map of facet operator results
     * @return this builder
     */
    public Builder withFacetOperatorResults(
        Map<String, List<OlingoOperatorResult>> facetOperatorResults) {
      this.facetOperatorResults = facetOperatorResults;
      return this;
    }

    /**
     * Builds a new DefaultExpandNestedStageResult instance.
     *
     * @return the created DefaultExpandNestedStageResult
     */
    public DefaultExpandNestedStageResult build() {
      return new DefaultExpandNestedStageResult(
          stageObjects,
          usedMongoDocumentProperties,
          writtenMongoDocumentProperties,
          addedMongoDocumentProperties,
          removedMongoDocumentProperties,
          documentShapeRedefined,
          usedNavigationProperties,
          nestedOperatorResults,
          facetOperatorResults);
    }
  }
}
