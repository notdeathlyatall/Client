package com.nyx.client.module;

/**
 * DonutSMP Overworld region data. The map is a 9 x 9 grid of 50,000 block squares
 * from -225,000 to 225,000 on X and Z. Each square has a real DonutSMP region
 * number (the same numbers as the server's region map and /rtp regions).
 * Row 0 is north (negative Z), column 0 is west (negative X).
 */
public final class DonutRegions {
	public static final int GRID = 9;
	public static final double REGION_SIZE = 50_000.0;
	public static final double MAP_MIN = -225_000.0;
	public static final double MAP_MAX = 225_000.0;

	/** Region names, index matches the second number in LAYOUT. */
	public static final String[] REGION_NAMES = {
			"EU CENTRAL", "EU WEST", "NA EAST", "NA WEST", "ASIA", "OCEANIA"
	};

	/** { region number, region name index } for each square, row by row from north-west. */
	private static final int[][] LAYOUT = {
			{ 82, 5 }, { 100, 3 }, { 101, 3 }, { 102, 3 }, { 103, 2 }, { 104, 2 }, { 105, 2 }, { 106, 2 }, { 91, 2 },
			{ 83, 5 }, { 44, 3 }, { 75, 3 }, { 42, 3 }, { 41, 2 }, { 40, 2 }, { 39, 2 }, { 38, 2 }, { 92, 2 },
			{ 84, 5 }, { 45, 3 }, { 14, 3 }, { 13, 3 }, { 12, 2 }, { 11, 2 }, { 10, 2 }, { 37, 2 }, { 93, 2 },
			{ 85, 5 }, { 46, 5 }, { 74, 5 }, { 3, 3 }, { 2, 2 }, { 1, 2 }, { 25, 2 }, { 36, 2 }, { 94, 2 },
			{ 86, 4 }, { 47, 4 }, { 72, 4 }, { 71, 4 }, { 5, 2 }, { 4, 2 }, { 24, 2 }, { 35, 2 }, { 95, 2 },
			{ 87, 4 }, { 51, 1 }, { 17, 1 }, { 9, 0 }, { 8, 0 }, { 7, 0 }, { 23, 0 }, { 34, 0 }, { 96, 2 },
			{ 88, 4 }, { 54, 1 }, { 18, 1 }, { 61, 0 }, { 62, 0 }, { 21, 0 }, { 22, 0 }, { 33, 0 }, { 97, 0 },
			{ 89, 0 }, { 26, 1 }, { 27, 0 }, { 28, 0 }, { 29, 0 }, { 30, 0 }, { 59, 0 }, { 32, 0 }, { 98, 0 },
			{ 90, 0 }, { 107, 1 }, { 108, 1 }, { 109, 1 }, { 110, 1 }, { 111, 1 }, { 112, 1 }, { 113, 1 }, { 99, 0 }
	};

	private DonutRegions() {
	}

	/** Region name index (into REGION_NAMES) of a grid cell, or -1 for a bad cell. */
	public static int nameIndexAtCell(int col, int row) {
		if (col < 0 || col >= GRID || row < 0 || row >= GRID) return -1;
		return LAYOUT[row * GRID + col][1];
	}

	/** True when the position is inside the DonutSMP Overworld map border. */
	public static boolean inMap(double x, double z) {
		return x >= MAP_MIN && x <= MAP_MAX && z >= MAP_MIN && z <= MAP_MAX;
	}

	/** Grid column 0..8 (west to east) and row 0..8 (north to south) for a position, or null outside the border. */
	public static int[] squareAt(double x, double z) {
		if (!inMap(x, z)) return null;
		int col = (int) Math.floor((x - MAP_MIN) / REGION_SIZE);
		int row = (int) Math.floor((z - MAP_MIN) / REGION_SIZE);
		if (col < 0 || col >= GRID || row < 0 || row >= GRID) return null;
		return new int[] { col, row };
	}

	/** Region number for a position, or -1 outside the map. */
	public static int regionNumberAt(double x, double z) {
		int[] sq = squareAt(x, z);
		if (sq == null) return -1;
		return LAYOUT[sq[1] * GRID + sq[0]][0];
	}

	/** Region name for a position (for example "NA EAST"), or "" outside the map. */
	public static String regionNameAt(double x, double z) {
		int[] sq = squareAt(x, z);
		if (sq == null) return "";
		int idx = LAYOUT[sq[1] * GRID + sq[0]][1];
		return idx >= 0 && idx < REGION_NAMES.length ? REGION_NAMES[idx] : "";
	}

	/** Short HUD text, for example "REGION 14 - NA WEST" or "OUTSIDE MAP". */
	public static String regionLabel(double x, double z) {
		int region = regionNumberAt(x, z);
		if (region < 0) return "OUTSIDE MAP";
		String name = regionNameAt(x, z);
		return name.isEmpty() ? "REGION " + region : "REGION " + region + " - " + name;
	}
}
