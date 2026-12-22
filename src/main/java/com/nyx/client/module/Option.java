package com.nyx.client.module;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * One setting inside a module. It is a toggle, a slider, a mode selector or a text field.
 */
public class Option {
	private final String id;
	private final String name;
	private final String description;
	private final OptionType type;

	// Slider values
	private final double min;
	private final double max;
	private final double step;
	private final double defaultValue;
	private final String unit;

	// Mode values
	private final String[] choices;

	// Current state
	private boolean enabled;
	private double value;
	private String mode;
	private String text;

	// Settings grouping and conditional visibility inside a module card
	private String group = "";
	private String showOptionId = null;
	private String[] showModes = null;

	private Option(String id, String name, String description, OptionType type,
			double min, double max, double step, double defaultValue, String unit,
			String[] choices, boolean defaultEnabled, String defaultText) {
		this.id = id;
		this.name = name;
		this.description = description;
		this.type = type;
		this.min = min;
		this.max = max;
		this.step = step;
		this.defaultValue = defaultValue;
		this.unit = unit == null ? "" : unit;
		this.choices = choices;
		this.enabled = defaultEnabled;
		this.value = defaultValue;
		this.mode = choices != null && choices.length > 0 ? choices[0] : "";
		this.text = defaultText == null ? "" : defaultText;
	}

	public static Option toggle(String id, String name, String description) {
		return toggle(id, name, description, false);
	}

	public static Option toggle(String id, String name, String description, boolean defaultEnabled) {
		return new Option(id, name, description, OptionType.TOGGLE, 0, 0, 0, 0, "", null, defaultEnabled, "");
	}

	public static Option slider(String id, String name, String description,
			double min, double max, double step, double defaultValue, String unit) {
		return new Option(id, name, description, OptionType.SLIDER, min, max, step, defaultValue, unit, null, false, "");
	}

	public static Option mode(String id, String name, String description, String... choices) {
		return new Option(id, name, description, OptionType.MODE, 0, 0, 0, 0, "", choices, false, "");
	}

	/** A multi-select option. The default is a comma list of choice names. */
	public static Option multi(String id, String name, String description, String defaultChoices, String... choices) {
		return new Option(id, name, description, OptionType.MULTI, 0, 0, 0, 0, "", choices, false, defaultChoices);
	}

	public static Option text(String id, String name, String description) {
		return text(id, name, description, "");
	}

	public static Option text(String id, String name, String description, String defaultText) {
		return new Option(id, name, description, OptionType.TEXT, 0, 0, 0, 0, "", null, false, defaultText);
	}

	public static Option number(String id, String name, String description,
			double min, double max, double defaultValue) {
		return new Option(id, name, description, OptionType.NUMBER, min, max, 1, defaultValue, "",
				null, false, String.valueOf((long) defaultValue));
	}

	/** Puts this option under a group title inside the module card. */
	public Option group(String group) {
		this.group = group == null ? "" : group;
		return this;
	}

	/** Shows this option only while another option in the same module has one of these values. Use "ON"/"OFF" for toggles. */
	public Option showWhen(String optionId, String... values) {
		this.showOptionId = optionId;
		this.showModes = values;
		return this;
	}

	public String getGroup() {
		return group == null ? "" : group;
	}

	/** True when this option must be shown for the module's current state. */
	public boolean isVisible(Module module) {
		if (showOptionId == null || showModes == null || module == null) return true;
		Option dep = module.getOption(showOptionId);
		if (dep == null) return false;
		if (dep.getType() == OptionType.TOGGLE) {
			boolean on = dep.isEnabled();
			for (String v : showModes) {
				if (("ON".equals(v) && on) || ("OFF".equals(v) && !on)) return true;
			}
			return false;
		}
		String cur = dep.getType() == OptionType.MODE ? dep.getMode() : dep.getText();
		for (String v : showModes) {
			if (v.equals(cur)) return true;
		}
		return false;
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

	public OptionType getType() {
		return type;
	}

	public String getUnit() {
		return unit;
	}

	public String[] getChoices() {
		return choices;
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

	public void setValue(double raw) {
		double clamped = Math.max(min, Math.min(max, raw));
		if (step > 0) {
			clamped = min + Math.round((clamped - min) / step) * step;
			clamped = Math.max(min, Math.min(max, clamped));
		}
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
		if (choices == null) return;
		for (String choice : choices) {
			if (choice.equals(mode)) {
				this.mode = choice;
				return;
			}
		}
	}

	public void cycleMode() {
		if (choices == null || choices.length == 0) return;
		for (int i = 0; i < choices.length; i++) {
			if (choices[i].equals(mode)) {
				mode = choices[(i + 1) % choices.length];
				return;
			}
		}
		mode = choices[0];
	}

	/* ---------- multi-select ---------- */

	/** Selected choices of a multi-select option. */
	public List<String> getSelectedChoices() {
		List<String> out = new ArrayList<>();
		if (text == null || text.isEmpty()) return out;
		for (String part : text.split(",")) {
			String p = part.trim();
			if (!p.isEmpty()) out.add(p);
		}
		return out;
	}

	public boolean isChoiceSelected(String choice) {
		return choice != null && getSelectedChoices().contains(choice);
	}

	public void toggleChoice(String choice) {
		if (choice == null) return;
		List<String> selected = getSelectedChoices();
		if (selected.contains(choice)) selected.remove(choice);
		else selected.add(choice);
		setText(String.join(",", selected));
	}

	/* ---------- text ---------- */

	public String getText() {
		return text;
	}

	public void setText(String text) {
		this.text = text == null ? "" : text;
	}

	/** The typed number, clamped to the range. Falls back to the default when blank or not a number. */
	public double getNumberValue() {
		String t = text == null ? "" : text.trim();
		double fallback = Math.max(min, Math.min(max, defaultValue));
		try {
			return Math.max(min, Math.min(max, Double.parseDouble(t)));
		} catch (NumberFormatException e) {
			return fallback;
		}
	}
}
