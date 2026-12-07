package to.etc.domuidemo.pages.test.binding;

import org.junit.Test;
import to.etc.domui.playwright.core.AbstractPlaywrightTest;
import to.etc.domuidemo.pages.test.binding.binderrors.BindvalidationErrorPage;


/**
 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
 * Created on 10-11-22.
 */
final public class ITBindValidationError extends AbstractPlaywrightTest {
	@Test
	public void testValidationErrorIsShown() throws Exception {
		wd().openScreen(BindvalidationErrorPage.class);

		//-- Initially the value shown must be "bad"
		wd().expect("text").hasValue("bad");

		//-- Now: enter another (incorrect) value
		String incorrectValue = "incorrect";
		wd().cmd().type(incorrectValue).on("text");
		wd().cmd().click().on("click");

		//-- We should have a failure
		wd().expect(wd().locator(".test-failed")).isAttached();

		//-- And the incorrect value entered should still be seen in the control
		wd().expect("text").hasValue(incorrectValue);
	}
}
