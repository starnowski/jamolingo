package com.github.starnowski.jamolingo.core.operators;

import com.github.starnowski.jamolingo.core.api.EdmMongoContextFacade;
import com.github.starnowski.jamolingo.core.operators.url.UrlParserMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.bson.conversions.Bson;

/** Default immutable implementation of {@link CustomAggregationPipelineEnricherContext}. */
public class DefaultCustomAggregationPipelineEnricherContext
    implements CustomAggregationPipelineEnricherContext {

  private final OlingoOperatorType operatorType;
  private final CustomAggregationPipelineEnricherPosition position;
  private final List<Bson> currentStages;
  private final List<OlingoOperatorResult> precedingOperatorResults;
  private final OlingoOperatorResult currentOperatorResult;
  private final UrlParserMode urlParserMode;
  private final EdmMongoContextFacade edmMongoContextFacade;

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
    this(
        operatorType, position, Collections.emptyList(), Collections.emptyList(), null, null, null);
  }

  /**
   * Constructs a new DefaultCustomAggregationPipelineEnricherContext with full pipeline execution
   * state.
   *
   * @param operatorType the OData operator type for which the enricher is being executed
   * @param position the execution position relative to the target operator
   * @param currentStages the snapshot of MongoDB stages already added to the current pipeline scope
   * @param precedingOperatorResults the snapshot of operator results already produced in the
   *     current pipeline scope
   * @param currentOperatorResult the target operator result for AFTER enrichers, or null
   * @param urlParserMode the active URL parser mode, or null
   * @param edmMongoContextFacade the active EDM-to-Mongo mapping facade, or null
   */
  public DefaultCustomAggregationPipelineEnricherContext(
      OlingoOperatorType operatorType,
      CustomAggregationPipelineEnricherPosition position,
      List<Bson> currentStages,
      List<OlingoOperatorResult> precedingOperatorResults,
      OlingoOperatorResult currentOperatorResult,
      UrlParserMode urlParserMode,
      EdmMongoContextFacade edmMongoContextFacade) {
    this.operatorType = operatorType;
    this.position = position;
    this.currentStages =
        currentStages != null
            ? Collections.unmodifiableList(new ArrayList<>(currentStages))
            : Collections.emptyList();
    this.precedingOperatorResults =
        precedingOperatorResults != null
            ? Collections.unmodifiableList(new ArrayList<>(precedingOperatorResults))
            : Collections.emptyList();
    this.currentOperatorResult = currentOperatorResult;
    this.urlParserMode = urlParserMode;
    this.edmMongoContextFacade = edmMongoContextFacade;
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
  public List<Bson> getCurrentStages() {
    return currentStages;
  }

  @Override
  public List<OlingoOperatorResult> getPrecedingOperatorResults() {
    return precedingOperatorResults;
  }

  @Override
  public Optional<OlingoOperatorResult> getCurrentOperatorResult() {
    return Optional.ofNullable(currentOperatorResult);
  }

  @Override
  public Optional<UrlParserMode> getUrlParserMode() {
    return Optional.ofNullable(urlParserMode);
  }

  @Override
  public Optional<EdmMongoContextFacade> getEdmMongoContextFacade() {
    return Optional.ofNullable(edmMongoContextFacade);
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (o == null || getClass() != o.getClass()) return false;
    DefaultCustomAggregationPipelineEnricherContext that =
        (DefaultCustomAggregationPipelineEnricherContext) o;
    return operatorType == that.operatorType
        && position == that.position
        && Objects.equals(currentStages, that.currentStages)
        && Objects.equals(precedingOperatorResults, that.precedingOperatorResults)
        && Objects.equals(currentOperatorResult, that.currentOperatorResult)
        && urlParserMode == that.urlParserMode
        && Objects.equals(edmMongoContextFacade, that.edmMongoContextFacade);
  }

  @Override
  public int hashCode() {
    return Objects.hash(
        operatorType,
        position,
        currentStages,
        precedingOperatorResults,
        currentOperatorResult,
        urlParserMode,
        edmMongoContextFacade);
  }

  @Override
  public String toString() {
    return "DefaultCustomAggregationPipelineEnricherContext{"
        + "operatorType="
        + operatorType
        + ", position="
        + position
        + ", currentStages="
        + currentStages
        + ", precedingOperatorResults="
        + precedingOperatorResults
        + ", currentOperatorResult="
        + currentOperatorResult
        + ", urlParserMode="
        + urlParserMode
        + ", edmMongoContextFacade="
        + edmMongoContextFacade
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
    private List<Bson> currentStages = Collections.emptyList();
    private List<OlingoOperatorResult> precedingOperatorResults = Collections.emptyList();
    private OlingoOperatorResult currentOperatorResult;
    private UrlParserMode urlParserMode;
    private EdmMongoContextFacade edmMongoContextFacade;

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
      this.currentStages = context.currentStages;
      this.precedingOperatorResults = context.precedingOperatorResults;
      this.currentOperatorResult = context.currentOperatorResult;
      this.urlParserMode = context.urlParserMode;
      this.edmMongoContextFacade = context.edmMongoContextFacade;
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
     * Sets the snapshot of MongoDB stages already added to the current pipeline scope.
     *
     * @param currentStages the list of current stages
     * @return this builder
     */
    public Builder withCurrentStages(List<Bson> currentStages) {
      this.currentStages = currentStages;
      return this;
    }

    /**
     * Sets the snapshot of operator results already produced in the current pipeline scope.
     *
     * @param precedingOperatorResults the list of preceding operator results
     * @return this builder
     */
    public Builder withPrecedingOperatorResults(
        List<OlingoOperatorResult> precedingOperatorResults) {
      this.precedingOperatorResults = precedingOperatorResults;
      return this;
    }

    /**
     * Sets the target operator result for AFTER enrichers.
     *
     * @param currentOperatorResult the target operator result, or null
     * @return this builder
     */
    public Builder withCurrentOperatorResult(OlingoOperatorResult currentOperatorResult) {
      this.currentOperatorResult = currentOperatorResult;
      return this;
    }

    /**
     * Sets the active URL parser mode.
     *
     * @param urlParserMode the active URL parser mode, or null
     * @return this builder
     */
    public Builder withUrlParserMode(UrlParserMode urlParserMode) {
      this.urlParserMode = urlParserMode;
      return this;
    }

    /**
     * Sets the active EDM-to-Mongo mapping facade.
     *
     * @param edmMongoContextFacade the active EDM-to-Mongo mapping facade, or null
     * @return this builder
     */
    public Builder withEdmMongoContextFacade(EdmMongoContextFacade edmMongoContextFacade) {
      this.edmMongoContextFacade = edmMongoContextFacade;
      return this;
    }

    /**
     * Builds a new DefaultCustomAggregationPipelineEnricherContext instance.
     *
     * @return the created DefaultCustomAggregationPipelineEnricherContext
     */
    public DefaultCustomAggregationPipelineEnricherContext build() {
      return new DefaultCustomAggregationPipelineEnricherContext(
          operatorType,
          position,
          currentStages,
          precedingOperatorResults,
          currentOperatorResult,
          urlParserMode,
          edmMongoContextFacade);
    }
  }
}
