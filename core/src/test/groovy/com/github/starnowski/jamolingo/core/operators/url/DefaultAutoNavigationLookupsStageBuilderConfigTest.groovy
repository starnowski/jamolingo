package com.github.starnowski.jamolingo.core.operators.url

import spock.lang.Specification
import spock.lang.Unroll

class DefaultAutoNavigationLookupsStageBuilderConfigTest extends Specification {

    def "should default all flags to false on interface default methods and default builder"() {
        given:
        def interfaceImpl = new AutoNavigationLookupsStageBuilderConfig() {}

        when:
        def defaultConfig = DefaultAutoNavigationLookupsStageBuilderConfig.builder().build()

        then:
        !interfaceImpl.isSelect()
        !interfaceImpl.isFilter()
        !interfaceImpl.isOrder()
        !interfaceImpl.isApply()

        !defaultConfig.isSelect()
        !defaultConfig.isFilter()
        !defaultConfig.isOrder()
        !defaultConfig.isApply()
    }

    @Unroll
    def "should build expected flags via constructor and builder for select=#select, filter=#filter, order=#order, apply=#apply"() {
        when:
        def viaBuilder = DefaultAutoNavigationLookupsStageBuilderConfig.builder()
                .withSelect(select)
                .withFilter(filter)
                .withOrder(order)
                .withApply(apply)
                .build()
        def viaCtor = new DefaultAutoNavigationLookupsStageBuilderConfig(select, filter, order, apply)
        def viaCopy = DefaultAutoNavigationLookupsStageBuilderConfig.builder()
                .withDefaultAutoNavigationLookupsStageBuilderConfig(viaBuilder)
                .build()

        then:
        viaBuilder.isSelect() == select
        viaBuilder.isFilter() == filter
        viaBuilder.isOrder() == order
        viaBuilder.isApply() == apply

        viaBuilder == viaCtor
        viaBuilder == viaCopy
        viaBuilder.hashCode() == viaCtor.hashCode()
        viaBuilder.hashCode() == viaCopy.hashCode()

        viaBuilder.toString().contains("select=" + select)
        viaBuilder.toString().contains("filter=" + filter)
        viaBuilder.toString().contains("order=" + order)
        viaBuilder.toString().contains("apply=" + apply)

        where:
        select | filter | order | apply
        false  | false  | false | false
        true   | false  | false | false
        false  | true   | false | false
        false  | false  | true  | false
        false  | false  | false | true
        true   | true   | true  | true
    }

    def "should differentiate instances when any single property differs in equals and hashCode"() {
        given:
        def base = DefaultAutoNavigationLookupsStageBuilderConfig.builder().build()
        def diffSelect = DefaultAutoNavigationLookupsStageBuilderConfig.builder().withSelect(true).build()
        def diffFilter = DefaultAutoNavigationLookupsStageBuilderConfig.builder().withFilter(true).build()
        def diffOrder = DefaultAutoNavigationLookupsStageBuilderConfig.builder().withOrder(true).build()
        def diffApply = DefaultAutoNavigationLookupsStageBuilderConfig.builder().withApply(true).build()

        expect:
        base == base
        base != null
        base != "not-a-config"
        base != diffSelect
        base != diffFilter
        base != diffOrder
        base != diffApply
        diffSelect != diffFilter
        diffOrder != diffApply
    }
}
