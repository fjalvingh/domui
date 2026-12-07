package to.etc.domui.test.ui.componenterrors;

import org.junit.Assert;
import org.junit.Test;
import to.etc.domui.playwright.core.ScreenInspector;
import to.etc.domuidemo.pages.test.componenterrors.Text2LayoutTestPage;

import java.awt.image.BufferedImage;

/**
 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
 * Created on 6-10-17.
 */
public class ITTestText2Behavior extends AbstractLayoutTest {
	@Override
	public void initializeScreen() throws Exception {
		wd().openScreenIf(this, Text2LayoutTestPage.class);
		//wd().cmd().type("aaaaaaaaa").on("two", "input");
		//wd().wait(By.className("ui-lui-popup"));
		//wd().cmd().type("aaaaaaaaa").on("four", "input");
	}


	@Test
	public void testBigDecimalValue() {
		wd().expect(wd().byId("t31", "input")).hasValue("123.45");
	}

	@Test
	public void testBigDecimalShouldNotAcceptLetters() {
		wd().cmd().type("abc").on("t31", "input");
		wd().expect(wd().byId("t31", "input")).hasValue("");				// Letters are refused by the input
	}

	@Test
	public void testIntegerShouldNotAcceptLetters() {
		wd().cmd().type("abc").on("t22", "input");
		wd().expect(wd().byId("t22", "input")).hasValue("");
	}

	@Test
	public void testIntegerMustAcceptNumbers() {
		wd().cmd().type("8754").on("t22", "input");
		wd().expect(wd().byId("t22", "input")).hasValue("8754");
	}

	@Test
	public void mandatoryMustShowError() throws Exception {
		wd().cmd().click().on("button_validate");
		wd().expect("t20").containsClass("ui-input-err");

		ScreenInspector inspector = wd().screenInspector();
		BufferedImage bi = inspector.elementScreenshot(wd().byId("t20"));
		//ImageIO.write(bi, "png", new File("/tmp/test.png"));
		Assert.assertTrue("The background of the control should be red because it is in error after screen refresh", TestHelper.isReddish(bi));
	}
}
