package com.github.starnowski.jamolingo.core.operators;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.bson.conversions.Bson;

/**
 * Default immutable implementation of {@link OlingoOperatorResult} intended for custom aggregation
 * pipeline enrichers, defaulting to {@link OlingoOperatorType#CUSTOM}.
 */
public class DefaultCustomOperatorResult implements OlingoOperatorResult {

  private final OlingoOperatorType operatorType;
  private final List<Bson> stageObjects;
  private final List<String> usedMongoDocumentProperties;
  private final List<String> writtenMongoDocumentProperties;
  private final List<String> addedMongoDocumentProperties;
  private final List<String> removedMongoDocumentProperties;
  private final boolean documentShapeRedefined;
  private final List<UsedNavigationProperty> usedNavigationProperties;
  private final List<OlingoOperatorResult> nestedOperatorResults;
  private final Map<String, List<OlingoOperatorResult>> facetOperatorResults;
  private final boolean replaceTargetOperatorResult;

  /**
   * Constructs a new DefaultCustomOperatorResult.
   *
   * @param operatorType the operator type (defaults to {@link OlingoOperatorType#CUSTOM} if null)
   * @param stageObjects the list of MongoDB aggregation pipeline stages
   * @param usedMongoDocumentProperties the list of MongoDB document properties read
   * @param writtenMongoDocumentProperties the list of MongoDB document properties written
   * @param addedMongoDocumentProperties the list of MongoDB document properties added
   * @param removedMongoDocumentProperties the list of MongoDB document properties removed
   * @param documentShapeRedefined true if the document shape is redefined, false otherwise
   * @param usedNavigationProperties the list of navigation properties referenced
   * @param nestedOperatorResults the ordered list of nested operator results
   * @param facetOperatorResults the map of facet branch names to ordered operator results
   */
  public DefaultCustomOperatorResult(
      OlingoOperatorType operatorType,
      List<Bson> stageObjects,
      List<String> usedMongoDocumentProperties,
      List<String> writtenMongoDocumentProperties,
      List<String> addedMongoDocumentProperties,
      List<String> removedMongoDocumentProperties,
      boolean documentShapeRedefined,
      List<UsedNavigationProperty> usedNavigationProperties,
      List<OlingoOperatorResult> nestedOperatorResults,
      Map<String, List<OlingoOperatorResult>> facetOperatorResults) {
    this(
        operatorType,
        stageObjects,
        usedMongoDocumentProperties,
        writtenMongoDocumentProperties,
        addedMongoDocumentProperties,
        removedMongoDocumentProperties,
        documentShapeRedefined,
        usedNavigationProperties,
        nestedOperatorResults,
        facetOperatorResults,
        false);
  }

