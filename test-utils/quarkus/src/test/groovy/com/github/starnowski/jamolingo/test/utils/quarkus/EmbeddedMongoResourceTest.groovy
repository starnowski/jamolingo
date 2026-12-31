package com.github.starnowski.jamolingo.test.utils.quarkus

import de.flapdoodle.embed.mongo.distribution.Version
import spock.lang.Specification
import spock.lang.Unroll

class EmbeddedMongoResourceTest extends Specification {

    def "should default to Version.Main.V6_0 when init is not called"() {
        given:
        def resource = new EmbeddedMongoResource()

        expect:
        resource.mongoVersion == Version.Main.V6_0
    }

    @Unroll
    def "should keep default Version.Main.V6_0 when initArgs is #initArgs"() {
        given:
        def resource = new EmbeddedMongoResource()

        when:
        resource.init(initArgs)

        then:
        resource.mongoVersion == Version.Main.V6_0

        where:
        initArgs << [
                null,
                [:],
                [(EmbeddedMongoResource.MONGO_VERSION_ARG): null],
                [(EmbeddedMongoResource.MONGO_VERSION_ARG): "   "],
                [otherArg: "V7_0"]
        ]
    }

    @Unroll
    def "should override MongoDB version via initArgs with '#versionArg' -> #expectedVersion"() {
        given:
        def resource = new EmbeddedMongoResource()

        when:
        resource.init([(EmbeddedMongoResource.MONGO_VERSION_ARG): versionArg])

        then:
        resource.mongoVersion == expectedVersion

        where:
        versionArg | expectedVersion
        "V6_0"     | Version.Main.V6_0
        "V7_0"     | Version.Main.V7_0
        "V8_0"     | Version.Main.V8_0
        "V6_0_2"   | Version.V6_0_2
        "6.0"      | Version.Main.V6_0
        "6.0.2"    | Version.V6_0_2
        " 7.0 "    | Version.Main.V7_0
    }

    @Unroll
    def "should throw IllegalArgumentException for invalid version '#invalidVersion'"() {
        given:
        def resource = new EmbeddedMongoResource()

        when:
        resource.init([(EmbeddedMongoResource.MONGO_VERSION_ARG): invalidVersion])

        then:
        thrown(IllegalArgumentException)

        where:
        invalidVersion << ["invalid", "V99_99_99", "99.99.99"]
    }

    @Unroll
    def "should throw IllegalArgumentException when resolveVersion receives '#invalidVersion'"() {
        when:
        EmbeddedMongoResource.resolveVersion(invalidVersion)

        then:
        thrown(IllegalArgumentException)

        where:
        invalidVersion << [null, "", "   ", "unknown"]
    }
}
