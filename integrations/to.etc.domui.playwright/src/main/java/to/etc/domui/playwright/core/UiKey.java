package to.etc.domui.playwright.core;

import com.microsoft.playwright.options.KeyboardModifier;
import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;

/**
 * The special keys a test can press, mapped to the key names Playwright uses.
 * Modifier keys can also be held down during a click.
 */
@NonNullByDefault
public enum UiKey {
	ENTER("Enter", null),
	TAB("Tab", null),
	ESCAPE("Escape", null),
	BACKSPACE("Backspace", null),
	DELETE("Delete", null),
	SPACE("Space", null),
	ARROW_UP("ArrowUp", null),
	ARROW_DOWN("ArrowDown", null),
	ARROW_LEFT("ArrowLeft", null),
	ARROW_RIGHT("ArrowRight", null),
	HOME("Home", null),
	END("End", null),
	PAGE_UP("PageUp", null),
	PAGE_DOWN("PageDown", null),
	SHIFT("Shift", KeyboardModifier.SHIFT),
	CONTROL("Control", KeyboardModifier.CONTROL),
	ALT("Alt", KeyboardModifier.ALT),
	META("Meta", KeyboardModifier.META),
	;

	private final String m_playwrightName;

	@Nullable
	private final KeyboardModifier m_modifier;

	UiKey(String playwrightName, @Nullable KeyboardModifier modifier) {
		m_playwrightName = playwrightName;
		m_modifier = modifier;
	}

	/**
	 * The name of the key as Playwright's keyboard functions expect it.
	 */
	public String getPlaywrightName() {
		return m_playwrightName;
	}

	/**
	 * The modifier this key is when held down during a click; throws when this is not a modifier key.
	 */
	public KeyboardModifier getModifier() {
		KeyboardModifier modifier = m_modifier;
		if(null == modifier)
			throw new IllegalStateException(this + " is not a modifier key, so it cannot be held down during a click");
		return modifier;
	}

	/**
	 * The Playwright notation for pressing these keys together, like "Control+Shift+End".
	 */
	static public String chord(UiKey... keys) {
		if(keys.length == 0)
			throw new IllegalArgumentException("No keys to press");
		StringBuilder sb = new StringBuilder();
		for(UiKey key : keys) {
			if(sb.length() > 0)
				sb.append('+');
			sb.append(key.getPlaywrightName());
		}
		return sb.toString();
	}
}
