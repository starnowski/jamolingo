package com.github.starnowski.jamolingo.core.operators;

import java.util.Objects;

/** Default immutable implementation of {@link CustomAggregationPipelineEnricherContext}. */
public class DefaultCustomAggregationPipelineEnricherContext
    implements CustomAggregationPipelineEnricherContext {

  private final OlingoOperatorType operatorType;
  private final CustomAggregationPipelineEnricherPosition position;

  /**
   * Constructs a new DefaultCustomAggregationPipelineEnricherContext with an unspecified position.
   *
   * @param operatorType the OData operator type for which the enricher is being executed
   */
  public DefaultCustomAggregationPipelineEnricherContext(OlingoOperatorType operatorType) {
    this(operatorType, null);
  }

  /**
   * Constructs a new DefaultCustomAggregationPipelineEnricherContext.
   *
   * @param operatorType the OData operator type for which the enricher is being executed
   * @param position the execution position relative to the target operator
   */
  public DefaultCustomAggregationPipelineEnricherContext(
      OlingoOperatorType operatorType, CustomAggregationPipelineEnricherPosition position) {
    this.operatorType = operatorType;
    this.position = position;
  }

  @Override
  public OlingoOperatorType getOperatorType() {
    return operatorType;
  }

  @Override
  public CustomAggregationPipelineEnricherPosition getPosition() {
    return position;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (o == null || getClass() != o.getClass()) return false;
    DefaultCustomAggregationPipelineEnricherContext that =
        (DefaultCustomAggregationPipelineEnricherContext) o;
    return operatorType == that.operatorType && position == that.position;
  }

  @Override
  public int hashCode() {
    return Objects.hash(operatorType, position);
  }

  @Override
  public String toString() {
    return "DefaultCustomAggregationPipelineEnricherContext{"
        + "operatorType="
        + operatorType
        + ", position="
        + position
        + '}';
  }

  /**
   * Creates a new Builder for DefaultCustomAggregationPipelineEnricherContext.
   *
   * @return a new builder instance
   */
  public static Builder builder() {
    return new Builder();
  }

  /** Builder for DefaultCustomAggregationPipelineEnricherContext. */
  public static class Builder {

    private OlingoOperatorType operatorType;
    private CustomAggregationPipelineEnricherPosition position;

    /** Creates a new Builder instance. */
    public Builder() {}

    /**
     * Copies all properties from an existing DefaultCustomAggregationPipelineEnricherContext.
     *
     * @param context the context to copy from
     * @return this builder
     */
    public Builder withDefaultCustomAggregationPipelineEnricherContext(
        DefaultCustomAggregationPipelineEnricherContext context) {
      this.operatorType = context.operatorType;
      this.position = context.position;
      return this;
    }

    /**
     * Sets the target OData operator type.
     *
     * @param operatorType the target operator type
     * @return this builder
     */
    public Builder withOperatorType(OlingoOperatorType operatorType) {
      this.operatorType = operatorType;
      return this;
    }

    /**
     * Sets the execution position relative to the target operator.
     *
     * @param position the execution position
     * @return this builder
     */
    public Builder withPosition(CustomAggregationPipelineEnricherPosition position) {
      this.position = position;
      return this;
    }

    /**
     * Builds a new DefaultCustomAggregationPipelineEnricherContext instance.
     *
     * @return the created DefaultCustomAggregationPipelineEnricherContext
     */
    public DefaultCustomAggregationPipelineEnricherContext build() {
      return new DefaultCustomAggregationPipelineEnricherContext(operatorType, position);
    }
  }
}
