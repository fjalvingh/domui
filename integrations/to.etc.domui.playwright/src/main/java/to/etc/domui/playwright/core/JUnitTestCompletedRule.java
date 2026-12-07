package to.etc.domui.playwright.core;

import org.junit.rules.TestWatcher;
import org.junit.runner.Description;

/**
 * This rule causes a screenshot, and the Playwright trace if one is
 * recorded, to be written to test output when a test fails. It also calls a specific method to close resources
 * after the rule has executed.
 *
 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
 * Created on 2-9-17.
 */
public class JUnitTestCompletedRule extends TestWatcher {
	final private AbstractPlaywrightTestBase m_testBase;

	public JUnitTestCompletedRule(AbstractPlaywrightTestBase testBase) {
		m_testBase = testBase;
	}

	@Override
	protected void failed(Throwable e, Description description) {
		try {
			if(m_testBase.wd().hasPage()) {
				saveFailureState();
			}
		} finally {
			m_testBase.internalClosePerTestResources();
		}
	}

	/**
	 * Saves what there is to see of the failure. The test failed already: failing to save
	 * one of these must neither hide that failure nor stop the others from being saved.
	 */
	private void saveFailureState() {
		try {
			m_testBase.snapshot("Screen after test failure");
		} catch(Exception x) {
			System.err.println("Failed to save the screen of the failed test: " + x);
		}
		try {
			m_testBase.saveTrace();
		} catch(Exception x) {
			System.err.println("Failed to save the trace of the failed test: " + x);
		}
		if(System.getProperty("playwright.html") != null || System.getProperty("domui.webdriver.html") != null) {		// The old name still works, for now
			try {
				System.err.println("---- HTML ----");
				System.err.println(m_testBase.wd().page().content());
				System.err.println("---- /HTML ----");
			} catch(Exception x) {
				System.err.println("Failed to get the HTML of the failed test: " + x);
			}
		}
	}

	@Override
	protected void succeeded(Description description) {
		m_testBase.internalClosePerTestResources();
	}
}
