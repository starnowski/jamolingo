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
 * Flapdoodle. Uses Version.Main.V6_0 by default and supports overriding the version via the
 * mongoVersion resource argument (e.g. "V6_0_2", "6.0.2", "V7_0", or "7.0").
 */
public class EmbeddedMongoResource implements QuarkusTestResourceLifecycleManager {

  public static final String TEST_DATABASE = "test_db";
  public static final String MONGO_VERSION_ARG = "mongoVersion";
  public static final IFeatureAwareVersion DEFAULT_MONGO_VERSION = Version.Main.V6_0;

  private TransitionWalker.ReachedState<RunningMongodProcess> runningMongodProcess;
  private IFeatureAwareVersion mongoVersion = DEFAULT_MONGO_VERSION;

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
   * Returns the MongoDB version configured for this resource instance.
   *
   * @return the configured IFeatureAwareVersion
   */
  public IFeatureAwareVersion getMongoVersion() {
    return mongoVersion;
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
      int port = 27018;
      Mongod mongod =
          Mongod.builder()
              .net(
                  Start.to(Net.class)
                      .initializedWith(
                          Net.builder()
                              .port(port)
                              .isIpv6(de.flapdoodle.net.Net.localhostIsIPv6())
                              .build()))
              .mongodArguments(
                  Start.to(MongodArguments.class)
                      .initializedWith(MongodArguments.defaults().withUseNoJournal(false)))
              .build();
      runningMongodProcess = mongod.start(mongoVersion);

      Map<String, String> config = new HashMap<>();
      config.put("quarkus.mongodb.connection-string", "mongodb://localhost:" + port);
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
