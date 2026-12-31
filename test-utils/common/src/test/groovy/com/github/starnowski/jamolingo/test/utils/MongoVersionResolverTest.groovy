package com.github.starnowski.jamolingo.test.utils

import com.mongodb.client.MongoClient
import com.mongodb.client.MongoDatabase
import org.bson.Document
import spock.lang.Specification
import spock.lang.Unroll

class MongoVersionResolverTest extends Specification {

    @Unroll
    def "should resolve MongoVersion #expectedMajor.#expectedMinor.#expectedPatch from versionArray #versionArray"() {
        given:
        def mongoClient = Mock(MongoClient)
        def adminDatabase = Mock(MongoDatabase)
        def buildInfo = new Document("versionArray", versionArray)

        when:
        def version = MongoVersionResolver.resolve(mongoClient)

        then:
        1 * mongoClient.getDatabase("admin") >> adminDatabase
        1 * adminDatabase.runCommand(new Document("buildInfo", 1)) >> buildInfo
        version == new MongoVersion(expectedMajor, expectedMinor, expectedPatch)

        where:
        versionArray      | expectedMajor | expectedMinor | expectedPatch
        [6, 0, 2, 0]      | 6             | 0             | 2
        [7, 0, 34, 0]     | 7             | 0             | 34
        [8, 0, 0, -100]   | 8             | 0             | 0
        [5, 0, 15]        | 5             | 0             | 15
        [7L, 2L, 10L, 0L] | 7             | 2             | 10
    }

    @Unroll
    def "should resolve MongoVersion #expectedMajor.#expectedMinor.#expectedPatch from version string '#versionString' when versionArray is absent"() {
        given:
        def mongoClient = Mock(MongoClient)
        def adminDatabase = Mock(MongoDatabase)
        def buildInfo = new Document("version", versionString)

        when:
        def version = MongoVersionResolver.resolve(mongoClient)

        then:
        1 * mongoClient.getDatabase("admin") >> adminDatabase
        1 * adminDatabase.runCommand(new Document("buildInfo", 1)) >> buildInfo
        version == new MongoVersion(expectedMajor, expectedMinor, expectedPatch)

        where:
        versionString       | expectedMajor | expectedMinor | expectedPatch
        "6.0.2"             | 6             | 0             | 2
        "7.0.34"            | 7             | 0             | 34
        "8.0.0-rc1"         | 8             | 0             | 0
        "7.0.12-enterprise" | 7             | 0             | 12
        " 6.0.18+build.1 "  | 6             | 0             | 18
        "6.0.2.0"           | 6             | 0             | 2
    }

    def "should prefer versionArray when both versionArray and version string are present"() {
        given:
        def mongoClient = Mock(MongoClient)
        def adminDatabase = Mock(MongoDatabase)
        def buildInfo = new Document("versionArray", [7, 0, 34, 0])
                .append("version", "7.0.34")

        when:
        def version = MongoVersionResolver.resolve(mongoClient)

        then:
        1 * mongoClient.getDatabase("admin") >> adminDatabase
        1 * adminDatabase.runCommand(new Document("buildInfo", 1)) >> buildInfo
        version == new MongoVersion(7, 0, 34)
    }

    @Unroll
    def "should fall back to version string when versionArray is invalid (#invalidVersionArray)"() {
        given:
        def mongoClient = Mock(MongoClient)
        def adminDatabase = Mock(MongoDatabase)
        def buildInfo = new Document("versionArray", invalidVersionArray)
                .append("version", "6.0.27")

        when:
        def version = MongoVersionResolver.resolve(mongoClient)

        then:
        1 * mongoClient.getDatabase("admin") >> adminDatabase
        1 * adminDatabase.runCommand(new Document("buildInfo", 1)) >> buildInfo
        version == new MongoVersion(6, 0, 27)

        where:
        invalidVersionArray << [
                [],
                [6, 0],
                ["6", "0", "2"],
                [6, null, 2],
                [-1, 0, 2],
                "not-a-list"
        ]
    }

    def "should throw NullPointerException when mongoClient is null"() {
        when:
        MongoVersionResolver.resolve(null)

        then:
        thrown(NullPointerException)
    }

    def "should throw IllegalStateException when admin database is null"() {
        given:
        def mongoClient = Mock(MongoClient)

        when:
        MongoVersionResolver.resolve(mongoClient)

        then:
        1 * mongoClient.getDatabase("admin") >> null
        thrown(IllegalStateException)
    }

    def "should throw IllegalStateException when buildInfo command returns null"() {
        given:
        def mongoClient = Mock(MongoClient)
        def adminDatabase = Mock(MongoDatabase)

        when:
        MongoVersionResolver.resolve(mongoClient)

        then:
        1 * mongoClient.getDatabase("admin") >> adminDatabase
        1 * adminDatabase.runCommand(new Document("buildInfo", 1)) >> null
        thrown(IllegalStateException)
    }

    @Unroll
    def "should throw IllegalStateException when buildInfo has no resolvable version (#buildInfo)"() {
        given:
        def mongoClient = Mock(MongoClient)
        def adminDatabase = Mock(MongoDatabase)

        when:
        MongoVersionResolver.resolve(mongoClient)

        then:
        1 * mongoClient.getDatabase("admin") >> adminDatabase
        1 * adminDatabase.runCommand(new Document("buildInfo", 1)) >> buildInfo
        thrown(IllegalStateException)

        where:
        buildInfo << [
                new Document(),
                new Document("version", ""),
                new Document("version", "invalid"),
                new Document("version", "6.0"),
                new Document("version", "99999999999999999999.0.0"),
                new Document("version", 12345),
                new Document("versionArray", [6, 0])
        ]
    }
}
