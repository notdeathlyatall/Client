package com.nyx.client.module;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * One module in the click GUI. A module is a toggle, a slider or a mode selector.
 */
public class Module {
	private final String id;
	private final String name;
	private final String description;
	private final Category category;
	private final ModuleType type;

	// Slider values
	private final double min;
	private final double max;
	private final double step;
	private final double defaultValue;
	private final String unit;

	// Mode values
	private final String[] options;

	// Live status text for the card, for example the current CPS
	private java.util.function.Supplier<String> info;

	// Settings shown inside the module card
	private final List<Option> settings = new ArrayList<>();

	// Named live values that the array list can show (for example CPS)
	private final List<Value> values = new ArrayList<>();

	/** One live value of a module, selectable for the array list suffix. */
	public record Value(String id, String label, java.util.function.Supplier<String> supplier) {
		public String getId() {
			return id;
		}

		public String getLabel() {
			return label;
		}

		public String current() {
			String v = supplier == null ? null : supplier.get();
			return v == null ? "" : v;
		}
	}

	// Current state
	private boolean enabled;
	private double value;
	private String mode;

	private Module(String id, String name, String description, Category category, ModuleType type,
			double min, double max, double step, double defaultValue, String unit, String[] options) {
		this.id = id;
		this.name = name;
		this.description = description;
		this.category = category;
		this.type = type;
		this.min = min;
		this.max = max;
		this.step = step;
		this.defaultValue = defaultValue;
		this.unit = unit == null ? "" : unit;
		this.options = options;
		this.value = defaultValue;
		this.mode = options != null && options.length > 0 ? options[0] : "";
	}

	public static Module toggle(String id, String name, String description, Category category) {
		return new Module(id, name, description, category, ModuleType.TOGGLE, 0, 0, 0, 0, "", null);
	}

	public static Module slider(String id, String name, String description, Category category,
			double min, double max, double step, double defaultValue, String unit) {
		return new Module(id, name, description, category, ModuleType.SLIDER, min, max, step, defaultValue, unit, null);
	}

	public static Module mode(String id, String name, String description, Category category, String... options) {
		return new Module(id, name, description, category, ModuleType.MODE, 0, 0, 0, 0, "", options);
	}

	/** Adds a setting to this module and returns the module. */
	public Module option(Option option) {
		settings.add(option);
		return this;
	}

	/** Adds a named live value that the array list can show. */
	public Module value(String id, String label, java.util.function.Supplier<String> supplier) {
		values.add(new Value(id, label, supplier));
		return this;
	}

	public List<Value> getValues() {
		return values;
	}

	/** Sets the live status text shown on the card, for example "8.3 CPS". */
	public Module setInfo(java.util.function.Supplier<String> info) {
		this.info = info;
		return this;
	}

	/** The live status text, or null when this module has none. */
	public String getInfo() {
		return info == null ? null : info.get();
	}

	public List<Option> getSettings() {
		return settings;
	}

	public Option getOption(String optionId) {
		for (Option o : settings) {
			if (o.getId().equals(optionId)) return o;
		}
		return null;
	}

	public String getId() {
		return id;
	}

	public String getName() {
		return name;
	}

	public String getDescription() {
		return description;
	}

	public Category getCategory() {
		return category;
	}

	public ModuleType getType() {
		return type;
	}

	public String getUnit() {
		return unit;
	}

	public String[] getOptions() {
		return options;
	}

	/* ---------- toggle ---------- */

	public boolean isEnabled() {
		return enabled;
	}

	public void setEnabled(boolean enabled) {
		this.enabled = enabled;
	}

	public void toggle() {
		this.enabled = !this.enabled;
	}

	/* ---------- slider ---------- */

	public double getValue() {
		return value;
	}

	public double getDefaultValue() {
		return defaultValue;
	}

	public double getMin() {
		return min;
	}

	public double getMax() {
		return max;
	}

	public double getStep() {
		return step;
	}

	/** Sets the slider value, snapped to the step and clamped to the range. */
	public void setValue(double raw) {
		double clamped = Math.max(min, Math.min(max, raw));
		if (step > 0) {
			clamped = min + Math.round((clamped - min) / step) * step;
			clamped = Math.max(min, Math.min(max, clamped));
		}
		// Keep floating point noise out of the saved config.
		this.value = Math.round(clamped * 1000.0) / 1000.0;
	}

	public String formatValue() {
		String number = step > 0 && step < 1
				? String.format(Locale.ROOT, "%.1f", value)
				: String.valueOf((long) Math.round(value));
		return number + unit;
	}

	/* ---------- mode ---------- */

	public String getMode() {
		return mode;
	}

	public void setMode(String mode) {
		if (options == null) return;
		for (String option : options) {
			if (option.equals(mode)) {
				this.mode = option;
				return;
			}
		}
	}

	public void cycleMode() {
		if (options == null || options.length == 0) return;
		for (int i = 0; i < options.length; i++) {
			if (options[i].equals(mode)) {
				mode = options[(i + 1) % options.length];
				return;
			}
		}
		mode = options[0];
	}
}
