package com.github.starnowski.jamolingo.core.operators.url;

import java.util.Objects;

/** Default immutable implementation of {@link AutoNavigationLookupsStageBuilderConfig}. */
public class DefaultAutoNavigationLookupsStageBuilderConfig
    implements AutoNavigationLookupsStageBuilderConfig {

  private final boolean select;
  private final boolean filter;
  private final boolean order;
  private final boolean apply;

  /**
   * Constructs a new DefaultAutoNavigationLookupsStageBuilderConfig.
   *
   * @param select whether automatic navigation property lookup stages are enabled for $select
   * @param filter whether automatic navigation property lookup stages are enabled for $filter
   * @param order whether automatic navigation property lookup stages are enabled for $orderby
   * @param apply whether automatic navigation property lookup stages are enabled for $apply
   */
  public DefaultAutoNavigationLookupsStageBuilderConfig(
      boolean select, boolean filter, boolean order, boolean apply) {
    this.select = select;
    this.filter = filter;
    this.order = order;
    this.apply = apply;
  }

  @Override
  public boolean isSelect() {
    return select;
  }

  @Override
  public boolean isFilter() {
    return filter;
  }

  @Override
  public boolean isOrder() {
    return order;
  }

  @Override
  public boolean isApply() {
    return apply;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (o == null || getClass() != o.getClass()) return false;
    DefaultAutoNavigationLookupsStageBuilderConfig that =
        (DefaultAutoNavigationLookupsStageBuilderConfig) o;
    return select == that.select
        && filter == that.filter
        && order == that.order
        && apply == that.apply;
  }

  @Override
  public int hashCode() {
    return Objects.hash(select, filter, order, apply);
  }

  @Override
  public String toString() {
    return "DefaultAutoNavigationLookupsStageBuilderConfig{"
        + "select="
        + select
        + ", filter="
        + filter
        + ", order="
        + order
        + ", apply="
        + apply
        + '}';
  }

  /**
   * Creates a new Builder for DefaultAutoNavigationLookupsStageBuilderConfig.
   *
   * @return a new builder instance
   */
  public static Builder builder() {
    return new Builder();
  }

  /** Builder for DefaultAutoNavigationLookupsStageBuilderConfig. */
  public static class Builder {

    private boolean select;
    private boolean filter;
    private boolean order;
    private boolean apply;

    /** Creates a new Builder instance with all flags defaulting to false. */
    public Builder() {}

    /**
     * Copies all properties from an existing DefaultAutoNavigationLookupsStageBuilderConfig.
     *
     * @param config the configuration to copy from
     * @return this builder
     */
    public Builder withDefaultAutoNavigationLookupsStageBuilderConfig(
        DefaultAutoNavigationLookupsStageBuilderConfig config) {
      this.select = config.select;
      this.filter = config.filter;
      this.order = config.order;
      this.apply = config.apply;
      return this;
    }

    /**
     * Sets whether automatic navigation property lookup stages are enabled for $select.
     *
     * @param select true to enable for $select, false otherwise
     * @return this builder
     */
    public Builder withSelect(boolean select) {
      this.select = select;
      return this;
    }

    /**
     * Sets whether automatic navigation property lookup stages are enabled for $filter.
     *
     * @param filter true to enable for $filter, false otherwise
     * @return this builder
     */
    public Builder withFilter(boolean filter) {
      this.filter = filter;
      return this;
    }

    /**
     * Sets whether automatic navigation property lookup stages are enabled for $orderby.
     *
     * @param order true to enable for $orderby, false otherwise
     * @return this builder
     */
    public Builder withOrder(boolean order) {
      this.order = order;
      return this;
    }

    /**
     * Sets whether automatic navigation property lookup stages are enabled for $apply.
     *
     * @param apply true to enable for $apply, false otherwise
     * @return this builder
     */
    public Builder withApply(boolean apply) {
      this.apply = apply;
      return this;
    }

    /**
     * Builds a new DefaultAutoNavigationLookupsStageBuilderConfig instance.
     *
     * @return the created DefaultAutoNavigationLookupsStageBuilderConfig
     */
    public DefaultAutoNavigationLookupsStageBuilderConfig build() {
      return new DefaultAutoNavigationLookupsStageBuilderConfig(select, filter, order, apply);
    }
  }
}
