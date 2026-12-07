package to.etc.domui.playwright.poproxies;

import to.etc.domui.playwright.core.PlaywrightConnector;

import java.util.function.Supplier;

/**
 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
 * Created on 24-12-21.
 */
public class CpNumberLookupControl extends CpText2 {
	public CpNumberLookupControl(PlaywrightConnector connector, Supplier<String> selectorProvider) {
		super(connector, selectorProvider);
	}
}
