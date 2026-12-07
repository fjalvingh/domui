package to.etc.domui.playwright.poproxies;

import com.microsoft.playwright.Locator;
import org.eclipse.jdt.annotation.NonNullByDefault;
import to.etc.domui.playwright.core.PlaywrightConnector;

import java.util.function.Supplier;

@NonNullByDefault
public class CpRadioButton extends AbstractCpComponent {
	public CpRadioButton(PlaywrightConnector wd, Supplier<String> selectorProvider) {
		super(wd, selectorProvider);
	}

	/**
	 * Click the label of the button with this (0-based) position.
	 */
	public void click(int order) {
		wd().click(locator("label").nth(order));
	}

	/**
	 * Click the link whose text contains the label.
	 */
	public void selectWithLabel(String label) {
		wd().click(locator("a").filter(new Locator.FilterOptions().setHasText(label)));
	}
}
