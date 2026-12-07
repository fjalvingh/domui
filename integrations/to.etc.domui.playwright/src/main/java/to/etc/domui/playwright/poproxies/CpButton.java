package to.etc.domui.playwright.poproxies;

import org.eclipse.jdt.annotation.NonNullByDefault;
import to.etc.domui.playwright.core.PlaywrightConnector;

import java.util.function.Supplier;

@NonNullByDefault
public class CpButton extends AbstractCpComponent implements ICpActionControl {
	public CpButton(PlaywrightConnector wd, Supplier<String> selectorProvider) {
		super(wd, selectorProvider);
	}

	@Override
	public void click() {
		wd().click(locator());
	}

	@Override
	public boolean isDisabled() {
		return !wd().isEnabled(locator());
	}

	public boolean isEnabled() {
		return wd().isEnabled(locator());
	}
}
