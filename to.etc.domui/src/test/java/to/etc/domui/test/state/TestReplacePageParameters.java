package to.etc.domui.test.state;

import org.eclipse.jdt.annotation.NonNull;
import org.eclipse.jdt.annotation.Nullable;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import to.etc.domui.autotest.IDomUITestInfo;
import to.etc.domui.autotest.TestRequestResponse;
import to.etc.domui.autotest.TestServerSession;
import to.etc.domui.dom.html.Page;
import to.etc.domui.dom.html.UrlPage;
import to.etc.domui.server.DomApplication;
import to.etc.domui.server.RequestContextImpl;
import to.etc.domui.state.IPageParameters;
import to.etc.domui.state.PageParameters;
import to.etc.domui.state.UIContext;
import to.etc.domui.testsupport.TUtilDomUI;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * A page replaces its parameters without leaving it ({@link Page#replacePageParameters(IPageParameters)}): the new
 * parameters are locked and keep what came from the request, the page then matches a request for the new URL and no
 * longer one for the old URL, and the browser is told the URL a redirect would use.
 */
public class TestReplacePageParameters {
	private static final String URL_CONTEXT = "app/";

	private Page m_page;

	@Before
	public void setUp() throws Exception {
		PageParameters pp = new PageParameters("check", "NEW", "table", "12");
		pp.setUrlContextString(URL_CONTEXT);
		m_page = TUtilDomUI.createPage(UrlPage.class, pp);

		DomApplication application = TUtilDomUI.getApplication();
		IDomUITestInfo info = new IDomUITestInfo() {
			@Override
			public @NonNull DomApplication getApplication() {
				return application;
			}

			@Override
			public @NonNull String getUserAgent() {
				return "Mozilla/5.0 (X11; Linux x86_64; rv:120.0) Gecko/20100101 Firefox/120.0";
			}

			@Override
			public @NonNull String getApplicationHost() {
				return "http://localhost/";
			}

			@Override
			public @NonNull String getWebappContext() {
				return "";
			}

			@Override
			public @Nullable String getRemoteUser() {
				return null;
			}
		};
		TestRequestResponse rr = new TestRequestResponse(new TestServerSession(), info, "/", "");
		UIContext.internalSet(new RequestContextImpl(rr, application, TUtilDomUI.getAppSession()));
		UIContext.internalSet(m_page);
	}

	@After
	public void tearDown() {
		UIContext.internalClear();
	}

	@Test
	public void theNewParametersAreLockedAndKeepTheRequestParts() throws Exception {
		IPageParameters old = m_page.getPageParameters();
		m_page.getBody().replaceUrlParameters("check", "42");

		IPageParameters pp = m_page.getPageParameters();
		assertTrue(pp.isReadOnly());
		assertEquals("42", pp.getString("check"));
		assertFalse(pp.hasParameter("table"));
		assertEquals(URL_CONTEXT, pp.getUrlContextString());
		assertEquals(old.getBrowserVersion(), pp.getBrowserVersion());
		assertEquals(old.getThemeVariantName(), pp.getThemeVariantName());
		try {
			((PageParameters) pp).addParameter("x", "y");
			fail("The replaced parameters can be changed");
		} catch(IllegalStateException x) {
			//-- Expected
		}
	}

	/**
	 * The page stack finds a page by equal parameters ({@code WindowSession.findInPageStack}): a request for the new
	 * URL must match, one for the old URL must not.
	 */
	@Test
	public void theParametersMatchTheNewUrlOnly() throws Exception {
		m_page.getBody().replaceUrlParameters(new PageParameters("check", "42"));

		PageParameters newRequest = new PageParameters("check", "42");
		newRequest.setUrlContextString(URL_CONTEXT);
		assertEquals(newRequest, m_page.getPageParameters());

		PageParameters oldRequest = new PageParameters("check", "NEW", "table", "12");
		oldRequest.setUrlContextString(URL_CONTEXT);
		assertFalse(oldRequest.equals(m_page.getPageParameters()));
	}

	@Test
	public void theBrowserGetsTheNewUrlWithoutHistoryEntry() throws Exception {
		m_page.getBody().replaceUrlParameters("check", "42");
		StringBuilder js = m_page.internalFlushAppendJS();
		assertNotNull(js);
		String script = js.toString();
		assertTrue(script, script.contains("history.replaceState(history.state, '', "));
		assertTrue(script, script.contains("$cid=" + m_page.getConversation().getFullId()));
		assertTrue(script, script.contains("check=42"));
		assertFalse(script, script.contains("table="));
		assertTrue(script, script.contains(UrlPage.class.getName()));
	}

	@Test
	public void onlyTheCurrentPageCanReplaceItsParameters() throws Exception {
		Page other = TUtilDomUI.createPage(UrlPage.class, new PageParameters("check", "NEW"));
		try {
			other.getBody().replaceUrlParameters("check", "42");
			fail("A page that is not the current page replaced its parameters");
		} catch(IllegalStateException x) {
			assertEquals("NEW", other.getPageParameters().getString("check"));
		}
		assertNull(m_page.getPageParameters().getString("x", null));
	}
}
