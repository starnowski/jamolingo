package com.github.starnowski.jamolingo.test.utils

import spock.lang.Specification
import spock.lang.Unroll

class MongoVersionTest extends Specification {

    def "should create MongoVersion and return major, minor, and patch values"() {
        when:
        def version = new MongoVersion(7, 0, 34)

        then:
        version.major == 7
        version.minor == 0
        version.patch == 34
    }

    def "should allow zero values for version components"() {
        when:
        def version = new MongoVersion(0, 0, 0)

        then:
        version.major == 0
        version.minor == 0
        version.patch == 0
    }

    @Unroll
    def "should throw IllegalArgumentException for negative version component (#major.#minor.#patch)"() {
        when:
        new MongoVersion(major, minor, patch)

        then:
        thrown(IllegalArgumentException)

        where:
        major | minor | patch
        -1    | 0     | 0
        0     | -1    | 0
        0     | 0     | -1
        -1    | -2    | -3
    }

    def "should build MongoVersion using Builder"() {
        when:
        def version = MongoVersion.builder()
                .withMajor(6)
                .withMinor(0)
                .withPatch(27)
                .build()

        then:
        version.major == 6
        version.minor == 0
        version.patch == 27
    }

    def "should copy MongoVersion using Builder withMongoVersion"() {
        given:
        def original = new MongoVersion(8, 0, 4)

        when:
        def copy = MongoVersion.builder()
                .withMongoVersion(original)
                .build()

        then:
        copy == original
        copy.major == 8
        copy.minor == 0
        copy.patch == 4
    }

    def "should throw NullPointerException when Builder withMongoVersion is given null"() {
        when:
        MongoVersion.builder().withMongoVersion(null)

        then:
        thrown(NullPointerException)
    }

    def "should implement equals and hashCode using all properties"() {
        given:
        def v1 = new MongoVersion(6, 0, 2)
        def v2 = new MongoVersion(6, 0, 2)
        def diffMajor = new MongoVersion(7, 0, 2)
        def diffMinor = new MongoVersion(6, 1, 2)
        def diffPatch = new MongoVersion(6, 0, 3)

        expect:
        v1 == v1
        v1 == v2
        v1.hashCode() == v2.hashCode()
        v1 != diffMajor
        v1 != diffMinor
        v1 != diffPatch
        v1 != null
        v1 != "6.0.2"
    }

    def "should implement toString including all properties"() {
        given:
        def version = new MongoVersion(6, 0, 18)

        expect:
        version.toString() == "MongoVersion{major=6, minor=0, patch=18}"
    }

    @Unroll
    def "should compare #left with #right with expected sign #expectedSign"() {
        expect:
        Integer.signum(left.compareTo(right)) == expectedSign

        where:
        left                       | right                      | expectedSign
        new MongoVersion(6, 0, 2)  | new MongoVersion(6, 0, 2)  | 0
        new MongoVersion(6, 0, 2)  | new MongoVersion(6, 0, 18) | -1
        new MongoVersion(6, 0, 18) | new MongoVersion(6, 0, 2)  | 1
        new MongoVersion(6, 0, 99) | new MongoVersion(6, 1, 0)  | -1
        new MongoVersion(6, 1, 0)  | new MongoVersion(6, 0, 99) | 1
        new MongoVersion(6, 9, 9)  | new MongoVersion(7, 0, 0)  | -1
        new MongoVersion(8, 0, 0)  | new MongoVersion(7, 0, 34) | 1
    }

    def "should throw NullPointerException when compareTo is called with null"() {
        given:
        def version = new MongoVersion(7, 0, 0)

        when:
        version.compareTo(null)

        then:
        thrown(NullPointerException)
    }
}
