package com.github.starnowski.jamolingo.core.operators;

/** Enumeration of supported OData operator result types. */
public enum OlingoOperatorType {
  /** Represents an OData $expand operator result. */
  EXPAND,
  /** Represents an OData $apply operator result. */
  APPLY,
  /** Represents an OData $filter operator result. */
  FILTER,
  /** Represents an OData $select operator result. */
  SELECT,
  /** Represents an OData $orderby operator result. */
  ORDERBY,
  /** Represents an OData $top operator result. */
  TOP,
  /** Represents an OData $count operator result. */
  COUNT,
  /** Represents an OData $skip operator result. */
  SKIP,
  /** Represents an OData $search operator result. */
  SEARCH,
  /** Represents stages added directly by an OData $apply item parser. */
  APPLY_ITEM,
  /** Represents stages added directly by the OData $expand parser. */
  EXPAND_NESTED_STAGE
}
