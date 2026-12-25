package io.github.lilfroggy.bingohelper.guide;

import com.networknt.schema.JsonSchema;

import java.util.List;

import io.github.lilfroggy.bingohelper.config.Config;
import io.github.lilfroggy.bingohelper.util.JsonValidator;

public class GuideValidator {
    private static final JsonSchema GUIDE_SCHEMA = JsonValidator.getJsonSchema("/guide.schema.json");

    public static boolean isValidGuide(String guide) {
        if (!Config.validateGuides) return true;
        return validateGuide(guide).isEmpty();
    }

    public static List<String> validateGuide(String guide) {
        if (GUIDE_SCHEMA == null) return List.of("Guide validation schema is unavailable.");
        return JsonValidator.validationErrors(guide, GUIDE_SCHEMA);
    }
}