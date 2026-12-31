package com.github.starnowski.jamolingo.test.utils;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoDatabase;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bson.Document;

/** Utility class for resolving the MongoDB server version from a MongoClient instance. */
public final class MongoVersionResolver {

  private static final String ADMIN_DATABASE = "admin";
  private static final String BUILD_INFO_COMMAND = "buildInfo";
  private static final String VERSION_ARRAY_FIELD = "versionArray";
  private static final String VERSION_FIELD = "version";
  private static final Pattern VERSION_PATTERN =
      Pattern.compile("^(\\d+)\\.(\\d+)\\.(\\d+)(?:[-+.].*)?$");

  private MongoVersionResolver() {}

  /**
   * Resolves the MongoDB server version using the provided MongoClient by executing the buildInfo
   * command against the admin database.
   *
   * @param mongoClient the MongoClient connected to the MongoDB server
   * @return the resolved MongoVersion containing major, minor, and patch numbers
   * @throws NullPointerException if mongoClient is null
   * @throws IllegalStateException if the buildInfo command returns null or does not contain a valid
   *     version
   */
  public static MongoVersion resolve(MongoClient mongoClient) {
    Objects.requireNonNull(mongoClient, "mongoClient must not be null");
    MongoDatabase adminDatabase = mongoClient.getDatabase(ADMIN_DATABASE);
    if (adminDatabase == null) {
      throw new IllegalStateException("Unable to resolve MongoDB version: admin database is null");
    }
    Document buildInfo = adminDatabase.runCommand(new Document(BUILD_INFO_COMMAND, 1));
    if (buildInfo == null) {
      throw new IllegalStateException(
          "Unable to resolve MongoDB version: buildInfo command returned null");
    }
    MongoVersion fromArray = resolveFromVersionArray(buildInfo.get(VERSION_ARRAY_FIELD));
    if (fromArray != null) {
      return fromArray;
    }
    MongoVersion fromString = resolveFromVersionString(buildInfo.get(VERSION_FIELD));
    if (fromString != null) {
      return fromString;
    }
    throw new IllegalStateException(
        "Unable to resolve MongoDB version from buildInfo document: " + buildInfo.toJson());
  }

  private static MongoVersion resolveFromVersionArray(Object versionArrayObj) {
    if (!(versionArrayObj instanceof List<?> versionArray) || versionArray.size() < 3) {
      return null;
    }
    Object majorObj = versionArray.get(0);
    Object minorObj = versionArray.get(1);
    Object patchObj = versionArray.get(2);
    if (!(majorObj instanceof Number majorNum)
        || !(minorObj instanceof Number minorNum)
        || !(patchObj instanceof Number patchNum)) {
      return null;
    }
    int major = majorNum.intValue();
    int minor = minorNum.intValue();
    int patch = patchNum.intValue();
    if (major < 0 || minor < 0 || patch < 0) {
      return null;
    }
    return new MongoVersion(major, minor, patch);
  }

  private static MongoVersion resolveFromVersionString(Object versionObj) {
    if (!(versionObj instanceof String versionString)) {
      return null;
    }
    Matcher matcher = VERSION_PATTERN.matcher(versionString.trim());
    if (!matcher.matches()) {
      return null;
    }
    try {
      int major = Integer.parseInt(matcher.group(1));
      int minor = Integer.parseInt(matcher.group(2));
      int patch = Integer.parseInt(matcher.group(3));
      return new MongoVersion(major, minor, patch);
    } catch (NumberFormatException e) {
      return null;
    }
  }
}
