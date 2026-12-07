package to.etc.domui.playwright.core;

import com.microsoft.playwright.Locator;
import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;

/**
 * A fluent way to do one action on one element, like {@code wd().cmd().click().on("button_save")}.
 * The action waits for its element to be ready, and afterwards for DomUI to have processed it.
 */
@NonNullByDefault
final public class PlaywrightCommandBuilder {
	private final PlaywrightConnector m_wd;

	private enum ActionType {
		NONE,
		CLICK,
		TEXT,
		CHECK,
		UNCHECK,
	}

	private ActionType m_action = ActionType.NONE;

	@Nullable
	private String m_text;

	private UiKey[] m_keys = new UiKey[0];

	PlaywrightCommandBuilder(PlaywrightConnector wd) {
		m_wd = wd;
	}

	private void action(ActionType act) {
		if(m_action != ActionType.NONE && m_action != act)
			throw new IllegalStateException("You already specified an action: " + m_action);
		m_action = act;
	}

	/**
	 * Replace the content of an input by typing the text key by key; a tab or newline in
	 * the text presses the Tab or Enter key. After the text the keys are pressed.
	 */
	public PlaywrightCommandBuilder type(String text, UiKey... thenPress) {
		action(ActionType.TEXT);
		m_text = text;
		m_keys = thenPress;
		return this;
	}

	/**
	 * Click, with the modifier keys held down.
	 */
	public PlaywrightCommandBuilder click(UiKey... modifiers) {
		action(ActionType.CLICK);
		m_keys = modifiers;
		return this;
	}

	public PlaywrightCommandBuilder check() {
		action(ActionType.CHECK);
		return this;
	}

	public PlaywrightCommandBuilder check(boolean checked) {
		action(checked ? ActionType.CHECK : ActionType.UNCHECK);
		return this;
	}

	public PlaywrightCommandBuilder uncheck() {
		action(ActionType.UNCHECK);
		return this;
	}

	/**
	 * Do the action on the element with this test id.
	 */
	public void on(String testid) {
		on(m_wd.byId(testid));
	}

	/**
	 * Do the action on the element matching the CSS selector inside the element with this test id.
	 */
	public void on(String testid, String css) {
		on(m_wd.byId(testid, css));
	}

	/**
	 * Do the action on the element the locator points at.
	 */
	public void on(Locator locator) {
		switch(m_action) {
			default:
				throw new IllegalStateException(m_action + ": unimplemented action");
			case NONE:
				throw new IllegalStateException("No action specified: call click(), type(), check() or uncheck() first");

			case CLICK:
				m_wd.click(locator, m_keys);
				break;

			case TEXT:
				String text = m_text;
				if(null == text)
					throw new IllegalStateException("No text to type");
				m_wd.type(locator, text, m_keys);
				break;

			case CHECK:
			case UNCHECK:
				m_wd.check(locator, m_action == ActionType.CHECK);
				break;
		}
	}
}
