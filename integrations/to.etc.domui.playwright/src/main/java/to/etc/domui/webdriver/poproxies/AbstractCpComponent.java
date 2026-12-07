package to.etc.domui.webdriver.poproxies;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.assertions.LocatorAssertions;
import com.microsoft.playwright.options.WaitForSelectorState;
import org.eclipse.jdt.annotation.NonNullByDefault;
import to.etc.domui.webdriver.core.WebDriverConnector;

import java.util.function.Supplier;

/**
 * The base of the proxies for DomUI components. A component is found by a CSS selector,
 * which is asked from the supplier every time it is needed, so that a proxy follows a
 * component that DomUI renders anew.
 */
@NonNullByDefault
abstract public class AbstractCpComponent extends AbstractCpBase implements ICpWithElement {
	private final Supplier<String> m_selectorSupplier;

	public AbstractCpComponent(WebDriverConnector wd, Supplier<String> selectorSupplier) {
		super(wd);
		m_selectorSupplier = selectorSupplier;
	}

	public Supplier<String> getSelectorSupplier() {
		return m_selectorSupplier;
	}

	/**
	 * The CSS selector for elements inside this component.
	 */
	public String selectorCss(String extra) {
		return getSelectorSupplier().get() + " " + extra;
	}

	/**
	 * The CSS selector for the primary element in this component, normally an input. The
	 * default is the component element itself.
	 */
	protected String getInputSelectorCss() {
		return getSelectorSupplier().get();
	}

	/**
	 * The component's element.
	 */
	@Override
	public Locator locator() {
		return wd().locator(getSelectorSupplier().get());
	}

	/**
	 * Elements inside the component.
	 */
	public Locator locator(String extraCss) {
		return wd().locator(selectorCss(extraCss));
	}

	/**
	 * The primary element of the component, normally its input.
	 */
	public Locator inputLocator() {
		return wd().locator(getInputSelectorCss());
	}

	/**
	 * The retrying assertions for the component's element.
	 */
	public LocatorAssertions expect() {
		return wd().expect(locator());
	}

	/**
	 * The retrying assertions for the component's primary element, normally its input:
	 * {@code text().expectInput().hasValue("Hello")}.
	 */
	public LocatorAssertions expectInput() {
		return wd().expect(inputLocator());
	}

	public boolean isPresent() {
		return wd().isPresent(locator());
	}

	/**
	 * Returns true if the control is visible on the page now.
	 */
	public boolean isDisplayed() {
		return locator().isVisible();
	}

	/**
	 * Return the text inside the control.
	 */
	public String getText() {
		return wd().getText(locator());
	}

	/**
	 * @deprecated actions wait by themselves; to check, use {@code expect().isAttached()}.
	 */
	@Deprecated
	public void waitTillPresent() {
		locator().waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.ATTACHED));
	}

	/**
	 * @deprecated actions wait by themselves; to check, use {@code expect().isVisible()}.
	 */
	@Deprecated
	public void waitForElementVisible() {
		locator().waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));
	}

	/**
	 * @deprecated use {@code expect().isHidden()}.
	 */
	@Deprecated
	public void waitForElementInvisible() {
		locator().waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.HIDDEN));
	}
}
