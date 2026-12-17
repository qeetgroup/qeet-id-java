package com.qeetgroup.qeetid.operations;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

/**
 * A template's words in one language, each part on one line, using only the template's variables.
 * Qeet ID adds the rest of the email (the code or link, its expiry, where it was asked from, the
 * footer) in the organization's brand. Limits count Unicode characters.
 *
 * @param subject up to 200 characters
 * @param preheader shown after the subject in most inboxes; up to 200 characters
 * @param heading up to 120 characters
 * @param message up to 600 characters
 * @param buttonText the button's words, up to 40 characters: required for a {@code link} template,
 *     not allowed on a {@code code} one
 */
public record EmailLocalizedContent(
    String subject,
    @Nullable String preheader,
    String heading,
    String message,
    @JsonProperty("button_text") @Nullable String buttonText) {}
