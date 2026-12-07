package to.etc.domui.playwright.poproxies;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.assertions.LocatorAssertions;
import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import to.etc.domui.playwright.core.PlaywrightConnector;
import to.etc.util.Pair;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * A group of radio buttons, each of which stands for a value.
 *
 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
 * Created on 03-02-22.
 */
@NonNullByDefault
public class CpRadioGroup<T> extends AbstractCpComponent {
	final private List<Pair<T, String>> m_valueSelectorList;

	/**
	 * @param valueSelectorList pairs of a value and the CSS selector, inside the group, of the radio button for it.
	 */
	@SuppressWarnings("unchecked")
	public CpRadioGroup(PlaywrightConnector wd, Supplier<String> selectorProvider, Object... valueSelectorList) {
		super(wd, selectorProvider);
		if(valueSelectorList.length == 0)
			throw new IllegalStateException("No members in the value/selector list");
		if(valueSelectorList.length % 2 == 1)
			throw new IllegalStateException("Odd number of entries in the value/selector list");

		m_valueSelectorList = new ArrayList<>();
		for(int i = 0; i < valueSelectorList.length; i += 2) {
			T value = (T) valueSelectorList[i];
			String selector = (String) valueSelectorList[i + 1];
			m_valueSelectorList.add(new Pair<>(value, selector));
		}
	}

	/**
	 * Get the selected value, or null if no button is selected.
	 */
	@Nullable
	public T getValue() {
		for(Pair<T, String> pair : m_valueSelectorList) {
			if(radioButton(pair.get2()).isChecked()) {
				return pair.get1();
			}
		}
		return null;
	}

	public void setValue(@Nullable T value) {
		if(null == value)
			return;
		Locator button = radioButton(selectorFor(value));
		if(button.isVisible()) {
			wd().click(button);
		} else {
			//-- A styled radio button hides its input, and is clicked through its label.
			String id = button.getAttribute("id");
			if(null == id)
				throw new IllegalStateException("The hidden radio button for " + value + " has no id, so its label cannot be found");
			wd().click(wd().locator("label[for='" + id + "']"));
		}
		T newValue = getValue();
		if(!Objects.equals(newValue, value))
			throw new IllegalStateException("Current value of radiogroup is not the same as set (value=" + newValue + ", set was " + value + ")");
	}

	/**
	 * The retrying assertions for the radio button of the value: {@code group().expectButton(X).isChecked()}.
	 */
	public LocatorAssertions expectButton(T value) {
		return wd().expect(radioButton(selectorFor(value)));
	}

	private String selectorFor(T value) {
		for(Pair<T, String> pair : m_valueSelectorList) {
			if(Objects.equals(pair.get1(), value))
				return pair.get2();
		}
		throw new IllegalStateException("Unknown radiobutton for value=" + value);
	}

	private Locator radioButton(String subSelector) {
		return locator(subSelector);
	}
}
