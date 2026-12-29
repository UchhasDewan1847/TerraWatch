package com.terrawatch.messages;

/**
 * News on its way to the browsers.
 * @param payload JSON text
 */
public record LiveMessage(String topic, String payload) {
}
