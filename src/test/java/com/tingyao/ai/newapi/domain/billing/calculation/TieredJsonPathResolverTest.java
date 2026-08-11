package com.tingyao.ai.newapi.domain.billing.calculation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TieredJsonPathResolverTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final TieredJsonPathResolver resolver = new TieredJsonPathResolver();

    @Test
    void resolvesEscapedKeysWildcardAndArrayProjection() throws Exception {
        JsonNode root = objectMapper.readTree("""
                {"meta.data":"fast","settings":{"rate":3,"mode":"x"},
                "items":[{"name":"a"},{"name":"b"}]}
                """);

        assertThat(resolver.resolve(root, "meta\\.data").asText()).isEqualTo("fast");
        assertThat(resolver.resolve(root, "settings.ra*").asInt()).isEqualTo(3);
        assertThat(resolver.resolve(root, "items.name").toString()).isEqualTo("[\"a\",\"b\"]");
    }

    @Test
    void resolvesFirstAndAllArrayQueries() throws Exception {
        JsonNode root = objectMapper.readTree("""
                {"items":[{"type":"fast-one","price":2},{"type":"slow","price":5},
                {"type":"fast-two","price":7}],
                "friends":[{"name":"a","nets":["ig","fb"]},{"name":"b","nets":["ig"]}]}
                """);

        assertThat(resolver.resolve(root, "items.#(type%\"fast*\").price").asInt()).isEqualTo(2);
        assertThat(resolver.resolve(root, "items.#(price>=5)#.type").toString())
                .isEqualTo("[\"slow\",\"fast-two\"]");
        assertThat(resolver.resolve(root, "friends.#(nets.#(==\"fb\"))#.name").toString())
                .isEqualTo("[\"a\"]");
    }

    @Test
    void pipeProcessesCompletedQueryResultInsteadOfProjectingEachItem() throws Exception {
        JsonNode root = objectMapper.readTree("""
                {"items":[{"type":"fast","price":2},{"type":"fast","price":7}]}
                """);

        assertThat(resolver.resolve(root, "items.#(type==\"fast\")#.price").toString())
                .isEqualTo("[2,7]");
        assertThat(resolver.resolve(root, "items.#(type==\"fast\")#|0.price").asInt())
                .isEqualTo(2);
        assertThat(resolver.resolve(root, "items.#(type==\"fast\")#|#").asInt())
                .isEqualTo(2);
    }

    @Test
    void supportsStructuralModifiersUsedByScalarBillingProbes() throws Exception {
        JsonNode root = objectMapper.readTree("""
                {"items":[{"price":2},{"price":7}],"nested":[1,[2,[3]]],
                "meta":{"mode":"fast","rate":3},
                "parts":[{"name":"base","rate":1},{"rate":4}],
                "encoded":"{\\"id\\":1023}"}
                """);

        assertThat(resolver.resolve(root, "items.@reverse.0.price").asInt()).isEqualTo(7);
        assertThat(resolver.resolve(root, "nested.@flatten:{\"deep\":true}|#").asInt()).isEqualTo(3);
        assertThat(resolver.resolve(root, "meta.@keys|0").asText()).isEqualTo("mode");
        assertThat(resolver.resolve(root, "meta.@values|1").asInt()).isEqualTo(3);
        assertThat(resolver.resolve(root, "parts.@join.rate").asInt()).isEqualTo(4);
        assertThat(resolver.resolve(root, "encoded.@fromstr.id").asInt()).isEqualTo(1023);
        assertThat(resolver.resolve(root, "meta.@tostr").asText()).contains("\"mode\":\"fast\"");
    }

    @Test
    void supportsQueryTildeConversions() throws Exception {
        JsonNode root = objectMapper.readTree("""
                {"values":[{"id":1,"v":true},{"id":2,"v":"t"},{"id":3,"v":1},
                {"id":4,"v":false},{"id":5,"v":"0"},{"id":6,"v":0},
                {"id":7,"v":null},{"id":8},{"id":9,"v":"other"}]}
                """);

        assertThat(resolver.resolve(root, "values.#(v==~true)#.id").toString()).isEqualTo("[1,2,3]");
        assertThat(resolver.resolve(root, "values.#(v==~false)#.id").toString()).isEqualTo("[4,5,6,7,8]");
        assertThat(resolver.resolve(root, "values.#(v==~null)#.id").toString()).isEqualTo("[7,8]");
        assertThat(resolver.resolve(root, "values.#(v!=~*)#.id").toString()).isEqualTo("[8]");
    }

    @Test
    void supportsGroupAndRecursiveDigModifiers() throws Exception {
        JsonNode root = objectMapper.readTree("""
                {"columns":{"name":["a","b"],"price":[2]},
                "catalog":{"primary":{"price":3},"nested":[{"price":7}]}}
                """);

        assertThat(resolver.resolve(root, "columns.@group|1.name").asText()).isEqualTo("b");
        assertThat(resolver.resolve(root, "columns.@group|1.price").isMissingNode()).isTrue();
        assertThat(resolver.resolve(root, "catalog.@dig:price").toString()).isEqualTo("[3,[7],7]");
    }

    @Test
    void supportsCanonicalHashArrayProjection() throws Exception {
        JsonNode root = objectMapper.readTree("""
                {"friends":[{"first":"Dale","age":44},{"first":"Roger","age":68}]}
                """);

        assertThat(resolver.resolve(root, "friends.#.first").toString())
                .isEqualTo("[\"Dale\",\"Roger\"]");
        assertThat(resolver.resolve(root, "friends.#.{age,first:first}").toString())
                .isEqualTo("[{\"age\":44,\"first\":\"Dale\"},{\"age\":68,\"first\":\"Roger\"}]");
    }

    @Test
    void supportsMultipathAliasesMissingValuesAndSuffixes() throws Exception {
        JsonNode root = objectMapper.readTree("""
                {"name":{"first":"Tom","last":"Anderson"},"age":37,
                "friends":[{"first":"Dale","last":"Murphy"},{"first":"Jane","last":"Murphy"}]}
                """);

        JsonNode document = resolver.resolve(root,
                "{name.first,age,\"the_murphys\":friends.#(last=\"Murphy\")#.first,missing}");

        assertThat(document.toString())
                .isEqualTo("{\"first\":\"Tom\",\"age\":37,\"the_murphys\":[\"Dale\",\"Jane\"]}");
        assertThat(resolver.resolve(root, "[name.first,age,missing]|0").asText()).isEqualTo("Tom");
    }

    @Test
    void supportsJsonLiteralsInsideAndOutsideMultipath() throws Exception {
        JsonNode root = objectMapper.readTree("""
                {"name":{"first":"Tom","last":"Anderson"},"age":37}
                """);

        assertThat(resolver.resolve(root,
                "{name.last,\"company\":!\"Happysoft\",\"employed\":!true,\"meta\":!{\"active\":true}}").toString())
                .isEqualTo("{\"last\":\"Anderson\",\"company\":\"Happysoft\",\"employed\":true,"
                        + "\"meta\":{\"active\":true}}");
        assertThat(resolver.resolve(root, "!{\"name\":{\"first\":\"Tom\"}}.{name.first}.first").asText())
                .isEqualTo("Tom");
        assertThat(resolver.resolve(root, "!12.5").decimalValue()).isEqualByComparingTo("12.5");
        assertThat(resolver.resolve(root, "!hello").isMissingNode()).isTrue();
    }
}
