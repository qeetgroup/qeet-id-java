package com.qeetgroup.qeetid.operations;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * The organization's email templates, with what the server supports for them.
 *
 * @param data the templates
 * @param truncated whether the list was cut short
 * @param capabilities what the server supports
 */
public record EmailTemplateList(
    @JsonProperty("items") List<EmailTemplate> data, boolean truncated, Capabilities capabilities) {

  /**
   * What the server supports for templates.
   *
   * @param localization whether templates may have translations
   * @param testEmail whether a mail transport is set up, so {@code sendTest} can send
   */
  public record Capabilities(boolean localization, @JsonProperty("test_email") boolean testEmail) {}
}
