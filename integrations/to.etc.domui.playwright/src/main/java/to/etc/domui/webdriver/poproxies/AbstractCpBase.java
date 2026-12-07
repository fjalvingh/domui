package to.etc.domui.webdriver.poproxies;

import org.eclipse.jdt.annotation.NonNullByDefault;
import to.etc.domui.webdriver.core.WebDriverConnector;

@NonNullByDefault
public abstract class AbstractCpBase implements ICpDriverSource {
	private final WebDriverConnector m_wd;

	public AbstractCpBase(WebDriverConnector wd) {
		m_wd = wd;
	}

	@Override
	public WebDriverConnector wd() {
		return m_wd;
	}
}
