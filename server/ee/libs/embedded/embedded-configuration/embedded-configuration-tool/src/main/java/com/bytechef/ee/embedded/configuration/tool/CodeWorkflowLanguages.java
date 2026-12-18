/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool;

import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer.Language;
import com.bytechef.exception.ErrorType;
import com.bytechef.exception.ExecutionException;
import java.util.Locale;
import org.apache.commons.lang3.StringUtils;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class CodeWorkflowLanguages {

    private CodeWorkflowLanguages() {
    }

    static Language resolveEditableLanguage(String language, ErrorType unsupportedLanguageErrorType) {
        if (StringUtils.isBlank(language)) {
            throw new ExecutionException(
                "Language must not be blank. Supported languages: JAVASCRIPT, PYTHON.", unsupportedLanguageErrorType);
        }

        Language resolvedLanguage;

        try {
            resolvedLanguage = Language.valueOf(
                language.trim()
                    .toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ExecutionException(
                "Unsupported language '" + language + "'. Supported languages: JAVASCRIPT, PYTHON.",
                unsupportedLanguageErrorType);
        }

        if (resolvedLanguage != Language.JAVASCRIPT && resolvedLanguage != Language.PYTHON) {
            throw new ExecutionException(
                "Unsupported language '" + language + "'. Supported languages: JAVASCRIPT, PYTHON.",
                unsupportedLanguageErrorType);
        }

        return resolvedLanguage;
    }
}
