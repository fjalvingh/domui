package to.etc.domui.webdriver.poproxies;

import org.eclipse.jdt.annotation.NonNullByDefault;
import to.etc.domui.webdriver.core.WebDriverConnector;

import java.util.function.Supplier;

@NonNullByDefault
public class CpNodeAsText extends AbstractCpComponent implements ICpActionControl {
	public CpNodeAsText(WebDriverConnector wd, Supplier<String> selectorProvider) {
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
