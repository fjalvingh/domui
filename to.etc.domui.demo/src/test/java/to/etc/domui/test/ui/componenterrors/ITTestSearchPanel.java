package to.etc.domui.test.ui.componenterrors;

import org.junit.Ignore;
import org.junit.Test;
import to.etc.domui.playwright.core.AbstractPlaywrightTest;
import to.etc.domuidemo.pages.test.componenterrors.SearchPanel1TestPage;
import to.etc.domuidemo.pages.test.componenterrors.SearchPanel2TestPage;
import to.etc.webapp.ProgrammerErrorException;

/**
 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
 * Created on 27-9-17.
 */
public class ITTestSearchPanel extends AbstractPlaywrightTest {
	/**
	 * Github issue #6: mandatory lookup controls must have clearInput(), and in that case should work correctly.
	 * @throws Exception
	 */
	@Test
	public void testClearButtonWithClearInputShouldNotError() throws Exception {
		wd().openScreen(SearchPanel1TestPage.class);

		//-- Clicking "clear" then search should not give an error
		wd().cmd().click().on("clearButton");
		wd().cmd().click().on("searchButton");

		wd().expect("album").not().containsClass("ui-input-err");
	}

	@Ignore("JAVA9")
	@Test
	public void testMandControlShouldExceptionWhenClickedWithoutClearInput() throws Exception {
		wd().openScreen(SearchPanel2TestPage.class);

		//-- Clicking "clear" then search should not give an error
		wd().cmd().click().on("clearButton");

		wd().expect(wd().locator(".exc-exception-type")).hasText(ProgrammerErrorException.class.getCanonicalName());
	}

}
