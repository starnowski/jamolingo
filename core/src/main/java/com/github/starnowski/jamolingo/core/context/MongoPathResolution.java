package com.github.starnowski.jamolingo.core.context;

/** Represents the result of resolving an EDM property path to a MongoDB field path. */
public interface MongoPathResolution {
  /**
   * Returns the resolved MongoDB field path in dot notation.
   *
   * @return the MongoDB field path
   */
  String getMongoPath();

  /**
   * Returns the optional mapped type hint (for example, "ObjectId" or "Edm.String") associated with
   * this MongoDB path, or null if not specified.
   *
   * @return the mapped type hint, or null
   */
  default String getType() {
    return null;
  }
}
