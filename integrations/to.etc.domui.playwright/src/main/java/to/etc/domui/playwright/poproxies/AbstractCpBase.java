package to.etc.domui.playwright.poproxies;

import org.eclipse.jdt.annotation.NonNullByDefault;
import to.etc.domui.playwright.core.PlaywrightConnector;

@NonNullByDefault
public abstract class AbstractCpBase implements ICpDriverSource {
	private final PlaywrightConnector m_wd;

	public AbstractCpBase(PlaywrightConnector wd) {
		m_wd = wd;
	}

	@Override
	public PlaywrightConnector wd() {
		return m_wd;
	}
}
