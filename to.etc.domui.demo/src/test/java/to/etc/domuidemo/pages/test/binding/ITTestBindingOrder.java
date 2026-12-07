package to.etc.domuidemo.pages.test.binding;

import org.junit.Ignore;
import org.junit.Test;
import com.microsoft.playwright.Locator;
import to.etc.domui.playwright.core.AbstractPlaywrightTest;
import to.etc.domuidemo.pages.test.binding.conversion.BindingConversionTestForm;
import to.etc.domuidemo.pages.test.binding.order1.BindingTypeForm1;
import to.etc.domuidemo.pages.test.binding.order1.DoNotBindControlDottedTestPage;
import to.etc.domuidemo.pages.test.binding.order1.TestBindingOrder1;

/**
 * Integration Test to check for binding order being obeyed.
 *
 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
 *         Created on 15-3-17.
 */
final public class ITTestBindingOrder extends AbstractPlaywrightTest {
	/** The selected option of the select with this test id. */
	private Locator selected(String testid) {
		return wd().byId(testid).locator("option:checked");
	}

	/**
	 * Two bindings that influence each order should work.
	 * https://etc.to/confluence/display/DOM/Tests%3A+data+binding
	 */
	@Test
	public void testBinding1() throws Exception {
		wd().openScreen(TestBindingOrder1.class);

		//-- Switching country should switch city
		wd().select("country", "Netherlands");
		wd().expect(selected("city")).hasText("Amsterdam");

		wd().select("country", "USA");
		wd().expect(selected("city")).hasText("New York");

		//-- Switching city to a city in another country should  change country
		wd().select("city", "Lelystad");
		wd().expect(selected("country")).hasText("Netherlands");

		//-- Switching city to another in the same country
		wd().select("city", "Amsterdam");
		wd().expect(selected("country")).hasText("Netherlands");
	}


	/**
	 * Binding between property and control of different type must result in an error.
	 */
	@Ignore("JAVA9")
	@Test
	public void testBindingTypes1() throws Exception {
		wd().openScreen(BindingTypeForm1.class);
		wd().expect(wd().locator(".exc-exception-type")).containsText("BindingDefinitionException");
	}


	/*----------------------------------------------------------------------*/
	/*	CODING:	BindingConversionTestForm									*/
	/*----------------------------------------------------------------------*/

	/**
	 * When we just press "click" without entering anything we should have an empty "value". This caused a NPE
	 * before.
	 */
	@Test
	public void testBindingConverter1() throws Exception {
		wd().openScreen(BindingConversionTestForm.class);
		wd().cmd().click().on("button_click");
		wd().expect("result").isEmpty();
	}

	/**
	 * Enter 123 must properly get a new value 123 after binding.
	 */
	@Test
	public void testBindingConverter2() throws Exception {
		wd().openScreen(BindingConversionTestForm.class);
		wd().cmd().type("123").on("value", "input");
		wd().cmd().click().on("button_click");
		wd().expect("result").hasText("123");
	}

	/**
	 * Enter 123abc must cause a binding error.
	 * @throws Exception
	 */
	@Test
	public void testBindingConverter3() throws Exception {
		wd().openScreen(BindingConversionTestForm.class);
		wd().cmd().type("123abc").on("value", "input");
		wd().cmd().click().on("button_click");
		wd().expect(wd().locator(".ui-emd-error")).containsText("123abc");
	}

	/**
	 * When logic moves a new value to the property the control must show that value.
	 * @throws Exception
	 */
	@Test
	public void testBindingConverter4() throws Exception {
		wd().openScreen(BindingConversionTestForm.class);
		wd().cmd().click().on("button_setvalue");
		wd().expect(wd().byId("value", "input")).hasValue("987");
	}

	/**
	 * When logic moves null as a value to the property the control must clear itself.
	 * @throws Exception
	 */
	@Test
	public void testBindingConverter5() throws Exception {
		wd().openScreen(BindingConversionTestForm.class);

		//-- First enter 123
		wd().cmd().type("123").on("value", "input");
		wd().cmd().click().on("button_click");
		wd().expect("result").hasText("123");
		wd().cmd().click().on("button_setnull");

		wd().expect(wd().byId("value", "input")).hasValue("");
	}

	/**
	 * See https://etc.to/confluence/x/GYA-/
	 */
	@Ignore("JAVA9")
	@Test
	public void testDoNotBindDottedControlPath() throws Exception {
		wd().openScreen(DoNotBindControlDottedTestPage.class);
		wd().expect(wd().locator(".exc-exception-type")).containsText("ProgrammerErrorException");
	}

}
