package com.terrawatch.assistant;

/** A message that a supervisor can read out or send to the team. */
record AlertMessage(String english, String bangla, boolean writtenByAi) {
}
