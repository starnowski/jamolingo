package com.github.starnowski.jamolingo.test.utils;

import java.util.Objects;

/** Represents a MongoDB server version consisting of major, minor, and patch numbers. */
public final class MongoVersion implements Comparable<MongoVersion> {

  private final int major;
  private final int minor;
  private final int patch;

  /**
   * Creates a new MongoVersion instance.
   *
   * @param major the major version number (must be non-negative)
   * @param minor the minor version number (must be non-negative)
   * @param patch the patch version number (must be non-negative)
   * @throws IllegalArgumentException if any version component is negative
   */
  public MongoVersion(int major, int minor, int patch) {
    if (major < 0 || minor < 0 || patch < 0) {
      throw new IllegalArgumentException(
          "Version components must be non-negative, got: " + major + "." + minor + "." + patch);
    }
    this.major = major;
    this.minor = minor;
    this.patch = patch;
  }

  /**
   * Returns the major version number.
   *
   * @return the major version number
   */
  public int getMajor() {
    return major;
  }

  /**
   * Returns the minor version number.
   *
   * @return the minor version number
   */
  public int getMinor() {
    return minor;
  }

  /**
   * Returns the patch version number.
   *
   * @return the patch version number
   */
  public int getPatch() {
    return patch;
  }

  @Override
  public int compareTo(MongoVersion other) {
    Objects.requireNonNull(other, "other must not be null");
    int majorComparison = Integer.compare(this.major, other.major);
    if (majorComparison != 0) {
      return majorComparison;
    }
    int minorComparison = Integer.compare(this.minor, other.minor);
    if (minorComparison != 0) {
      return minorComparison;
    }
    return Integer.compare(this.patch, other.patch);
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (o == null || getClass() != o.getClass()) return false;
    MongoVersion that = (MongoVersion) o;
    return major == that.major && minor == that.minor && patch == that.patch;
  }

  @Override
  public int hashCode() {
    return Objects.hash(major, minor, patch);
  }

  @Override
  public String toString() {
    return "MongoVersion{" + "major=" + major + ", minor=" + minor + ", patch=" + patch + '}';
  }

  /**
   * Creates a new builder for MongoVersion.
   *
   * @return a new Builder instance
   */
  public static Builder builder() {
    return new Builder();
  }

  /** Builder for creating MongoVersion instances. */
  public static class Builder {

    private int major;
    private int minor;
    private int patch;

    /** Creates a new Builder instance. */
    public Builder() {}

    /**
     * Copies all version components from an existing MongoVersion instance.
     *
     * @param mongoVersion the source MongoVersion instance
     * @return this builder
     */
    public Builder withMongoVersion(MongoVersion mongoVersion) {
      Objects.requireNonNull(mongoVersion, "mongoVersion must not be null");
      this.major = mongoVersion.major;
      this.minor = mongoVersion.minor;
      this.patch = mongoVersion.patch;
      return this;
    }

    /**
     * Sets the major version number.
     *
     * @param major the major version number
     * @return this builder
     */
    public Builder withMajor(int major) {
      this.major = major;
      return this;
    }

    /**
     * Sets the minor version number.
     *
     * @param minor the minor version number
     * @return this builder
     */
    public Builder withMinor(int minor) {
      this.minor = minor;
      return this;
    }

    /**
     * Sets the patch version number.
     *
     * @param patch the patch version number
     * @return this builder
     */
    public Builder withPatch(int patch) {
      this.patch = patch;
      return this;
    }

    /**
     * Builds a new MongoVersion instance with the configured values.
     *
     * @return the constructed MongoVersion
     */
    public MongoVersion build() {
      return new MongoVersion(major, minor, patch);
    }
  }
}
