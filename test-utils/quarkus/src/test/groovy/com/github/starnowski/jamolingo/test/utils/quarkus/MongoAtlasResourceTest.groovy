package com.github.starnowski.jamolingo.test.utils.quarkus

import spock.lang.Specification
import spock.lang.Unroll

class MongoAtlasResourceTest extends Specification {

    String originalAtlasVersionProperty

    def setup() {
        originalAtlasVersionProperty = System.getProperty(MongoAtlasResource.MONGO_ATLAS_VERSION_PROPERTY)
        System.clearProperty(MongoAtlasResource.MONGO_ATLAS_VERSION_PROPERTY)
    }

    def cleanup() {
        if (originalAtlasVersionProperty == null) {
            System.clearProperty(MongoAtlasResource.MONGO_ATLAS_VERSION_PROPERTY)
        } else {
            System.setProperty(MongoAtlasResource.MONGO_ATLAS_VERSION_PROPERTY, originalAtlasVersionProperty)
        }
    }

    def "should resolve default version and image name when system property is unset"() {
        expect:
        MongoAtlasResource.resolveAtlasImageVersion() == "7.0.11"
        MongoAtlasResource.resolveAtlasImageName() == "mongodb/mongodb-atlas-local:7.0.11"
    }

    @Unroll
    def "should resolve default version and image name when system property is blank ('#propertyValue')"() {
        given:
        System.setProperty(MongoAtlasResource.MONGO_ATLAS_VERSION_PROPERTY, propertyValue)

        expect:
        MongoAtlasResource.resolveAtlasImageVersion() == "7.0.11"
        MongoAtlasResource.resolveAtlasImageName() == "mongodb/mongodb-atlas-local:7.0.11"

        where:
        propertyValue << ["", "   ", "\t\n"]
    }

    @Unroll
    def "should resolve custom version '#expectedVersion' and image '#expectedImage' from system property '#propertyValue'"() {
        given:
        System.setProperty(MongoAtlasResource.MONGO_ATLAS_VERSION_PROPERTY, propertyValue)

        expect:
        MongoAtlasResource.resolveAtlasImageVersion() == expectedVersion
        MongoAtlasResource.resolveAtlasImageName() == expectedImage

        where:
        propertyValue | expectedVersion | expectedImage
        "7.0.11"      | "7.0.11"        | "mongodb/mongodb-atlas-local:7.0.11"
        "8.0.0"       | "8.0.0"         | "mongodb/mongodb-atlas-local:8.0.0"
        " 7.0.14 "    | "7.0.14"        | "mongodb/mongodb-atlas-local:7.0.14"
    }
}
