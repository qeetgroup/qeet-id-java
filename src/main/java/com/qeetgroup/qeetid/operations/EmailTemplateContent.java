package com.qeetgroup.qeetid.operations;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * A template as the editor saves it: its words in English, in up to twenty other languages, and
 * which language is the default.
 *
 * @param content the English words
 * @param translations other languages, by BCP 47 tag ({@code "hi"}, {@code "ta-IN"})
 * @param defaultLocale the default language; {@code "en"} when not given
 */
public record EmailTemplateContent(
    EmailLocalizedContent content,
    Map<String, EmailLocalizedContent> translations,
    @JsonProperty("default_locale") @Nullable String defaultLocale) {

  /**
   * A template in English alone.
   *
   * @param content the English words
   */
  public EmailTemplateContent(EmailLocalizedContent content) {
    this(content, Map.of(), null);
  }
}
