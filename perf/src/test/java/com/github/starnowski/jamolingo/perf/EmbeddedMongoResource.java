package com.github.starnowski.jamolingo.perf;

import de.flapdoodle.embed.mongo.commands.MongodArguments;
import de.flapdoodle.embed.mongo.config.Net;
import de.flapdoodle.embed.mongo.distribution.Version;
import de.flapdoodle.embed.mongo.transitions.Mongod;
import de.flapdoodle.embed.mongo.transitions.RunningMongodProcess;
import de.flapdoodle.reverse.TransitionWalker;
import de.flapdoodle.reverse.transitions.Start;
import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;
import java.util.HashMap;
import java.util.Map;

public class EmbeddedMongoResource implements QuarkusTestResourceLifecycleManager {

  private TransitionWalker.ReachedState<RunningMongodProcess> runningMongodProcess;
  public static final String TEST_DATABASE = "test_db";

  @Override
  public Map<String, String> start() {
    try {
      int port = 27018; // You can choose any available port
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
      runningMongodProcess = mongod.start(Version.Main.V6_0);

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
