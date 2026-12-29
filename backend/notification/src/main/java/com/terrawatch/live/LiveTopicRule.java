package com.terrawatch.live;

/**
 * Decides who may listen to a topic. Every package that owns topics provides one. A topic
 * that no rule allows is closed, including patterns such as "/topic/**".
 */
public interface LiveTopicRule {

	/**
	 * @param user empty for a visitor who is not signed in
	 */
	boolean allows(String topic, LiveUser user);

}
