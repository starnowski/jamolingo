package com.github.starnowski.jamolingo.test.utils.quarkus;

import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;
import java.time.Duration;
import java.util.Collections;
import java.util.Map;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

/**
 * Quarkus test resource lifecycle manager that starts and stops a MongoDB Atlas Local container via
 * Testcontainers. Reads the Docker image version tag from the jamolingo.test.mongo.atlas.version
 * JVM system property, defaulting to 7.0.11 (mongodb/mongodb-atlas-local:7.0.11) when unset or
 * blank.
 */
public class MongoAtlasResource implements QuarkusTestResourceLifecycleManager {

  public static final String MONGO_ATLAS_VERSION_PROPERTY = "jamolingo.test.mongo.atlas.version";
  public static final String DEFAULT_ATLAS_IMAGE_VERSION = "7.0.11";
  public static final String ATLAS_IMAGE_REPOSITORY = "mongodb/mongodb-atlas-local";

  private GenericContainer<?> mongoAtlasContainer;

  /**
   * Resolves the MongoDB Atlas Local Docker image version tag from the
   * jamolingo.test.mongo.atlas.version system property, falling back to DEFAULT_ATLAS_IMAGE_VERSION
   * (7.0.11) when unset or blank.
   *
   * @return the resolved Docker image version tag
   */
  public static String resolveAtlasImageVersion() {
    String propertyValue = System.getProperty(MONGO_ATLAS_VERSION_PROPERTY);
    if (propertyValue == null || propertyValue.isBlank()) {
      return DEFAULT_ATLAS_IMAGE_VERSION;
    }
    return propertyValue.trim();
  }

  /**
   * Resolves the full MongoDB Atlas Local Docker image name including repository and version tag
   * (for example, mongodb/mongodb-atlas-local:7.0.11).
   *
   * @return the resolved Docker image name
   */
  public static String resolveAtlasImageName() {
    return ATLAS_IMAGE_REPOSITORY + ":" + resolveAtlasImageVersion();
  }

  @Override
  public Map<String, String> start() {
    mongoAtlasContainer =
        new GenericContainer<>(resolveAtlasImageName())
            .withPrivilegedMode(true)
            .withCreateContainerCmdModifier(
                cmd -> {
                  cmd.getHostConfig().withMemory(4 * 1024 * 1024 * 1024L);
                  cmd.getHostConfig().withShmSize(2 * 1024 * 1024 * 1024L);
                })
            .withExposedPorts(27017, 27027)
            .withEnv("MONGOT_LOG_FILE", "/dev/stdout")
            .waitingFor(Wait.forListeningPort().withStartupTimeout(Duration.ofMinutes(5)));

    mongoAtlasContainer.start();
    Wait.forLogMessage(".*Starting TCP server.*", 2)
        .withStartupTimeout(Duration.ofSeconds(30))
        .waitUntilReady(mongoAtlasContainer);
    Wait.forLogMessage(".*Starting message server.*", 2)
        .withStartupTimeout(Duration.ofSeconds(30))
        .waitUntilReady(mongoAtlasContainer);
    String connectionString =
        String.format(
            "mongodb://%s:%d/?directConnection=true",
            mongoAtlasContainer.getHost(), mongoAtlasContainer.getMappedPort(27017));
    return Collections.singletonMap("quarkus.mongodb.connection-string", connectionString);
  }

  @Override
  public void stop() {
    if (mongoAtlasContainer != null) {
      mongoAtlasContainer.stop();
    }
  }
}
