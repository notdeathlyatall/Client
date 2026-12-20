package com.nyx.client.module;

/**
 * Sections shown in the click GUI sidebar. The Settings tab is drawn separately.
 */
public enum Category {
	COMBAT("COMBAT"),
	MOVEMENT("MOVEMENT"),
	PLAYER("PLAYER"),
	RENDER("RENDER"),
	MISC("MISC");

	public final String title;

	Category(String title) {
		this.title = title;
	}
}
