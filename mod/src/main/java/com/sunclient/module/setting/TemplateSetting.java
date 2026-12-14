package com.sunclient.module.setting;

/**
 * A text box for a HUD's wording, e.g. "FPS: [fps]". The [token] parts are replaced with the live value. Shown as an
 * editable text field in the mod's options; the default text is the HUD's own wording.
 */
public class TemplateSetting extends TextSetting {
    private final String defaultText;

    public TemplateSetting(String name, String defaultText) {
        super(name, defaultText);
        this.defaultText = defaultText;
    }

    public String defaultText() { return defaultText; }

    public boolean isDefault() { return defaultText.equals(get()); }
}
