package to.etc.domuidemo.pages.test.uitest.test;

import org.junit.Test;
import to.etc.domui.playwright.core.AbstractPlaywrightTest;

/**
 * The order entry page, tested through its page object: the test says what it
 * does, and every selector sits in the generated page object instead of in the
 * test. Compare with {@link ITOrderEntry}, which does the same without one.
 *
 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
 */
public class ITOrderEntryPageObject extends AbstractPlaywrightTest {
	@Test
	public void orderingSaysWhatWasOrdered() throws Exception {
		POOrderEntryTestPage page = new POOrderEntryTestPage(wd());
		page.open();

		page.customer().setValue("Ozymandias");
		page.shipping().setValue("Express");
		page.copies().setValue("2");
		page.order("Revolver");

		page.answer().expect().hasText("Ozymandias ordered 2 x Revolver, Express, total 34.95");
	}

	@Test
	public void theBasketShowsWhatIsForSale() throws Exception {
		POOrderEntryTestPage page = new POOrderEntryTestPage(wd());
		page.open();

		page.basket().expectRows().hasCount(3);
		page.basket().row(0).album().expect().hasText("Rubber Soul");
		page.basket().row(0).priceEach().expect().hasText("14.95");
	}

	@Test
	public void anEmptyCustomerStopsTheOrder() throws Exception {
		POOrderEntryTestPage page = new POOrderEntryTestPage(wd());
		page.open();

		page.order("Revolver");

		page.answer().expect().hasText("Nothing ordered yet");
	}
}
