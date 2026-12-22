package com.nyx.client.module;

/**
 * Sections shown in the click GUI sidebar. Only sections with modules are listed.
 * The Settings tab is drawn separately.
 */
public enum Category {
	COMBAT("COMBAT"),
	MOVEMENT("MOVEMENT"),
	UTILITY("UTILITY"),
	MACRO("MACRO");

	public final String title;

	Category(String title) {
		this.title = title;
	}
}
