package to.etc.domuidemo.pages.test.proxies.test;

import org.junit.Test;
import to.etc.domui.playwright.core.AbstractPlaywrightTest;
import to.etc.domuidemo.pages.test.proxies.ProxyTestPage1.MyValues;

/**
 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
 * Created on 28-12-21.
 */
public class ITTestProxiesPage1 extends AbstractPlaywrightTest {
	@Test
	public void testText2() throws Exception {
		POProxyTestPage1 page = new POProxyTestPage1(wd());
		page.open();
		page.text2().expectInput().hasValue("");			// Initial content must be empty

		page.text2().setValue("Hello");
		page.text2().expectInput().hasValue("Hello");

		page.text2().expectInput().isEditable();
		page.text2().expectInput().isEnabled();
		page.text2().expect().isVisible();
	}

	@Test
	public void testFixed2() throws Exception {
		POProxyTestPage1 page = new POProxyTestPage1(wd());
		page.open();
		page.cf2().expectSelected().hasText("");			// Initial content must be empty

		page.cf2().setValue("Ozymandias");
		page.cf2().expectSelected().hasText("Ozymandias");

		page.cf2().expectInput().isEditable();
		page.cf2().expectInput().isEnabled();
		page.cf2().expect().isVisible();
	}

	@Test
	public void testCheckboxButton() throws Exception {
		POProxyTestPage1 page = new POProxyTestPage1(wd());
		page.open();
		page.cbb().expectInput().not().isChecked();		// Initially false

		page.cbb().setValue(Boolean.TRUE);
		page.cbb().expectInput().isChecked();

		page.cbb().click();
		page.cbb().expectInput().not().isChecked();		// Click on true must make it false
	}

	@Test
	public void testCheckbox() throws Exception {
		POProxyTestPage1 page = new POProxyTestPage1(wd());
		page.open();
		page.checkbox().expectInput().not().isChecked();	// Initially false

		page.checkbox().setValue(Boolean.TRUE);
		page.checkbox().expectInput().isChecked();

		page.checkbox().click();
		page.checkbox().expectInput().not().isChecked();	// Click on true must make it false
	}

	@Test
	public void testDefaultButton() throws Exception {
		POProxyTestPage1 page = new POProxyTestPage1(wd());
		page.open();

		page.defbtn().click();
		page.getDefaultButtonValue().expect().hasText("Ping");

		page.defbtn().click();
		page.getDefaultButtonValue().expect().hasText("Pong");
	}

	@Test
	public void testRadioGroup() throws Exception {
		POProxyTestPage1 page = new POProxyTestPage1(wd());
		page.open();

		for(MyValues value : MyValues.values())
			page.ragrou().expectButton(value).not().isChecked();		// Initially nothing is selected

		page.ragrou().setValue(MyValues.Ozymandias);
		page.ragrou().expectButton(MyValues.Ozymandias).isChecked();
	}
}
