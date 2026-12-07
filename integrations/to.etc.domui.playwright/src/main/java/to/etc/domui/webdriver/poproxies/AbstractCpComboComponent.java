package to.etc.domui.webdriver.poproxies;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.assertions.LocatorAssertions;
import com.microsoft.playwright.options.SelectOption;
import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import to.etc.domui.webdriver.core.WebDriverConnector;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * The base for the proxies of DomUI's combo boxes, which hold an html select.
 *
 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
 * Created on 28-12-21.
 */
@NonNullByDefault
public class AbstractCpComboComponent extends AbstractCpInputControl<String> implements ICpControl<String> {
	public AbstractCpComboComponent(WebDriverConnector wd, Supplier<String> selectorSupplier) {
		super(wd, selectorSupplier);
	}

	/**
	 * Select the option with this label; null selects the empty option.
	 */
	@Override
	public void setValue(@Nullable String value) {
		selectByLabel(value == null ? "" : value);
	}

	/**
	 * The label of the selected option, or the empty string when nothing is selected.
	 */
	@Override
	@Nullable
	public String getValue() {
		return wd().selectGetSelectedLabel(inputLocator());
	}

	public void selectByLabel(String label) {
		select(new SelectOption().setLabel(label));
	}

	/**
	 * Select the option with this value: the code sent to the server, not the label.
	 */
	public void selectByValue(String value) {
		select(new SelectOption().setValue(value));
	}

	/**
	 * Select the option at this (0-based) position.
	 */
	public void selectByIndex(int index) {
		select(new SelectOption().setIndex(index));
	}

	/**
	 * @deprecated use {@link #selectByIndex(int)}.
	 */
	@Deprecated
	public void selectDropdownIndex(int index) {
		selectByIndex(index);
	}

	private void select(SelectOption option) {
		inputLocator().selectOption(option);
		wd().waitForIdle();
	}

	/**
	 * The retrying assertions for the selected option: {@code combo().expectSelected().hasText("Express")}.
	 */
	public LocatorAssertions expectSelected() {
		return wd().expect(inputLocator().locator("option:checked"));
	}

	/**
	 * The options, in the order the select shows them.
	 */
	public List<ComboPOValue> getAvailable() {
		List<ComboPOValue> list = new ArrayList<>();
		for(Locator option : inputLocator().locator("option").all()) {
			list.add(new ComboPOValue(option.getAttribute(WebDriverConnector.TESTID_ATTRIBUTE), option.innerText().strip()));
		}
		return list;
	}

	/**
	 * The select: the component's element itself when the selector points at the select,
	 * else the select inside it. Page objects use both forms.
	 */
	@Override
	public Locator inputLocator() {
		return locator().locator("xpath=descendant-or-self::select");
	}

	@NonNullByDefault
	public static class ComboPOValue {
		@Nullable
		private final String m_testId;

		private final String m_label;

		public ComboPOValue(@Nullable String testId, String label) {
			m_testId = testId;
			m_label = label;
		}

		@Nullable
		public String getTestId() {
			return m_testId;
		}

		public String getLabel() {
			return m_label;
		}
	}
}
