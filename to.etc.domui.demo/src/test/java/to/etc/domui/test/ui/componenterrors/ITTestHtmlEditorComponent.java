package to.etc.domui.test.ui.componenterrors;

import org.junit.Assert;
import org.junit.Test;
import com.microsoft.playwright.Locator;
import to.etc.domui.playwright.core.AbstractPlaywrightTest;
import to.etc.domui.playwright.core.ScreenInspector;
import to.etc.domuidemo.pages.test.componenterrors.HtmlEditorTestPage;

import java.awt.image.BufferedImage;

/**
 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
 * Created on 25-8-17.
 */
public class ITTestHtmlEditorComponent extends AbstractPlaywrightTest {
	/**
	 * The page contains 2 mandatory html editors. The 1st one with a text, the second without,
	 * plus a validate button to check data.
	 *
	 * @throws Exception
	 */
	@Test
	public void testShowBindingError() throws Exception {
		wd().openScreen(HtmlEditorTestPage.class);

		// Pressing validate should make the 2nd editor be with an error background
		wd().cmd().click().on("button_validate");

		ScreenInspector inspector = wd().screenInspector();
		Locator two = findEditorElement("twoText");
		BufferedImage bi = inspector.elementScreenshot(two);
		//ImageIO.write(bi, "png", new File("/tmp/test.png"));
		Assert.assertTrue("The background of the control should be red because it is in error", TestHelper.isReddish(bi));

		//-- Reload the screen, and it should remain red
		wd().refresh();

		inspector = wd().screenInspector();
		two = findEditorElement("twoText");
		bi = inspector.elementScreenshot(two);
		//ImageIO.write(bi, "png", new File("/tmp/test.png"));
		Assert.assertTrue("The background of the control should be red because it is in error after screen refresh", TestHelper.isReddish(bi));
	}

	/**
	 * The iframe the html editor with this test id shows its text in.
	 */
	private Locator findEditorElement(String testid) {
		String id = wd().getAttribute(testid, "id");
		return wd().locator("[id='" + id + "-wysiwyg-iframe']");
	}

}
