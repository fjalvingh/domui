package to.etc.domui.playwright.poproxies;

import org.eclipse.jdt.annotation.NonNullByDefault;
import to.etc.domui.playwright.core.PlaywrightConnector;

import java.util.function.Supplier;

@NonNullByDefault
public class CpMsgBox extends AbstractCpComponent {
	public CpMsgBox(PlaywrightConnector connector, Supplier<String> selectorProvider) {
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