  /**
   * Constructs a new DefaultCustomOperatorResult.
   *
   * @param operatorType the operator type (defaults to {@link OlingoOperatorType#CUSTOM} if null)
   * @param stageObjects the list of MongoDB aggregation pipeline stages
   * @param usedMongoDocumentProperties the list of MongoDB document properties read
   * @param writtenMongoDocumentProperties the list of MongoDB document properties written
   * @param addedMongoDocumentProperties the list of MongoDB document properties added
   * @param removedMongoDocumentProperties the list of MongoDB document properties removed
   * @param documentShapeRedefined true if the document shape is redefined, false otherwise
   * @param usedNavigationProperties the list of navigation properties referenced
   * @param nestedOperatorResults the ordered list of nested operator results
   * @param facetOperatorResults the map of facet branch names to ordered operator results
   * @param replaceTargetOperatorResult true to replace or remove the target operator result in
   *     AFTER enrichers, false to append stages
   */
  public DefaultCustomOperatorResult(
      OlingoOperatorType operatorType,
      List<Bson> stageObjects,
      List<String> usedMongoDocumentProperties,
      List<String> writtenMongoDocumentProperties,
      List<String> addedMongoDocumentProperties,
      List<String> removedMongoDocumentProperties,
      boolean documentShapeRedefined,
      List<UsedNavigationProperty> usedNavigationProperties,
      List<OlingoOperatorResult> nestedOperatorResults,
      Map<String, List<OlingoOperatorResult>> facetOperatorResults,
      boolean replaceTargetOperatorResult) {
    this.operatorType = operatorType != null ? operatorType : OlingoOperatorType.CUSTOM;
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
    this.replaceTargetOperatorResult = replaceTargetOperatorResult;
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
  public OlingoOperatorType getOperatorType() {
    return operatorType;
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
  public boolean isReplaceTargetOperatorResult() {
    return replaceTargetOperatorResult;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (o == null || getClass() != o.getClass()) return false;
    DefaultCustomOperatorResult that = (DefaultCustomOperatorResult) o;
    return documentShapeRedefined == that.documentShapeRedefined
        && replaceTargetOperatorResult == that.replaceTargetOperatorResult
        && operatorType == that.operatorType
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
        operatorType,
        stageObjects,
        usedMongoDocumentProperties,
        writtenMongoDocumentProperties,
        addedMongoDocumentProperties,
        removedMongoDocumentProperties,
        documentShapeRedefined,
        usedNavigationProperties,
        nestedOperatorResults,
        facetOperatorResults,
        replaceTargetOperatorResult);
  }

  @Override
  public String toString() {
    return "DefaultCustomOperatorResult{"
        + "operatorType="
        + operatorType
        + ", stageObjects="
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
        + ", replaceTargetOperatorResult="
        + replaceTargetOperatorResult
        + '}';
  }

  /**
   * Creates a new Builder for DefaultCustomOperatorResult.
   *
   * @return a new builder instance
   */
  public static Builder builder() {
    return new Builder();
  }

  /** Builder for DefaultCustomOperatorResult. */
  public static class Builder {

    private OlingoOperatorType operatorType = OlingoOperatorType.CUSTOM;
    private List<Bson> stageObjects = Collections.emptyList();
    private List<String> usedMongoDocumentProperties = Collections.emptyList();
    private List<String> writtenMongoDocumentProperties = Collections.emptyList();
    private List<String> addedMongoDocumentProperties = Collections.emptyList();
    private List<String> removedMongoDocumentProperties = Collections.emptyList();
    private boolean documentShapeRedefined = false;
    private List<UsedNavigationProperty> usedNavigationProperties = Collections.emptyList();
    private List<OlingoOperatorResult> nestedOperatorResults = Collections.emptyList();
    private Map<String, List<OlingoOperatorResult>> facetOperatorResults = Collections.emptyMap();
    private boolean replaceTargetOperatorResult = false;

    /** Creates a new Builder instance. */
    public Builder() {}

    /**
     * Copies all properties from an existing DefaultCustomOperatorResult.
     *
     * @param defaultCustomOperatorResult the instance to copy from
     * @return this builder
     */
    public Builder withDefaultCustomOperatorResult(
        DefaultCustomOperatorResult defaultCustomOperatorResult) {
      this.operatorType = defaultCustomOperatorResult.operatorType;
      this.stageObjects = defaultCustomOperatorResult.stageObjects;
      this.usedMongoDocumentProperties = defaultCustomOperatorResult.usedMongoDocumentProperties;
      this.writtenMongoDocumentProperties =
          defaultCustomOperatorResult.writtenMongoDocumentProperties;
      this.addedMongoDocumentProperties = defaultCustomOperatorResult.addedMongoDocumentProperties;
      this.removedMongoDocumentProperties =
          defaultCustomOperatorResult.removedMongoDocumentProperties;
      this.documentShapeRedefined = defaultCustomOperatorResult.documentShapeRedefined;
      this.usedNavigationProperties = defaultCustomOperatorResult.usedNavigationProperties;
      this.nestedOperatorResults = defaultCustomOperatorResult.nestedOperatorResults;
      this.facetOperatorResults = defaultCustomOperatorResult.facetOperatorResults;
      this.replaceTargetOperatorResult = defaultCustomOperatorResult.replaceTargetOperatorResult;
      return this;
    }

    /**
     * Sets the operator type.
     *
     * @param operatorType the operator type (defaults to {@link OlingoOperatorType#CUSTOM} if null)
     * @return this builder
     */
    public Builder withOperatorType(OlingoOperatorType operatorType) {
      this.operatorType = operatorType;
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
     * Sets the list of MongoDB document properties read by the operator.
     *
     * @param usedMongoDocumentProperties the list of used document properties
     * @return this builder
     */
    public Builder withUsedMongoDocumentProperties(List<String> usedMongoDocumentProperties) {
      this.usedMongoDocumentProperties = usedMongoDocumentProperties;
      return this;
    }

    /**
     * Sets the list of MongoDB document properties written by the operator.
     *
     * @param writtenMongoDocumentProperties the list of written document properties
     * @return this builder
     */
    public Builder withWrittenMongoDocumentProperties(List<String> writtenMongoDocumentProperties) {
      this.writtenMongoDocumentProperties = writtenMongoDocumentProperties;
      return this;
    }

    /**
     * Sets the list of MongoDB document properties added by the operator.
     *
     * @param addedMongoDocumentProperties the list of added document properties
     * @return this builder
     */
    public Builder withAddedMongoDocumentProperties(List<String> addedMongoDocumentProperties) {
      this.addedMongoDocumentProperties = addedMongoDocumentProperties;
      return this;
    }

    /**
     * Sets the list of MongoDB document properties removed by the operator.
     *
     * @param removedMongoDocumentProperties the list of removed document properties
     * @return this builder
     */
    public Builder withRemovedMongoDocumentProperties(List<String> removedMongoDocumentProperties) {
      this.removedMongoDocumentProperties = removedMongoDocumentProperties;
      return this;
    }

    /**
     * Sets whether the document shape is redefined by the operator.
     *
     * @param documentShapeRedefined true if the document shape is redefined, false otherwise
     * @return this builder
     */
    public Builder withDocumentShapeRedefined(boolean documentShapeRedefined) {
      this.documentShapeRedefined = documentShapeRedefined;
      return this;
    }

    /**
     * Sets the list of navigation properties referenced by the operator.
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
     * Sets the ordered list of nested operator results.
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
     * Sets whether an AFTER enricher returning this result should replace (or remove when stages
     * are empty) the target operator result instead of appending stages.
     *
     * @param replaceTargetOperatorResult true to replace or remove the target operator result,
     *     false to append stages
     * @return this builder
     */
    public Builder withReplaceTargetOperatorResult(boolean replaceTargetOperatorResult) {
      this.replaceTargetOperatorResult = replaceTargetOperatorResult;
      return this;
    }

    /**
     * Builds a new DefaultCustomOperatorResult instance.
     *
     * @return the created DefaultCustomOperatorResult
     */
    public DefaultCustomOperatorResult build() {
      return new DefaultCustomOperatorResult(
          operatorType,
          stageObjects,
          usedMongoDocumentProperties,
          writtenMongoDocumentProperties,
          addedMongoDocumentProperties,
          removedMongoDocumentProperties,
          documentShapeRedefined,
          usedNavigationProperties,
          nestedOperatorResults,
          facetOperatorResults,
          replaceTargetOperatorResult);
    }
  }
}
