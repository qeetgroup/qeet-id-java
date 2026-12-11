package com.qeetgroup.qeetid.access;

import java.util.List;

/**
 * Sign-in by a code sent by SMS or WhatsApp. Off, SMS and {@code "IN"} until the organization saves
 * its own. Replaced whole on update.
 *
 * @param enabled whether people may sign in by phone
 * @param sms whether codes may go by SMS
 * @param whatsapp whether codes may go by WhatsApp
 * @param countries the ISO 3166-1 alpha-2 codes whose numbers may sign in
 */
public record PhoneSignInSettings(
    boolean enabled, boolean sms, boolean whatsapp, List<String> countries) {}
