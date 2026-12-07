package to.etc.domuidemo.pages.test.uitest.test;

import org.junit.Test;
import to.etc.domui.webdriver.core.AbstractWebDriverTest;
import to.etc.domuidemo.pages.test.uitest.OrderEntryTestPage;

/**
 * The order entry page, tested with the WebDriver connector alone: every
 * element is addressed by its testid or by a css selector written here. The
 * same two tests written against the generated page object are in
 * {@link ITOrderEntryPageObject}.
 *
 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
 */
public class ITOrderEntry extends AbstractWebDriverTest {
	/** The Order link of the second row of the basket. */
	static private final String ORDER_REVOLVER = "*[testid='basket'] tbody tr:nth-child(2) a";

	@Test
	public void orderingSaysWhatWasOrdered() throws Exception {
		wd().openScreen(OrderEntryTestPage.class);

		wd().cmd().type("Ozymandias").on("customer", "input");
		wd().cmd().click().on(wd().locator(ORDER_REVOLVER));

		wd().expect("answer").hasText("Ozymandias ordered 1 x Revolver, Standard, total 16.45");
	}

	@Test
	public void anEmptyCustomerStopsTheOrder() throws Exception {
		wd().openScreen(OrderEntryTestPage.class);

		wd().cmd().click().on(wd().locator(ORDER_REVOLVER));

		//-- The mandatory customer field reports itself, and the handler never got past it.
		wd().expect("customer").containsClass("ui-input-err");
		wd().expect("answer").hasText("Nothing ordered yet");
	}
}
