package to.etc.domui.playwright.poproxies;

import org.eclipse.jdt.annotation.NonNullByDefault;
import to.etc.domui.playwright.core.PlaywrightConnector;

import java.util.function.Supplier;

/**
 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
 * Created on 10-10-22.
 */
@NonNullByDefault
public class CpWindow extends AbstractCpComponent {
	public CpWindow(PlaywrightConnector wd, Supplier<String> selectorSupplier) {
		super(wd, selectorSupplier);
	}

	/**
	 * Press the "close window" button top right in the title bar.
	 */
	public CpWindow close() {
		wd().click(locator(".ui-flw-btn-close"));
		return this;
	}
}
