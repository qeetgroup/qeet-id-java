package com.qeetgroup.qeetid.operations;

import org.jspecify.annotations.Nullable;

/**
 * A rendered template. Placeholders left as {@code {{name}}} were not given.
 *
 * @param subject the subject
 * @param preheader the text shown after the subject in most inboxes
 * @param body the plain text sent beside the HTML
 * @param html the html
 * @param locale the locale
 */
public record EmailTemplatePreview(
    String subject,
    @Nullable String preheader,
    String body,
    @Nullable String html,
    @Nullable String locale) {}
