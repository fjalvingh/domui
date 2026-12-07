package to.etc.domui.playwright.poproxies;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import to.etc.domui.playwright.core.PlaywrightConnector;

import java.util.function.Supplier;

/**
 * A checkbox button shows a styled box instead of the input itself, so it is set by
 * clicking the component, and read from the input inside it.
 */
@NonNullByDefault
public class CpCheckboxButton extends CpCheckbox {
	public CpCheckboxButton(PlaywrightConnector wd, Supplier<String> selectorProvider) {
		super(wd, selectorProvider);
	}

	@Override
	protected String getInputSelectorCss() {
		return selectorCss("input");
	}

	@Override
	public void setValue(@Nullable Boolean value) throws Exception {
		if(value == null || value.booleanValue() == isChecked())
			return;
		click();
		if(isChecked() != value.booleanValue())
			throw new IllegalStateException("Unexpected: could not set checkbox value");
	}

	@Override
	public void click() {
		wd().click(locator());
	}
}
