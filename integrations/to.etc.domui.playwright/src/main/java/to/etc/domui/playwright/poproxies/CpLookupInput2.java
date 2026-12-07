package to.etc.domui.playwright.poproxies;

import to.etc.domui.playwright.core.PlaywrightConnector;

import java.util.function.Supplier;

/**
 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
 * Created on 03-02-22.
 */
public class CpLookupInput2 extends CpLookupInput {
	public CpLookupInput2(PlaywrightConnector connector, Supplier<String> selectorProvider) {
		super(connector, selectorProvider);
	}
}
