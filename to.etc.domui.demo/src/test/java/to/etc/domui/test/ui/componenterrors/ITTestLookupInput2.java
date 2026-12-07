package to.etc.domui.test.ui.componenterrors;

import org.junit.Assert;
import org.junit.Test;
import to.etc.domui.playwright.core.AbstractPlaywrightTest;
import to.etc.domui.playwright.core.ScreenInspector;
import to.etc.domuidemo.pages.test.componenterrors.LookupInput2TestPage;

import java.awt.image.BufferedImage;

/**
 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
 * Created on 25-8-17.
 */
public class ITTestLookupInput2 extends AbstractPlaywrightTest {
	/**
	 * The page contains a mandatory LookupInput2. The 1st one with a text, the second without,
	 * plus a validate button to check data.
	 *
	 * @throws Exception
	 */
	@Test
	public void testShowBindingError() throws Exception {
		wd().openScreen(LookupInput2TestPage.class);

		// Pressing validate should make the 2nd editor be with an error background
		wd().cmd().click().on("button_validate");

		ScreenInspector inspector = wd().screenInspector();
		BufferedImage bi = inspector.elementScreenshot(wd().byId("one"));
		Assert.assertTrue("The background of the control should be red because it is in error", TestHelper.isReddish(bi));

		//-- Reload the screen, and it should remain red
		wd().refresh();

		inspector = wd().screenInspector();
		bi = inspector.elementScreenshot(wd().byId("one"));
		Assert.assertTrue("The background of the control should be red because it is in error after screen refresh", TestHelper.isReddish(bi));
	}

	/**
	 * Bug: when a LookupInput2.value is bound and the input is mandatory, clicking the lookup
	 * button will put the component in error state.
	 */
	@Test
	public void testBindingShouldNotThrowErrorOnLookup() throws Exception {
		wd().openScreen(LookupInput2TestPage.class);

		wd().cmd().click().on("one-lookup");

		//-- The lookup cannot be in error state.
		wd().expect("one").not().containsClass("ui-input-err");
	}
}
