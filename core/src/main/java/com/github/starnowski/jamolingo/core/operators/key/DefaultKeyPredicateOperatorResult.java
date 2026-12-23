package com.github.starnowski.jamolingo.core.operators.key;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.bson.conversions.Bson;

/** Default immutable implementation of {@link KeyPredicateOperatorResult}. */
public class DefaultKeyPredicateOperatorResult implements KeyPredicateOperatorResult {

  private static final DefaultKeyPredicateOperatorResult EMPTY =
      new DefaultKeyPredicateOperatorResult(null, null, Collections.emptyList());

  private final Bson queryObject;
  private final Bson stageObject;
  private final List<Bson> stageObjects;
  private final List<String> usedMongoDocumentProperties;

  /**
   * Constructs a new DefaultKeyPredicateOperatorResult.
   *
   * @param queryObject the raw MongoDB filter query document, or null when empty
   * @param stageObject the MongoDB $match stage document, or null when empty
   * @param usedMongoDocumentProperties the ordered list of MongoDB field paths referenced by the
   *     key predicates
   */
  public DefaultKeyPredicateOperatorResult(
      Bson queryObject, Bson stageObject, List<String> usedMongoDocumentProperties) {
    this.queryObject = queryObject;
    this.stageObject = stageObject;
    this.stageObjects =
        stageObject != null ? Collections.singletonList(stageObject) : Collections.emptyList();
    this.usedMongoDocumentProperties =
        usedMongoDocumentProperties != null
            ? Collections.unmodifiableList(new ArrayList<>(usedMongoDocumentProperties))
            : Collections.emptyList();
  }

  /**
   * Returns an empty DefaultKeyPredicateOperatorResult with no filter or stages.
   *
   * @return an empty result instance
   */
  public static DefaultKeyPredicateOperatorResult empty() {
    return EMPTY;
  }

  @Override
  public Bson getQueryObject() {
    return queryObject;
  }

  @Override
  public Bson getStageObject() {
    return stageObject;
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
    return Collections.emptyList();
  }

  @Override
  public List<String> getAddedMongoDocumentProperties() {
    return Collections.emptyList();
  }

  @Override
  public List<String> getRemovedMongoDocumentProperties() {
    return Collections.emptyList();
  }

  @Override
  public boolean isDocumentShapeRedefined() {
    return false;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (o == null || getClass() != o.getClass()) return false;
    DefaultKeyPredicateOperatorResult that = (DefaultKeyPredicateOperatorResult) o;
    return Objects.equals(queryObject, that.queryObject)
        && Objects.equals(stageObject, that.stageObject)
        && Objects.equals(stageObjects, that.stageObjects)
        && Objects.equals(usedMongoDocumentProperties, that.usedMongoDocumentProperties);
  }

  @Override
  public int hashCode() {
    return Objects.hash(queryObject, stageObject, stageObjects, usedMongoDocumentProperties);
  }

  @Override
  public String toString() {
    return "DefaultKeyPredicateOperatorResult{"
        + "queryObject="
        + queryObject
        + ", stageObject="
        + stageObject
        + ", stageObjects="
        + stageObjects
        + ", usedMongoDocumentProperties="
        + usedMongoDocumentProperties
        + '}';
  }

  /**
   * Creates a new Builder for DefaultKeyPredicateOperatorResult.
   *
   * @return a new builder instance
   */
  public static Builder builder() {
    return new Builder();
  }

  /** Builder for DefaultKeyPredicateOperatorResult. */
  public static class Builder {

    private Bson queryObject;
    private Bson stageObject;
    private List<String> usedMongoDocumentProperties = Collections.emptyList();

    /** Creates a new Builder instance. */
    public Builder() {}

    /**
     * Copies all properties from an existing DefaultKeyPredicateOperatorResult.
     *
     * @param result the existing result to copy from
     * @return this builder
     */
    public Builder withDefaultKeyPredicateOperatorResult(DefaultKeyPredicateOperatorResult result) {
      this.queryObject = result.queryObject;
      this.stageObject = result.stageObject;
      this.usedMongoDocumentProperties = new ArrayList<>(result.usedMongoDocumentProperties);
      return this;
    }

    /**
     * Sets the raw MongoDB filter query document.
     *
     * @param queryObject the MongoDB query document
     * @return this builder
     */
    public Builder withQueryObject(Bson queryObject) {
      this.queryObject = queryObject;
      return this;
    }

    /**
     * Sets the MongoDB $match aggregation stage document.
     *
     * @param stageObject the MongoDB $match stage document
     * @return this builder
     */
    public Builder withStageObject(Bson stageObject) {
      this.stageObject = stageObject;
      return this;
    }

    /**
     * Sets the MongoDB document properties referenced by the key predicates.
     *
     * @param usedMongoDocumentProperties collection of MongoDB field paths
     * @return this builder
     */
    public Builder withUsedMongoDocumentProperties(Collection<String> usedMongoDocumentProperties) {
      this.usedMongoDocumentProperties =
          usedMongoDocumentProperties != null
              ? new ArrayList<>(usedMongoDocumentProperties)
              : Collections.emptyList();
      return this;
    }

    /**
     * Builds the DefaultKeyPredicateOperatorResult.
     *
     * @return the new immutable result instance
     */
    public DefaultKeyPredicateOperatorResult build() {
      return new DefaultKeyPredicateOperatorResult(
          queryObject, stageObject, usedMongoDocumentProperties);
    }
  }
}
