package com.github.starnowski.jamolingo.test.utils.quarkus

import de.flapdoodle.embed.mongo.distribution.Version
import spock.lang.Specification
import spock.lang.Unroll

class EmbeddedMongoResourceTest extends Specification {

    String originalMongoVersionProperty

    def setup() {
        originalMongoVersionProperty = System.getProperty(EmbeddedMongoResource.MONGO_VERSION_PROPERTY)
        System.clearProperty(EmbeddedMongoResource.MONGO_VERSION_PROPERTY)
    }

    def cleanup() {
        if (originalMongoVersionProperty == null) {
            System.clearProperty(EmbeddedMongoResource.MONGO_VERSION_PROPERTY)
        } else {
            System.setProperty(EmbeddedMongoResource.MONGO_VERSION_PROPERTY, originalMongoVersionProperty)
        }
    }

    def "should default to Version.Main.V6_0 when init is not called and system property is unset"() {
        given:
        def resource = new EmbeddedMongoResource()

        expect:
        resource.mongoVersion == Version.Main.V6_0
        EmbeddedMongoResource.resolveDefaultVersion() == Version.Main.V6_0
    }

    @Unroll
    def "should default to Version.Main.V6_0 when system property is blank ('#propertyValue')"() {
        given:
        System.setProperty(EmbeddedMongoResource.MONGO_VERSION_PROPERTY, propertyValue)
        def resource = new EmbeddedMongoResource()

        expect:
        resource.mongoVersion == Version.Main.V6_0
        EmbeddedMongoResource.resolveDefaultVersion() == Version.Main.V6_0

        where:
        propertyValue << ["", "   ", "\t\n"]
    }

    @Unroll
    def "should resolve MongoDB version from system property '#propertyValue' -> #expectedVersion"() {
        given:
        System.setProperty(EmbeddedMongoResource.MONGO_VERSION_PROPERTY, propertyValue)
        def resource = new EmbeddedMongoResource()

        expect:
        resource.mongoVersion == expectedVersion
        EmbeddedMongoResource.resolveDefaultVersion() == expectedVersion

        where:
        propertyValue | expectedVersion
        "V6_0_15"     | Version.V6_0_15
        "V6_0_2"      | Version.V6_0_2
        "V6_0_27"     | Version.V6_0_27
        "V6_0"        | Version.Main.V6_0
        "V7_0"        | Version.Main.V7_0
        "V8_0"        | Version.Main.V8_0
        " V6_0_15 "   | Version.V6_0_15
        "  V7_0  "    | Version.Main.V7_0
    }

    @Unroll
    def "should throw IllegalArgumentException when system property has invalid version '#invalidProperty'"() {
        given:
        System.setProperty(EmbeddedMongoResource.MONGO_VERSION_PROPERTY, invalidProperty)
        def resource = new EmbeddedMongoResource()

        when:
        resource.mongoVersion

        then:
        thrown(IllegalArgumentException)

        where:
        invalidProperty << ["INVALID", "V6_11", "99.99.99"]
    }

    @Unroll
    def "should keep default Version.Main.V6_0 when initArgs is #initArgs and system property is unset"() {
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
    def "should use system property when initArgs does not specify mongoVersion (#initArgs)"() {
        given:
        System.setProperty(EmbeddedMongoResource.MONGO_VERSION_PROPERTY, "V6_0_15")
        def resource = new EmbeddedMongoResource()

        when:
        resource.init(initArgs)

        then:
        resource.mongoVersion == Version.V6_0_15

        where:
        initArgs << [
                null,
                [:],
                [(EmbeddedMongoResource.MONGO_VERSION_ARG): null],
                [(EmbeddedMongoResource.MONGO_VERSION_ARG): "   "],
                [otherArg: "V7_0"]
        ]
    }

    def "should prefer explicit initArgs over system property"() {
        given:
        System.setProperty(EmbeddedMongoResource.MONGO_VERSION_PROPERTY, "V6_0_15")
        def resource = new EmbeddedMongoResource()

        when:
        resource.init([(EmbeddedMongoResource.MONGO_VERSION_ARG): "V6_0_2"])

        then:
        resource.mongoVersion == Version.V6_0_2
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
        "V6_0_15"  | Version.V6_0_15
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
