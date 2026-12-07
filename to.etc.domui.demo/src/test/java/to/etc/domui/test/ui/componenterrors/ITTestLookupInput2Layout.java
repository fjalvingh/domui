package to.etc.domui.test.ui.componenterrors;

import com.microsoft.playwright.Locator;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Ignore;
import org.junit.Test;
import to.etc.domui.playwright.core.AbstractPlaywrightTest;
import to.etc.domuidemo.pages.test.componenterrors.LookupInput2TestPage;

/**
 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
 * Created on 25-8-17.
 */
public class ITTestLookupInput2Layout extends AbstractPlaywrightTest {
	public ITTestLookupInput2Layout() {
	}

	@Before
	public void initializeScreen() throws Exception {
		wd().openScreenIf(this, LookupInput2TestPage.class);
	}

	@Ignore("While redesigning")
	@Test
	public void testOneLineForOne() throws Exception {
		//-- Both one and two must use only one line
		Locator one = wd().byId("one");
		Assert.assertTrue("Control one must span one line", AbstractLayoutTest.box(one).height < 30);
	}

	@Ignore("While redesigning")
	@Test
	public void testOneLineForTwo() throws Exception {
		Locator two = wd().byId("two");
		Assert.assertTrue("Control two must span one line", AbstractLayoutTest.box(two).height < 30);
	}

	@Ignore("Fails currently")
	@Test
	public void testOneCannotHaveInput() throws Exception {
		//-- One must not contain an input
		Locator one = wd().byId("one");
		wd().expect(one.locator("input")).hasCount(0);
	}

	@Test
	public void testTwoMustHaveInput() throws Exception {
		//-- Two MUST have an input
		Locator two = wd().byId("two");
		wd().expect(two.locator("input")).hasCount(1);
	}

	@Ignore("While redesigning")
	@Test
	public void labelMustBeAlignedOne() throws Exception {
		Locator one = wd().byId("one");
		Locator label = AbstractLayoutTest.findFormLabelFor(one);
		Assert.assertEquals("Label and control for ONE must be on same Y", AbstractLayoutTest.box(label).y, AbstractLayoutTest.box(one).y, 0.0);
	}

	@Ignore("While redesigning")
	@Test
	public void labelMustBeAlignedTwo() throws Exception {
		Locator two = wd().byId("two");
		Locator label = AbstractLayoutTest.findFormLabelFor(two);

		Assert.assertEquals("Label and control for TWO must be on same Y", AbstractLayoutTest.box(label).y, AbstractLayoutTest.box(two).y, 0.0);
	}

	@Ignore("While redesigning")
	@Test
	public void labelMustBeAlignedFontTwo() throws Exception {
		Locator two = wd().byId("two");
		Locator label = AbstractLayoutTest.findFormLabelFor(two);
		Assert.assertEquals("Label and control for TWO must be on same Y", AbstractLayoutTest.box(label).y, AbstractLayoutTest.box(two).y, 0.0);
	}
}
