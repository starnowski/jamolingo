package com.github.starnowski.jamolingo.core.operators.url;

/**
 * Configuration controlling whether UrlParser automatically builds navigation property $lookup (and
 * corresponding temporary $unset) stages for specific OData system query operators. All flags
 * default to false.
 */
public interface AutoNavigationLookupsStageBuilderConfig {

  /**
   * Returns whether automatic navigation property lookup stages should be built for $select.
   *
   * @return true if enabled for $select, false by default
   */
  default boolean isSelect() {
    return false;
  }

  /**
   * Returns whether automatic navigation property lookup stages should be built for $filter.
   *
   * @return true if enabled for $filter, false by default
   */
  default boolean isFilter() {
    return false;
  }

  /**
   * Returns whether automatic navigation property lookup stages should be built for $orderby.
   *
   * @return true if enabled for $orderby, false by default
   */
  default boolean isOrder() {
    return false;
  }

  /**
   * Returns whether automatic navigation property lookup stages should be built for $apply.
   *
   * @return true if enabled for $apply, false by default
   */
  default boolean isApply() {
    return false;
  }
}
