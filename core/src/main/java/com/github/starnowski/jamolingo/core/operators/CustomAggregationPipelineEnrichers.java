package com.github.starnowski.jamolingo.core.operators;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Immutable container holding ordered lists of {@link CustomAggregationPipelineEnricher} instances
 * registered to run before and after an OData operator.
 */
public class CustomAggregationPipelineEnrichers {

  /** Shared empty instance containing no enrichers. */
  public static final CustomAggregationPipelineEnrichers EMPTY =
      new CustomAggregationPipelineEnrichers(Collections.emptyList(), Collections.emptyList());

  private final List<CustomAggregationPipelineEnricher> before;
  private final List<CustomAggregationPipelineEnricher> after;

  /**
   * Constructs a new CustomAggregationPipelineEnrichers container.
   *
   * @param before the ordered list of enrichers to execute before the operator (may be null)
   * @param after the ordered list of enrichers to execute after the operator (may be null)
   * @throws IllegalArgumentException if either list contains a null enricher element
   */
  public CustomAggregationPipelineEnrichers(
      List<CustomAggregationPipelineEnricher> before,
      List<CustomAggregationPipelineEnricher> after) {
    this.before = copyEnrichers(before);
    this.after = copyEnrichers(after);
  }

  private static List<CustomAggregationPipelineEnricher> copyEnrichers(
      List<CustomAggregationPipelineEnricher> enrichers) {
    if (enrichers == null || enrichers.isEmpty()) {
      return Collections.emptyList();
    }
    List<CustomAggregationPipelineEnricher> copy = new ArrayList<>(enrichers.size());
    for (CustomAggregationPipelineEnricher enricher : enrichers) {
      if (enricher == null) {
        throw new IllegalArgumentException("CustomAggregationPipelineEnricher cannot be null");
      }
      copy.add(enricher);
    }
    return Collections.unmodifiableList(copy);
  }

  /**
   * Returns the unmodifiable list of enrichers executed before the operator.
   *
   * @return unmodifiable list of before enrichers
   */
  public List<CustomAggregationPipelineEnricher> getBefore() {
    return before;
  }

  /**
   * Returns the unmodifiable list of enrichers executed after the operator.
   *
   * @return unmodifiable list of after enrichers
   */
  public List<CustomAggregationPipelineEnricher> getAfter() {
    return after;
  }

  /**
   * Returns the unmodifiable list of enrichers for the specified execution position.
   *
   * @param position the execution position
   * @return unmodifiable list of enrichers for the given position
   * @throws IllegalArgumentException if position is null
   */
  public List<CustomAggregationPipelineEnricher> getByPosition(
      CustomAggregationPipelineEnricherPosition position) {
    if (position == null) {
      throw new IllegalArgumentException(
          "CustomAggregationPipelineEnricherPosition cannot be null");
    }
    return position == CustomAggregationPipelineEnricherPosition.BEFORE ? before : after;
  }

  /**
   * Indicates whether this container has no before and no after enrichers.
   *
   * @return true if both before and after lists are empty, false otherwise
   */
  public boolean isEmpty() {
    return before.isEmpty() && after.isEmpty();
  }

  /**
   * Merges two CustomAggregationPipelineEnrichers containers in order, concatenating their before
   * lists and their after lists.
   *
   * @param first the first container (may be null)
   * @param second the second container (may be null)
   * @return a merged immutable container, or {@link #EMPTY} if both are null or empty
   */
  public static CustomAggregationPipelineEnrichers merge(
      CustomAggregationPipelineEnrichers first, CustomAggregationPipelineEnrichers second) {
    if (first == null || first.isEmpty()) {
      return second != null && !second.isEmpty() ? second : EMPTY;
    }
    if (second == null || second.isEmpty()) {
      return first;
    }
    List<CustomAggregationPipelineEnricher> mergedBefore =
        new ArrayList<>(first.before.size() + second.before.size());
    mergedBefore.addAll(first.before);
    mergedBefore.addAll(second.before);
    List<CustomAggregationPipelineEnricher> mergedAfter =
        new ArrayList<>(first.after.size() + second.after.size());
    mergedAfter.addAll(first.after);
    mergedAfter.addAll(second.after);
    return new CustomAggregationPipelineEnrichers(mergedBefore, mergedAfter);
  }

  /**
   * Creates an unmodifiable defensive copy of an enricher map, omitting null or empty containers.
   *
   * @param source the source map (may be null)
   * @return an unmodifiable map containing only non-empty entries
   * @throws IllegalArgumentException if the source map contains a null operator type key
   */
  public static Map<OlingoOperatorType, CustomAggregationPipelineEnrichers> copyMap(
      Map<OlingoOperatorType, CustomAggregationPipelineEnrichers> source) {
    if (source == null || source.isEmpty()) {
      return Collections.emptyMap();
    }
    Map<OlingoOperatorType, CustomAggregationPipelineEnrichers> copy = new LinkedHashMap<>();
    for (Map.Entry<OlingoOperatorType, CustomAggregationPipelineEnrichers> entry :
        source.entrySet()) {
      OlingoOperatorType key = entry.getKey();
      if (key == null) {
        throw new IllegalArgumentException("OlingoOperatorType cannot be null");
      }
      CustomAggregationPipelineEnrichers value = entry.getValue();
      if (value != null && !value.isEmpty()) {
        copy.put(key, value);
      }
    }
    return copy.isEmpty() ? Collections.emptyMap() : Collections.unmodifiableMap(copy);
  }

