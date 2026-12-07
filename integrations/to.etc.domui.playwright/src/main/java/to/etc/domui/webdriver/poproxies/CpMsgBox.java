package to.etc.domui.webdriver.poproxies;

import org.eclipse.jdt.annotation.NonNullByDefault;
import to.etc.domui.webdriver.core.WebDriverConnector;

import java.util.function.Supplier;

@NonNullByDefault
public class CpMsgBox extends AbstractCpComponent {
	public CpMsgBox(WebDriverConnector connector, Supplier<String> selectorProvider) {
		super(connector, selectorProvider);
	}

	/**
	 * The message the box shows.
	 */
	@Override
	public String getText() {
		return wd().getText(locator(".ui-mbx-mc"));
	}
}
