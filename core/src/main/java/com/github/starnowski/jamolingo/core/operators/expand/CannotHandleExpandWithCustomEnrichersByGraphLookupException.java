package com.github.starnowski.jamolingo.core.operators.expand;

/**
 * Exception thrown when an $expand operator is configured to be handled by the $graphLookup stage
 * while custom aggregation pipeline enrichers are configured for $expand processing.
 */
public class CannotHandleExpandWithCustomEnrichersByGraphLookupException extends ExpandException {

  /**
   * Constructs a new CannotHandleExpandWithCustomEnrichersByGraphLookupException with a default
   * message.
   *
   * @param edmPath the EDM navigation path
   */
  public CannotHandleExpandWithCustomEnrichersByGraphLookupException(String edmPath) {
    this(
        edmPath,
        String.format(
            "The $expand operator for navigation path '%s' cannot be handled by $graphLookup when custom aggregation pipeline enrichers are configured.",
            edmPath));
  }

  /**
   * Constructs a new CannotHandleExpandWithCustomEnrichersByGraphLookupException.
   *
   * @param edmPath the EDM navigation path
   * @param message the detail message
   */
  public CannotHandleExpandWithCustomEnrichersByGraphLookupException(
      String edmPath, String message) {
    super(edmPath, message);
  }
}
