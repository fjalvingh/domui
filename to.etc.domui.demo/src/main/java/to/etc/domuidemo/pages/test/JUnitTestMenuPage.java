package to.etc.domuidemo.pages.test;

import to.etc.domui.dom.html.Div;
import to.etc.domui.dom.html.HTag;
import to.etc.domuidemo.pages.MenuPage;
import to.etc.domuidemo.pages.test.binding.binderrors.TestSearchAsYouTypeBindingPage;
import to.etc.domuidemo.pages.test.binding.buildorder.BuildOrderPage;
import to.etc.domuidemo.pages.test.binding.conversion.BindingConversionTestForm;
import to.etc.domuidemo.pages.test.binding.order1.BindingTypeForm1;
import to.etc.domuidemo.pages.test.binding.order1.DoNotBindControlDottedTestPage;
import to.etc.domuidemo.pages.test.binding.order1.TestBindingOrder1;
import to.etc.domuidemo.pages.test.componenterrors.Form4LayoutTestPage;
import to.etc.domuidemo.pages.test.componenterrors.HtmlEditorTestPage;
import to.etc.domuidemo.pages.test.componenterrors.LookupInput2TestPage;
import to.etc.domuidemo.pages.test.componenterrors.SearchPanel1TestPage;
import to.etc.domuidemo.pages.test.componenterrors.SearchPanel2TestPage;
import to.etc.domuidemo.pages.test.componenterrors.Text2LayoutTestPage;
import to.etc.domuidemo.pages.test.proxies.ProxyTestPage1;
import to.etc.domuidemo.pages.test.rxjava.RxTimePage;
import to.etc.domuidemo.pages.test.state.ReplaceUrlParametersPage;
import to.etc.domuidemo.pages.test.uitest.OrderEntryTestPage;

/**
 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
 * Created on 30-8-17.
 */
public class JUnitTestMenuPage extends MenuPage {
	public JUnitTestMenuPage() {
		super("Test Pages");
	}

	@Override public void createContent() throws Exception {
		Div panel = new Div("dm-expl-panel");
		add(panel);
		panel.add(new HTag(1, "What are these pages about?"));
		Div ip = new Div("dm-expl");
		panel.add(ip);
		ip.add("These pages are used in JUnit and Playwright tests to check whether DomUI works as it should");

		addCaption("Data Binding test pages");
		addLink(BuildOrderPage.class, "Build order should not influence values used by bindings");
		addLink(BindingConversionTestForm.class, "Converting bindings should convert and properly send conversion errors as binding errors");
		addLink(TestBindingOrder1.class, "Bindings that depend on each other should work");
		addLink(BindingTypeForm1.class, "Binding between different types must show an error");
		addLink(DoNotBindControlDottedTestPage.class, "Binding a generic control's value as a dotted path (value.id) should throw an exception");

		addCaption("forms and components");
		addLink(Form4LayoutTestPage.class, "Form4 vertical form builder layout");
		addLink(Text2LayoutTestPage.class, "Text2 layout");
		addLink(SearchPanel1TestPage.class, "SearchPanel: clear and search with lookup controls that are not mandatory");
		addLink(SearchPanel2TestPage.class, "SearchPanel: clear with mandatory lookup controls that have no clearInput");

		addCaption("Component test pages");
		addLink(HtmlEditorTestPage.class, "Test htmleditor");
		addLink(LookupInput2TestPage.class, "Test LookupInput2");
		addLink(RowRendererFactoryTest.class, "A factory that is not editable, should be editable by default");
		addLink(TestSearchAsYouTypeBindingPage.class, "SearchAsYouType binding without exceptions");
		addLink(Click2HandlerPage.class, "A click handler that gets the click position and the modifier keys");
		addLink(AddRemoveClickHandlerPage.class, "A click handler added to and removed from a rendered node");
		addLink(ReplaceUrlParametersPage.class, "A page replaces its URL parameters without leaving the page");
		addLink(RxTimePage.class, "RxJava: the subscription must be disposed when the page is destroyed");

		addCaption("Pages the testing documentation walks through");
		addLink(OrderEntryTestPage.class, "Order entry: the page the \"Testing\" documentation writes its tests against");
		addLink(ProxyTestPage1.class, "Every component that has a page object proxy, on one page");
	}
}
