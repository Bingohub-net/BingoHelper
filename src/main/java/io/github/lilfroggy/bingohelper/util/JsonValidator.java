package io.github.lilfroggy.bingohelper.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.ValidationMessage;
import com.networknt.schema.SpecVersion;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class JsonValidator {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final JsonSchemaFactory FACTORY = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V7);

    public static boolean isValidJson(String json, JsonSchema schema) {
        return validationErrors(json, schema).isEmpty();
    }

    public static List<String> validationErrors(String json, JsonSchema schema) {
        try {
            JsonNode jsonNode = MAPPER.readTree(json);
            Set<ValidationMessage> errors = schema.validate(jsonNode);
            List<String> messages = new ArrayList<>();
            for (ValidationMessage error : errors) {
                messages.add(error.getInstanceLocation().toString() + ": " + error.getMessage());
            }
            return messages;
        } catch (Exception e) {
            Logger.error("Invalid JSON", e);
            return List.of("Guide content is not valid JSON.");
        }
    }

    public static JsonSchema getJsonSchema(String path) {
        try {
            InputStream schemaStream = JsonValidator.class.getResourceAsStream(path);
            return FACTORY.getSchema(schemaStream);
        } catch (Exception e) {
            Logger.error("Error getting schema", e);
            return null;
        }
    }
}