  /**
   * Merges two enricher maps by merging containers per operator type in order.
   *
   * @param first the first map (may be null)
   * @param second the second map (may be null)
   * @return an unmodifiable map with merged non-empty entries
   * @throws IllegalArgumentException if either map contains a null operator type key
   */
  public static Map<OlingoOperatorType, CustomAggregationPipelineEnrichers> mergeMaps(
      Map<OlingoOperatorType, CustomAggregationPipelineEnrichers> first,
      Map<OlingoOperatorType, CustomAggregationPipelineEnrichers> second) {
    if ((first == null || first.isEmpty()) && (second == null || second.isEmpty())) {
      return Collections.emptyMap();
    }
    Map<OlingoOperatorType, CustomAggregationPipelineEnrichers> merged = new LinkedHashMap<>();
    if (first != null) {
      for (Map.Entry<OlingoOperatorType, CustomAggregationPipelineEnrichers> entry :
          first.entrySet()) {
        OlingoOperatorType key = entry.getKey();
        if (key == null) {
          throw new IllegalArgumentException("OlingoOperatorType cannot be null");
        }
        CustomAggregationPipelineEnrichers value = entry.getValue();
        if (value != null && !value.isEmpty()) {
          merged.put(key, value);
        }
      }
    }
    if (second != null) {
      for (Map.Entry<OlingoOperatorType, CustomAggregationPipelineEnrichers> entry :
          second.entrySet()) {
        OlingoOperatorType key = entry.getKey();
        if (key == null) {
          throw new IllegalArgumentException("OlingoOperatorType cannot be null");
        }
        CustomAggregationPipelineEnrichers value = entry.getValue();
        if (value != null && !value.isEmpty()) {
          merged.put(key, merge(merged.get(key), value));
        }
      }
    }
    return merged.isEmpty() ? Collections.emptyMap() : Collections.unmodifiableMap(merged);
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (o == null || getClass() != o.getClass()) return false;
    CustomAggregationPipelineEnrichers that = (CustomAggregationPipelineEnrichers) o;
    return Objects.equals(before, that.before) && Objects.equals(after, that.after);
  }

  @Override
  public int hashCode() {
    return Objects.hash(before, after);
  }

  @Override
  public String toString() {
    return "CustomAggregationPipelineEnrichers{" + "before=" + before + ", after=" + after + '}';
  }

  /**
   * Creates a new Builder for CustomAggregationPipelineEnrichers.
   *
   * @return a new builder instance
   */
  public static Builder builder() {
    return new Builder();
  }

  /** Builder for CustomAggregationPipelineEnrichers. */
  public static class Builder {

    private final List<CustomAggregationPipelineEnricher> before = new ArrayList<>();
    private final List<CustomAggregationPipelineEnricher> after = new ArrayList<>();

    /** Creates a new Builder instance. */
    public Builder() {}

    /**
     * Copies all enrichers from an existing CustomAggregationPipelineEnrichers container.
     *
     * @param enrichers the container to copy from
     * @return this builder
     */
    public Builder withCustomAggregationPipelineEnrichers(
        CustomAggregationPipelineEnrichers enrichers) {
      this.before.clear();
      this.after.clear();
      if (enrichers != null) {
        this.before.addAll(enrichers.before);
        this.after.addAll(enrichers.after);
      }
      return this;
    }

    /**
     * Replaces the list of enrichers to execute before the operator.
     *
     * @param before the list of before enrichers (may be null to clear)
     * @return this builder
     * @throws IllegalArgumentException if the list contains a null enricher element
     */
    public Builder withBefore(List<CustomAggregationPipelineEnricher> before) {
      List<CustomAggregationPipelineEnricher> validated = copyEnrichers(before);
      this.before.clear();
      this.before.addAll(validated);
      return this;
    }

    /**
     * Replaces the list of enrichers to execute after the operator.
     *
     * @param after the list of after enrichers (may be null to clear)
     * @return this builder
     * @throws IllegalArgumentException if the list contains a null enricher element
     */
    public Builder withAfter(List<CustomAggregationPipelineEnricher> after) {
      List<CustomAggregationPipelineEnricher> validated = copyEnrichers(after);
      this.after.clear();
      this.after.addAll(validated);
      return this;
    }

    /**
     * Appends an enricher to execute before the operator.
     *
     * @param enricher the enricher to add
     * @return this builder
     * @throws IllegalArgumentException if enricher is null
     */
    public Builder addBefore(CustomAggregationPipelineEnricher enricher) {
      if (enricher == null) {
        throw new IllegalArgumentException("CustomAggregationPipelineEnricher cannot be null");
      }
      this.before.add(enricher);
      return this;
    }

    /**
     * Appends an enricher to execute after the operator.
     *
     * @param enricher the enricher to add
     * @return this builder
     * @throws IllegalArgumentException if enricher is null
     */
    public Builder addAfter(CustomAggregationPipelineEnricher enricher) {
      if (enricher == null) {
        throw new IllegalArgumentException("CustomAggregationPipelineEnricher cannot be null");
      }
      this.after.add(enricher);
      return this;
    }

    /**
     * Appends an enricher at the specified execution position.
     *
     * @param position the execution position
     * @param enricher the enricher to add
     * @return this builder
     * @throws IllegalArgumentException if position or enricher is null
     */
    public Builder add(
        CustomAggregationPipelineEnricherPosition position,
        CustomAggregationPipelineEnricher enricher) {
      if (position == null) {
        throw new IllegalArgumentException(
            "CustomAggregationPipelineEnricherPosition cannot be null");
      }
      return position == CustomAggregationPipelineEnricherPosition.BEFORE
          ? addBefore(enricher)
          : addAfter(enricher);
    }

    /**
     * Builds a new CustomAggregationPipelineEnrichers instance.
     *
     * @return the created CustomAggregationPipelineEnrichers
     */
    public CustomAggregationPipelineEnrichers build() {
      return new CustomAggregationPipelineEnrichers(before, after);
    }
  }
}
