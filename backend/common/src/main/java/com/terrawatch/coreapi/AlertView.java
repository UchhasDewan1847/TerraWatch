package com.terrawatch.coreapi;

import com.terrawatch.messages.AlertFacts;

/**
 * An alert that the asking user may see.
 * @param userName the name of the asking user
 */
public record AlertView(AlertFacts facts, boolean active, String userName) {
}
