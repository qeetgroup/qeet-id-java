package com.qeetgroup.qeetid.operations;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * A template as it is sent: the organization's version ({@code custom}), or the default.
 *
 * @param content the English words
 * @param translations other languages, by BCP 47 tag
 * @param defaultLocale the default language
 * @param key the key
 * @param name its name
 * @param description what it's for, on one line
 * @param kind {@code "code"} for a code to type, {@code "link"} for a button; others may be added
 * @param variables the variables its words may use
 * @param custom whether the organization's own version is sent
 * @param deliveryScope One of {@code "organization"}, {@code "platform"}; others may be added
 */
public record EmailTemplate(
    EmailLocalizedContent content,
    Map<String, EmailLocalizedContent> translations,
    @JsonProperty("default_locale") String defaultLocale,
    String key,
    String name,
    @Nullable String description,
    String kind,
    List<String> variables,
    boolean custom,
    @JsonProperty("delivery_scope") @Nullable String deliveryScope) {}
