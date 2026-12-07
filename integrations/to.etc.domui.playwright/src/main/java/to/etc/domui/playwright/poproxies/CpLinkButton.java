package to.etc.domui.playwright.poproxies;

import org.eclipse.jdt.annotation.NonNullByDefault;
import to.etc.domui.playwright.core.PlaywrightConnector;

import java.util.function.Supplier;

@NonNullByDefault
public class CpLinkButton extends AbstractCpComponent implements ICpActionControl {
	public CpLinkButton(PlaywrightConnector wd, Supplier<String> selectorProvider) {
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
}
