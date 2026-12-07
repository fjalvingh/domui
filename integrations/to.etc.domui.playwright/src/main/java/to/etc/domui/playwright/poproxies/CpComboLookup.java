package to.etc.domui.playwright.poproxies;

import org.eclipse.jdt.annotation.NonNullByDefault;
import to.etc.domui.playwright.core.PlaywrightConnector;

import java.util.function.Supplier;

@NonNullByDefault
public class CpComboLookup extends AbstractCpComboComponent implements ICpControl<String> {
	public CpComboLookup(PlaywrightConnector connector, Supplier<String> selectorProvider) {
		super(connector, selectorProvider);
	}
}
