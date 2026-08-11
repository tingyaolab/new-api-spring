package com.tingyao.ai.newapi.domain.relay.protocol.gemini.schema;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/** 将 OpenAI JSON Schema 清理为 Gemini 支持的字段与类型。 */
@Component
public class GeminiSchemaCleaner {

    /** Gemini Schema 支持的字段白名单。 */
    private static final Set<String> ALLOWED_FIELDS = Set.of(
            "anyOf", "default", "description", "enum", "example", "format", "items",
            "maxItems", "maxLength", "maxProperties", "maximum", "minItems", "minLength",
            "minProperties", "minimum", "nullable", "pattern", "properties", "propertyOrdering",
            "required", "title", "type"
    );
    /** Schema 递归清理的深度上限。 */
    private static final int MAX_SCHEMA_DEPTH = 64;

    private final ObjectMapper objectMapper;

    public GeminiSchemaCleaner(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public JsonNode clean(JsonNode schema) {
        return clean(schema, 0);
    }

    private JsonNode clean(JsonNode schema, int depth) {
        if (schema == null) {
            return objectMapper.createObjectNode();
        }
        if (depth >= MAX_SCHEMA_DEPTH) {
            return cleanShallow(schema);
        }
        if (schema.isArray()) {
            ArrayNode cleanedArray = objectMapper.createArrayNode();
            for (JsonNode item : schema) {
                cleanedArray.add(clean(item, depth + 1));
            }
            return cleanedArray;
        }
        if (!schema.isObject()) {
            return schema.deepCopy();
        }
        ObjectNode cleanedSchema = copyAllowedFields(schema);
        normalizeSchemaType(cleanedSchema);
        cleanNestedSchema(cleanedSchema, "properties", depth);
        cleanNestedSchema(cleanedSchema, "items", depth);
        cleanNestedSchema(cleanedSchema, "anyOf", depth);
        return cleanedSchema;
    }

    private JsonNode cleanShallow(JsonNode schema) {
        if (schema.isArray()) {
            return objectMapper.createArrayNode();
        }
        if (!schema.isObject()) {
            return schema.deepCopy();
        }
        ObjectNode shallowSchema = copyAllowedFields(schema);
        normalizeSchemaType(shallowSchema);
        shallowSchema.remove("properties");
        shallowSchema.remove("items");
        shallowSchema.remove("anyOf");
        return shallowSchema;
    }

    private ObjectNode copyAllowedFields(JsonNode schema) {
        ObjectNode cleanedSchema = objectMapper.createObjectNode();
        Iterator<Map.Entry<String, JsonNode>> fields = schema.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            if (ALLOWED_FIELDS.contains(field.getKey())) {
                cleanedSchema.set(field.getKey(), field.getValue().deepCopy());
            }
        }
        return cleanedSchema;
    }

    private void cleanNestedSchema(ObjectNode schema, String fieldName, int depth) {
        JsonNode nested = schema.get(fieldName);
        if (nested == null) {
            return;
        }
        if ("properties".equals(fieldName) && nested.isObject()) {
            ObjectNode cleanedProperties = objectMapper.createObjectNode();
            nested.fields().forEachRemaining(entry -> cleanedProperties.set(
                    entry.getKey(), clean(entry.getValue(), depth + 1)));
            schema.set(fieldName, cleanedProperties);
            return;
        }
        if ("items".equals(fieldName) && nested.isArray()) {
            schema.set(fieldName, nested.isEmpty()
                    ? objectMapper.createArrayNode()
                    : clean(nested.get(0), depth + 1));
            return;
        }
        schema.set(fieldName, clean(nested, depth + 1));
    }

    private void normalizeSchemaType(ObjectNode schema) {
        JsonNode type = schema.get("type");
        if (type == null) {
            return;
        }
        if (type.isTextual()) {
            applyNormalizedSchemaType(schema, type.asText());
            return;
        }
        if (!type.isArray()) {
            return;
        }
        String selectedType = null;
        boolean nullable = false;
        for (JsonNode typeItem : type) {
            if (!typeItem.isTextual()) {
                continue;
            }
            String normalizedType = normalizeSchemaType(typeItem.asText());
            if (normalizedType == null) {
                nullable = true;
            } else if (selectedType == null) {
                selectedType = normalizedType;
            }
        }
        if (nullable) {
            schema.put("nullable", true);
        }
        if (selectedType == null) {
            schema.remove("type");
        } else {
            schema.put("type", selectedType);
        }
    }

    private void applyNormalizedSchemaType(ObjectNode schema, String rawType) {
        String normalizedType = normalizeSchemaType(rawType);
        if (normalizedType == null) {
            schema.put("nullable", true);
            schema.remove("type");
            return;
        }
        schema.put("type", normalizedType);
    }

    private String normalizeSchemaType(String rawType) {
        return switch (rawType.trim().toLowerCase(Locale.ROOT)) {
            case "object" -> "OBJECT";
            case "array" -> "ARRAY";
            case "string" -> "STRING";
            case "integer" -> "INTEGER";
            case "number" -> "NUMBER";
            case "boolean" -> "BOOLEAN";
            case "null" -> null;
            default -> rawType;
        };
    }
}
