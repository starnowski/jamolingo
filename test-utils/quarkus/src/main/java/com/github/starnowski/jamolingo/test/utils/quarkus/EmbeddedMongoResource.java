package com.github.starnowski.jamolingo.test.utils.quarkus;

import de.flapdoodle.embed.mongo.commands.MongodArguments;
import de.flapdoodle.embed.mongo.config.Net;
import de.flapdoodle.embed.mongo.distribution.IFeatureAwareVersion;
import de.flapdoodle.embed.mongo.distribution.Version;
import de.flapdoodle.embed.mongo.transitions.Mongod;
import de.flapdoodle.embed.mongo.transitions.RunningMongodProcess;
import de.flapdoodle.reverse.TransitionWalker;
import de.flapdoodle.reverse.transitions.Start;
import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;
import java.util.HashMap;
import java.util.Map;

/**
 * Quarkus test resource lifecycle manager that starts and stops an embedded MongoDB instance via
 * Flapdoodle. Resolves the MongoDB version in the following precedence order:
 *
 * <p>1. Explicit mongoVersion resource argument via Quarkus ResourceArg (e.g. "V6_0_2", "6.0.2",
 * "V7_0", or "7.0"). 2. JVM system property jamolingo.test.mongo.version (resolved against
 * de.flapdoodle.embed.mongo.distribution.Version and Version.Main, e.g. "V6_0_15" or "V6_0"). 3.
 * Default Version.Main.V6_0.
 */
public class EmbeddedMongoResource implements QuarkusTestResourceLifecycleManager {

  public static final String TEST_DATABASE = "test_db";
  public static final String MONGO_VERSION_ARG = "mongoVersion";
  public static final String MONGO_VERSION_PROPERTY = "jamolingo.test.mongo.version";
  public static final String DEFAULT_MONGO_VERSION_NAME = "V6_0";
  public static final IFeatureAwareVersion DEFAULT_MONGO_VERSION = Version.Main.V6_0;

  private TransitionWalker.ReachedState<RunningMongodProcess> runningMongodProcess;
  private IFeatureAwareVersion mongoVersion;

  @Override
  public void init(Map<String, String> initArgs) {
    if (initArgs != null && initArgs.containsKey(MONGO_VERSION_ARG)) {
      String versionValue = initArgs.get(MONGO_VERSION_ARG);
      if (versionValue != null && !versionValue.isBlank()) {
        this.mongoVersion = resolveVersion(versionValue);
      }
    }
  }

  /**
   * Returns the MongoDB version configured for this resource instance. If no explicit resource
   * argument was set via init, resolves the version from the jamolingo.test.mongo.version system
   * property, falling back to Version.Main.V6_0.
   *
   * @return the configured IFeatureAwareVersion
   */
  public IFeatureAwareVersion getMongoVersion() {
    return mongoVersion != null ? mongoVersion : resolveDefaultVersion();
  }

  /**
   * Resolves the default MongoDB version from the jamolingo.test.mongo.version system property,
   * falling back to DEFAULT_MONGO_VERSION (Version.Main.V6_0) when unset or blank.
   *
   * @return the resolved IFeatureAwareVersion
   * @throws IllegalArgumentException if the system property is set to an unsupported version value
   */
  public static IFeatureAwareVersion resolveDefaultVersion() {
    String propertyValue = System.getProperty(MONGO_VERSION_PROPERTY);
    if (propertyValue == null || propertyValue.isBlank()) {
      return DEFAULT_MONGO_VERSION;
    }
    return resolveVersion(propertyValue);
  }

  /**
   * Resolves a MongoDB version string to a Flapdoodle IFeatureAwareVersion. Supports Version.Main
   * enum names (e.g. "V6_0", "V7_0"), Version enum names (e.g. "V6_0_2"), and dot-separated version
   * strings (e.g. "6.0", "6.0.2").
   *
   * @param versionValue the version string to resolve
   * @return the matching IFeatureAwareVersion
   * @throws IllegalArgumentException if versionValue is null, blank, or does not match a known
   *     Flapdoodle version
   */
  public static IFeatureAwareVersion resolveVersion(String versionValue) {
    if (versionValue == null || versionValue.isBlank()) {
      throw new IllegalArgumentException("MongoDB version value must not be null or blank");
    }
    String trimmed = versionValue.trim();
    IFeatureAwareVersion resolved = tryResolveEnumName(trimmed);
    if (resolved != null) {
      return resolved;
    }
    String normalized = "V" + trimmed.replace('.', '_');
    resolved = tryResolveEnumName(normalized);
    if (resolved != null) {
      return resolved;
    }
    throw new IllegalArgumentException("Unsupported MongoDB version: " + versionValue);
  }

  private static IFeatureAwareVersion tryResolveEnumName(String enumName) {
    for (Version.Main mainVersion : Version.Main.values()) {
      if (mainVersion.name().equals(enumName)) {
        return mainVersion;
      }
    }
    for (Version version : Version.values()) {
      if (version.name().equals(enumName)) {
        return version;
      }
    }
    return null;
  }

  @Override
  public Map<String, String> start() {
    try {
      var net =
          Net.builder()
              .isIpv6(de.flapdoodle.net.Net.localhostIsIPv6())
              .port(de.flapdoodle.net.Net.freeServerPort())
              .build();
      Mongod mongod =
          Mongod.builder()
              .net(Start.to(Net.class).initializedWith(net))
              .mongodArguments(
                  Start.to(MongodArguments.class)
                      .initializedWith(MongodArguments.defaults().withUseNoJournal(false)))
              .build();
      runningMongodProcess = mongod.start(getMongoVersion());

      Map<String, String> config = new HashMap<>();
      config.put("quarkus.mongodb.connection-string", "mongodb://localhost:" + net.getPort());
      return config;

    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }

  @Override
  public void stop() {
    if (runningMongodProcess != null) {
      runningMongodProcess.close();
    }
  }
}
