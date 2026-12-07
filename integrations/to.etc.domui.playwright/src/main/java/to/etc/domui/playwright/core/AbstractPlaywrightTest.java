package to.etc.domui.playwright.core;

import org.eclipse.jdt.annotation.NonNull;
import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import to.etc.util.WrappedException;

/**
 * Abstract base class for Playwright JUnit tests. This class is for tests
 * that need a clean state with every test.
 */
@NonNullByDefault
abstract public class AbstractPlaywrightTest extends AbstractPlaywrightTestBase {
	@Nullable
	private PlaywrightConnector m_wd;

	/**
	 * Get the webdriver to use for tests.
	 */
	@Override
	@NonNull
	final protected PlaywrightConnector wd() {
		PlaywrightConnector wd = m_wd;
		if(null == wd) {
			//System.out.println("OPENING WEBDRIVERCONNECTOR");
			try {
				m_wd = wd = PlaywrightConnector.get();
			} catch(Exception x) {
				throw WrappedException.wrap(x);
			}
		}
		return wd;
	}

	/**
	 * We use this method to reset the connector after a
	 * test finishes, so that the TestRule has a chance to take a
	 * snapshot using the original browser context before it
	 * gets closed.
	 */
	@Override
	public void internalClosePerTestResources() {
		cleanupConnector();
		super.internalClosePerTestResources();
	}

	/**
	 * Called after every test, this completely resets the connector.
	 * This includes things like cookies, so that each test sees a new login
	 * state.
	 *
	 * DO NOT DEFINE WITH @After, as this resets the webdriver connector before
	 * the failed test screenshot is taken, and the screenshot then fails oddly.
	 */
	//@After
	public void cleanupConnector() {
		PlaywrightConnector wd = m_wd;
		if(null != wd) {
			//System.out.println(">> CLOSING WEBDRIVERCONNECTOR");
			wd.reset();
		}
	}
}
