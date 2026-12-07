package to.etc.domui.webdriver.core;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.options.WaitForSelectorState;
import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;

/**
 * A fluent way to do one action on one element, like {@code wd().cmd().click().on("button_save")}.
 * The action waits for its element to be ready, and afterwards for DomUI to have processed it.
 */
@NonNullByDefault
final public class WebDriverCommandBuilder {
	private final WebDriverConnector m_wd;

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

	@Nullable
	private WaitForSelectorState m_waitState;

	WebDriverCommandBuilder(WebDriverConnector wd) {
		m_wd = wd;
	}

	/**
	 * @deprecated Playwright waits for the element by itself.
	 */
	@Deprecated
	public WebDriverCommandBuilder present() {
		m_waitState = WaitForSelectorState.ATTACHED;
		return this;
	}

	/**
	 * @deprecated Playwright waits for the element by itself.
	 */
	@Deprecated
	public WebDriverCommandBuilder clickable() {
		m_waitState = WaitForSelectorState.VISIBLE;
		return this;
	}

	/**
	 * @deprecated Playwright waits for the element by itself.
	 */
	@Deprecated
	public WebDriverCommandBuilder visible() {
		m_waitState = WaitForSelectorState.VISIBLE;
		return this;
	}

	/**
	 * @deprecated use {@code expect(locator).isHidden()}.
	 */
	@Deprecated
	public WebDriverCommandBuilder invisible() {
		m_waitState = WaitForSelectorState.HIDDEN;
		return this;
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
	public WebDriverCommandBuilder type(String text, UiKey... thenPress) {
		action(ActionType.TEXT);
		m_text = text;
		m_keys = thenPress;
		return this;
	}

	/**
	 * Click, with the modifier keys held down.
	 */
	public WebDriverCommandBuilder click(UiKey... modifiers) {
		action(ActionType.CLICK);
		m_keys = modifiers;
		return this;
	}

	public WebDriverCommandBuilder check() {
		action(ActionType.CHECK);
		return this;
	}

	public WebDriverCommandBuilder check(boolean checked) {
		action(checked ? ActionType.CHECK : ActionType.UNCHECK);
		return this;
	}

	public WebDriverCommandBuilder uncheck() {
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
		WaitForSelectorState waitState = m_waitState;
		if(null != waitState)
			locator.waitFor(new Locator.WaitForOptions().setState(waitState));

		switch(m_action) {
			default:
				throw new IllegalStateException(m_action + ": unimplemented action");
			case NONE:
				break;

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
