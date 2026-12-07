package to.etc.domui.playwright.poproxies;

import to.etc.domui.playwright.core.PlaywrightConnector;

/**
 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
 * Created on 08-12-21.
 */
public class AbstractPageObject {
	private final PlaywrightConnector m_connector;

	public AbstractPageObject(PlaywrightConnector connector) {
		m_connector = connector;
	}

	public PlaywrightConnector wd() {
		return m_connector;
	}
}
