package com.nyx.client.module;

/**
 * Sections shown in the click GUI sidebar. The Settings tab is drawn separately.
 */
public enum Category {
	COMBAT("COMBAT"),
	MOVEMENT("MOVEMENT"),
	RENDER("RENDER"),
	VISUALS("VISUALS"),
	UTILITY("UTILITY"),
	WORLD("WORLD"),
	INVENTORY("INVENTORY"),
	NETWORK("NETWORK"),
	MINIGAMES("MINIGAMES"),
	OTHER("OTHER"),
	MACRO("MACRO"),
	DONUTSMP("DONUT SMP");

	public final String title;

	Category(String title) {
		this.title = title;
	}
}
