package to.etc.domui.webdriver.core;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Dialog;
import com.microsoft.playwright.ElementHandle;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.TimeoutError;
import com.microsoft.playwright.assertions.LocatorAssertions;
import com.microsoft.playwright.assertions.PlaywrightAssertions;
import com.microsoft.playwright.impl.driver.Driver;
import com.microsoft.playwright.options.KeyboardModifier;
import com.microsoft.playwright.options.SelectOption;
import com.microsoft.playwright.options.WaitForSelectorState;
import org.eclipse.jdt.annotation.NonNull;
import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.junit.Assert;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import to.etc.domui.annotations.UIPage;
import to.etc.domui.dom.html.UrlPage;
import to.etc.domui.server.PageUrlMapping;
import to.etc.domui.server.PageUrlMapping.UrlAndParameters;
import to.etc.domui.state.PageParameters;
import to.etc.domui.util.DomUtil;
import to.etc.domui.webdriver.poproxies.AbstractCpComponent;
import to.etc.domui.webdriver.poproxies.ICpWithElement;
import to.etc.function.IExecute;
import to.etc.util.StringTool;
import to.etc.webapp.testsupport.TUtilTestProperties;
import to.etc.webapp.testsupport.TestProperties;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;

/**
 * The connection between a test and the browser it drives. It is built on Playwright,
 * and adds what DomUI needs on top of that: opening a DomUI page by its class, and
 * waiting for DomUI's AJAX traffic to settle after an action.
 *
 * <h2>Lifecycle</h2>
 * Each thread gets one Playwright instance with one launched browser, which is kept for
 * the life of the JVM. Each test gets a new, empty browser context (cookies, storage and
 * all pages) with a single page in it: {@link #reset()} throws the previous one away, and
 * {@link #page()} creates a fresh one when it is first needed.
 *
 * <h2>Synchronisation</h2>
 * Playwright waits for an element to be ready before it acts on it. What it cannot know
 * is when DomUI's server round trip, started by that action, is finished. So every
 * action done through this class ends with {@link #waitForIdle()}, which waits until
 * DomUI's "UI blocked" overlay is gone. Checks should use the retrying assertions of
 * {@link #expect(Locator)} instead of reading a value once.
 *
 * <h2>Test properties</h2>
 * <dl>
 *	<dt>webdriver.url</dt><dd>The base URL of the application; required.</dd>
 *	<dt>webdriver.hub</dt><dd>browser[@ws-endpoint]: the browser ({@link BrowserModel}), and optionally
 *		the websocket endpoint of a remote Playwright server to connect to. Default "chrome".</dd>
 *	<dt>webdriver.waittimeout</dt><dd>The time an action may wait for its element, in seconds. Default 30.</dd>
 *	<dt>webdriver.asserttimeout</dt><dd>The time an assertion may wait to become true, in seconds. Default 15.</dd>
 *	<dt>forcelocale</dt><dd>The browser's locale as a language tag; default en-US.</dd>
 * </dl>
 */
@NonNullByDefault
final public class WebDriverConnector {
	private static final Logger LOG = LoggerFactory.getLogger(WebDriverConnector.class);

	public static final String PAGENAME_PARAMETER = "pagename";

	/** The attribute DomUI renders the test id of a node in. */
	public static final String TESTID_ATTRIBUTE = "testid";

	/** Matches the overlay DomUI puts over the page while a request to the server runs. */
	static private final String UI_BLOCKED_SELECTOR = ".ui-io-blk, .ui-io-blk2";

	/** Matches the body of a DomUI page, or that of the login page that can come instead. */
	static private final String DOMUI_BODY_SELECTOR = "body[id='_1'], #loginPageBody";

	static private final int DEFAULT_VIEWPORT_WIDTH = 1280;

	static private final int DEFAULT_VIEWPORT_HEIGHT = 1024;

	static private final List<WebDriverConnector> m_connectorList = new ArrayList<>();

	static private final ThreadLocal<WebDriverConnector> m_threadConnector = new ThreadLocal<>();

	static private final String SKIP_BROWSER_DOWNLOAD = "PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD";

	/** Playwright never downloads browsers by itself: see {@link #installBrowser(BrowserModel)}. */
	static private final Map<String, String> PLAYWRIGHT_ENV = Map.of(SKIP_BROWSER_DOWNLOAD, "1");

	/** The browsers installed (or found installed) by this JVM. */
	static private final Set<String> m_installedBrowsers = new TreeSet<>();

	static private boolean m_jvmExitHandlerRegistered;

	private final Playwright m_playwright;

	private final Browser m_browser;

	/**
	 * The base of the application URL, to which page names will be appended.
	 */
	private final String m_applicationURL;

	private final BrowserModel m_browserModel;

	private final Locale m_locale;

	private final int m_waitTimeoutMillis;

	@Nullable
	private BrowserContext m_context;

	@Nullable
	private Page m_page;

	private int m_viewportWidth = DEFAULT_VIEWPORT_WIDTH;

	private int m_viewportHeight = DEFAULT_VIEWPORT_HEIGHT;

	private volatile boolean m_closed;

	/** The messages of the javascript dialogs (alert, confirm) that appeared since the last {@link #takeDialogMessages()}. */
	private final List<String> m_dialogMessageList = new ArrayList<>();

	@Nullable
	private Class<?> m_lastTestClass;

	@Nullable
	private Class<? extends UrlPage> m_lastTestPageClass;

	@Nullable
	private String m_lastTestPage;

	@Nullable
	private IWdUrlCalculator m_openScreenUrlCalculator;

	private WebDriverConnector(Playwright playwright, Browser browser, BrowserModel browserModel, String applicationURL, Locale locale, int waitTimeoutMillis) {
		m_playwright = playwright;
		m_browser = browser;
		m_browserModel = browserModel;
		m_applicationURL = applicationURL;
		m_locale = locale;
		m_waitTimeoutMillis = waitTimeoutMillis;
	}

	/**
	 * Returns the connector for this thread, reset to a clean state. The first call in a
	 * thread starts Playwright and the browser.
	 */
	static public WebDriverConnector get() throws Exception {
		WebDriverConnector wd = m_threadConnector.get();
		if(null != wd && !wd.m_closed) {
			wd.reset();
			return wd;
		}
		registerExitHandler();

		TestProperties p = TUtilTestProperties.getTestProperties();
		String appURL = p.getProperty("webdriver.url");
		if(null == appURL || StringTool.isBlank(appURL))
			throw new IllegalStateException("The webdriver.url parameter is not present in (a) test properties file");
		if(!appURL.endsWith("/"))
			appURL += "/";

		//-- browser[@ws-endpoint]: without an endpoint the browser is launched locally.
		String hub = Objects.requireNonNull(p.getProperty("webdriver.hub", "chrome"));
		int pos = hub.indexOf('@');
		String browserName = pos > 0 ? hub.substring(0, pos) : hub;
		String endpoint = pos > 0 ? hub.substring(pos + 1) : null;
		BrowserModel browserModel = BrowserModel.get(browserName);

		String forceLocale = p.getProperty("forcelocale");
		Locale locale = null == forceLocale ? Locale.US : Locale.forLanguageTag(forceLocale);
		int waitTimeoutMillis = readSeconds(p, "webdriver.waittimeout", 30) * 1000;
		PlaywrightAssertions.setDefaultAssertionTimeout(readSeconds(p, "webdriver.asserttimeout", 15) * 1000.0);

		if(null == endpoint)
			installBrowser(browserModel);
		Playwright playwright = Playwright.create(new Playwright.CreateOptions().setEnv(PLAYWRIGHT_ENV));
		try {
			playwright.selectors().setTestIdAttribute(TESTID_ATTRIBUTE);
			BrowserType browserType = browserModel.getBrowserType(playwright);
			Browser browser;
			if(null == endpoint) {
				browser = browserType.launch(new BrowserType.LaunchOptions().setHeadless(browserModel.isHeadless()));
			} else {
				browser = browserType.connect(endpoint);
			}
			LOG.info("Playwright: using " + browserType.name() + " " + browser.version() + (null == endpoint ? "" : " at " + endpoint) + ", locale " + locale.toLanguageTag());

			wd = new WebDriverConnector(playwright, browser, browserModel, appURL, locale, waitTimeoutMillis);
		} catch(RuntimeException x) {
			playwright.close();
			throw x;
		}
		synchronized(m_connectorList) {
			m_connectorList.add(wd);
		}
		m_threadConnector.set(wd);
		return wd;
	}

	/**
	 * Installs the browser that the tests use, if it is not installed yet. By itself Playwright
	 * downloads <i>all</i> its browsers on first use, and its installer writes its progress to the
	 * stdout of the test JVM, which Surefire and Failsafe use to talk to that JVM. So Playwright
	 * is started with its download switched off ({@link #PLAYWRIGHT_ENV}), and this runs the
	 * installer the way Playwright's own CLI does, for the one browser, with its output captured.
	 * Setting PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD in the environment skips this, for a machine
	 * where the browser is installed some other way.
	 */
	static synchronized private void installBrowser(BrowserModel model) throws Exception {
		String name = model.getInstallName();
		if(null != System.getenv(SKIP_BROWSER_DOWNLOAD) || !m_installedBrowsers.add(name))
			return;

		Driver driver = Driver.ensureDriverInstalled(PLAYWRIGHT_ENV, Boolean.FALSE);
		ProcessBuilder pb = driver.createProcessBuilder();
		pb.command().add("install");
		pb.command().add(name);
		pb.redirectErrorStream(true);
		Process process = pb.start();
		String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
		int exitCode = process.waitFor();
		if(exitCode != 0)
			throw new IllegalStateException("Installing the Playwright browser '" + name + "' failed with exit code " + exitCode + ":\n" + output);
		if(!output.isBlank())
			LOG.info("Playwright: installed browser " + name);
	}

	static private int readSeconds(TestProperties p, String name, int defaultSeconds) {
		String value = Objects.requireNonNull(p.getProperty(name, Integer.toString(defaultSeconds)));
		try {
			return Integer.parseInt(value.trim());
		} catch(NumberFormatException x) {
			throw new IllegalArgumentException("The test property " + name + " must be a number of seconds, not '" + value + "'", x);
		}
	}

	/**
	 * Registers a JVM exit handler that closes all Playwright instances, which ends their browsers.
	 */
	static synchronized private void registerExitHandler() {
		if(m_jvmExitHandlerRegistered)
			return;
		Runtime.getRuntime().addShutdownHook(new Thread(WebDriverConnector::closeAll));
		m_jvmExitHandlerRegistered = true;
	}

	static private void closeAll() {
		List<WebDriverConnector> list;
		synchronized(m_connectorList) {
			list = new ArrayList<>(m_connectorList);
			m_connectorList.clear();
		}
		for(WebDriverConnector wd : list) {
			if(!wd.m_closed) {
				wd.m_closed = true;
				wd.m_playwright.close();
			}
		}
	}

	/**
	 * Throws away the browser context of the previous test, with its cookies, storage and
	 * pages, so that the next test starts with a new one. Settings changed by a test are
	 * returned to their defaults.
	 */
	public void reset() {
		BrowserContext context = m_context;
		m_context = null;
		m_page = null;
		if(null != context) {
			context.close();
		}
		m_lastTestClass = null;
		m_lastTestPageClass = null;
		m_lastTestPage = null;
		m_openScreenUrlCalculator = null;
		m_viewportWidth = DEFAULT_VIEWPORT_WIDTH;
		m_viewportHeight = DEFAULT_VIEWPORT_HEIGHT;
		synchronized(m_dialogMessageList) {
			m_dialogMessageList.clear();
		}
	}

	/**
	 * The page of the current test, created with a new browser context when it is first needed.
	 */
	public Page page() {
		Page page = m_page;
		if(null == page) {
			BrowserContext context = m_browser.newContext(new Browser.NewContextOptions()
				.setLocale(m_locale.toLanguageTag())
				.setViewportSize(m_viewportWidth, m_viewportHeight));
			context.setDefaultTimeout(m_waitTimeoutMillis);
			context.onDialog(this::handleDialog);
			page = context.newPage();
			m_context = context;
			m_page = page;
		}
		return page;
	}

	/**
	 * True when this test has opened a page; used to skip screenshots of a browser that was never used.
	 */
	public boolean hasPage() {
		return m_page != null;
	}

	public BrowserModel getBrowserModel() {
		return m_browserModel;
	}

	/**
	 * A javascript dialog would block the page. It is logged and accepted, and its message is
	 * kept so that a test can check it with {@link #takeDialogMessages()}.
	 */
	private void handleDialog(Dialog dialog) {
		String message = dialog.message();
		LOG.info("Browser " + dialog.type() + " dialog accepted: " + message);
		synchronized(m_dialogMessageList) {
			m_dialogMessageList.add(message);
		}
		dialog.accept();
	}

	/**
	 * Returns the messages of the javascript dialogs (alert, confirm, prompt) that appeared
	 * since the previous call, and forgets them. Dialogs are accepted as soon as they appear.
	 */
	public List<String> takeDialogMessages() {
		synchronized(m_dialogMessageList) {
			List<String> list = new ArrayList<>(m_dialogMessageList);
			m_dialogMessageList.clear();
			return list;
		}
	}

	public String getCurrentURL() {
		return page().url();
	}

	/**
	 * Set the size of the browser's viewport, for this test.
	 */
	public void setViewportSize(int width, int height) {
		m_viewportWidth = width;
		m_viewportHeight = height;
		Page page = m_page;
		if(null != page)
			page.setViewportSize(width, height);
	}

	/*--------------------------------------------------------------*/
	/*	CODING:	DomUI synchronisation.								*/
	/*--------------------------------------------------------------*/

	/**
	 * Wait until DomUI is not busy with a request to the server: its "UI blocked" overlay
	 * must be gone. Called after every action done through this class.
	 */
	public void waitForIdle() {
		page().locator(UI_BLOCKED_SELECTOR).first().waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.DETACHED));
	}

	/**
	 * Executes the action, then waits for DomUI to have received a response from the server.
	 */
	public void waitAnswer(IExecute action) throws Exception {
		Object replyId = replyId();
		action.execute();
		waitForReplyAfter(replyId);
	}

	/**
	 * DomUI's count of the responses it has handled.
	 */
	private Object replyId() {
		return page().evaluate("() => WebUI.getReplyId()");
	}

	/**
	 * Wait until DomUI has handled a response after the one counted by {@link #replyId()}.
	 */
	private void waitForReplyAfter(Object replyId) {
		page().waitForFunction("before => { try { return WebUI.getReplyId() !== before; } catch(x) { return false; } }", replyId,
			new Page.WaitForFunctionOptions().setTimeout(10_000));
	}

	/**
	 * Executes some actions, and then waits until the specified component's element is
	 * replaced as result of those actions.
	 */
	public void waitForRefreshOf(AbstractCpComponent component, Duration duration, IExecute action) throws Exception {
		waitForRefreshOf(component.inputLocator(), duration, action);
	}

	/**
	 * Executes some actions, and then waits until the specified element is replaced as result of those actions.
	 */
	public void waitForRefreshOf(ICpWithElement component, Duration duration, IExecute action) throws Exception {
		waitForRefreshOf(component.locator(), duration, action);
	}

	/**
	 * Executes some actions, and then waits until the element the locator points to now is
	 * removed from the page, which is what DomUI does when it renders it anew.
	 */
	public void waitForRefreshOf(Locator locator, Duration duration, IExecute action) throws Exception {
		ElementHandle element = locator.elementHandle();
		try {
			action.execute();
			page().waitForFunction("e => !e.isConnected", element, new Page.WaitForFunctionOptions().setTimeout(duration.toMillis()));
		} finally {
			element.dispose();
		}
	}

	/*--------------------------------------------------------------*/
	/*	CODING:	Locators.											*/
	/*--------------------------------------------------------------*/

	/**
	 * The CSS selector for an element with the given test id.
	 */
	static public String getTestIDSelector(String testid) {
		return "*[" + TESTID_ATTRIBUTE + "='" + testid + "']";
	}

	/**
	 * The locator for the element with the given test id.
	 */
	public Locator byId(String testid) {
		return page().getByTestId(testid);
	}

	/**
	 * The locator for elements matching the CSS selector inside the element with the given test id.
	 */
	public Locator byId(String testid, String css) {
		return byId(testid).locator(css);
	}

	/**
	 * A locator for a CSS selector, an XPath expression (starting with //) or any other
	 * Playwright selector.
	 */
	public Locator locator(String selector) {
		return page().locator(selector);
	}

	/*--------------------------------------------------------------*/
	/*	CODING:	Assertions.											*/
	/*--------------------------------------------------------------*/

	/**
	 * The retrying assertions for what the locator points at: each of them waits until it
	 * holds, or fails after the assertion timeout.
	 */
	public LocatorAssertions expect(Locator locator) {
		return PlaywrightAssertions.assertThat(locator);
	}

	/**
	 * The retrying assertions for the element with the given test id.
	 */
	public LocatorAssertions expect(String testid) {
		return expect(byId(testid));
	}

	/*--------------------------------------------------------------*/
	/*	CODING:	Actions.											*/
	/*--------------------------------------------------------------*/

	public WebDriverCommandBuilder cmd() {
		return new WebDriverCommandBuilder(this);
	}

	/**
	 * Click the element, with the modifier keys held down, and wait for DomUI to process it.
	 */
	public void click(Locator locator, UiKey... modifiers) {
		Locator.ClickOptions options = new Locator.ClickOptions();
		if(modifiers.length > 0) {
			List<KeyboardModifier> list = new ArrayList<>();
			for(UiKey key : modifiers)
				list.add(key.getModifier());
			options.setModifiers(list);
		}
		locator.click(options);
		waitForIdle();
	}

	/**
	 * Replace the content of an input by typing the text, the way a user does: key by key,
	 * so that DomUI's keyboard handling (input filters, typeahead) sees every key. A tab or
	 * newline in the text presses the Tab or Enter key. After the text the keys are pressed.
	 * <p>
	 * An input with an onLookupTyping listener sends what was typed only after the user stops
	 * typing for a while, in a request that does not block the screen, so {@link #waitForIdle()}
	 * does not see it. For such an input this waits for the response to that request.
	 */
	public void type(Locator locator, String text, UiKey... thenPress) {
		Object replyId = null;
		if(!text.isEmpty() && hasLookupTyping(locator))
			replyId = replyId();
		locator.clear();
		StringBuilder sb = new StringBuilder();
		for(int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if(c == '\t' || c == '\n') {
				typeChunk(locator, sb);
				locator.press(c == '\t' ? UiKey.TAB.getPlaywrightName() : UiKey.ENTER.getPlaywrightName());
			} else {
				sb.append(c);
			}
		}
		typeChunk(locator, sb);
		for(UiKey key : thenPress)
			locator.press(key.getPlaywrightName());
		if(null != replyId)
			waitForReplyAfter(replyId);
		waitForIdle();
	}

	/**
	 * True when DomUI sends what is typed in this input to an onLookupTyping listener.
	 */
	static private boolean hasLookupTyping(Locator input) {
		String onKeyUp = input.getAttribute("onkeyup");
		return null != onKeyUp && onKeyUp.contains("scheduleOnLookupTypingEvent");
	}

	static private void typeChunk(Locator locator, StringBuilder sb) {
		if(sb.length() > 0) {
			locator.pressSequentially(sb.toString());
			sb.setLength(0);
		}
	}

	/**
	 * Check or uncheck a checkbox or radio button, and wait for DomUI to process it.
	 */
	public void check(Locator locator, boolean checked) {
		locator.setChecked(checked);
		waitForIdle();
	}

	/**
	 * Press keys together on the element, like {@code press(input, UiKey.CONTROL, UiKey.END)}.
	 */
	public void press(Locator locator, UiKey... keys) {
		locator.press(UiKey.chord(keys));
		waitForIdle();
	}

	/**
	 * Press keys together on whatever has the focus.
	 */
	public void press(UiKey... keys) {
		page().keyboard().press(UiKey.chord(keys));
		waitForIdle();
	}

	/**
	 * Go to the URL, outside of DomUI's page handling.
	 */
	public void navigate(String url) {
		page().navigate(url);
	}

	/**
	 * Run a javascript expression, or a function without arguments, in the page.
	 */
	@Nullable
	public Object evaluate(String javaScript) {
		return page().evaluate(javaScript);
	}

	/*--------------------------------------------------------------*/
	/*	CODING:	Select (combobox) handling.							*/
	/*--------------------------------------------------------------*/

	/**
	 * The select element: the located element itself when it is a select, else the select inside it.
	 */
	static private Locator selectIn(Locator locator) {
		return locator.locator("xpath=descendant-or-self::select").first();
	}

	/**
	 * Select an option in a select (combobox). The value can either be the literal label of
	 * the option (the string presented on screen) or it can say what is wanted:
	 * <dl>
	 * 	<dt>label=xxx</dt><dd>The option that is shown on-screen as "xxx"</dd>
	 * 	<dt>id=xxx</dt><dd>The option whose xml id is xxx</dd>
	 * 	<dt>value=xxx</dt><dd>The option whose value (the code reported to the server) is xxx</dd>
	 * </dl>
	 */
	public void select(Locator locator, String value) {
		Locator select = selectIn(locator);
		SelectOption option = new SelectOption();
		if(value.startsWith("label=")) {
			option.setLabel(value.substring(6));
		} else if(value.startsWith("value=")) {
			option.setValue(value.substring(6));
		} else if(value.startsWith("id=")) {
			String optionValue = select.locator("option[id='" + value.substring(3) + "']").getAttribute("value");
			if(null == optionValue)
				throw new IllegalStateException("The option with id " + value.substring(3) + " has no value");
			option.setValue(optionValue);
		} else {
			option.setLabel(value);
		}
		select.selectOption(option);
		waitForIdle();
	}

	public void select(String testid, String value) {
		select(byId(testid), value);
	}

	/**
	 * The label of the selected option of a select, or the empty string when nothing is selected.
	 */
	public String selectGetSelectedLabel(Locator locator) {
		return Objects.requireNonNull((String) selectIn(locator).evaluate("s => s.selectedIndex < 0 ? '' : s.options[s.selectedIndex].text.trim()"));
	}

	public String selectGetSelectedLabel(String testid) {
		return selectGetSelectedLabel(byId(testid));
	}

	/**
	 * The value (the code sent to the server, not the label) of the selected option of a
	 * select, or the empty string when nothing is selected.
	 */
	public String selectGetSelectedValue(Locator locator) {
		return selectIn(locator).inputValue();
	}

	public String selectGetSelectedValue(String testid) {
		return selectGetSelectedValue(byId(testid));
	}

	/*--------------------------------------------------------------*/
	/*	CODING:	Reading the page.									*/
	/*--------------------------------------------------------------*/

	/**
	 * True if at least one element matches the locator.
	 */
	public boolean isPresent(Locator locator) {
		return locator.count() > 0;
	}

	public boolean isPresent(String testid) {
		return isPresent(byId(testid));
	}

	public int countMatching(Locator locator) {
		return locator.count();
	}

	public boolean isVisible(Locator locator) {
		return locator.isVisible();
	}

	public boolean isVisible(String testid) {
		return isVisible(byId(testid));
	}

	public boolean isEnabled(Locator locator) {
		return locator.isEnabled();
	}

	public boolean isEnabled(String testid) {
		return isEnabled(byId(testid));
	}

	/**
	 * True if the element is an input that is neither disabled nor readonly.
	 */
	public boolean isEditable(Locator locator) {
		return locator.isEditable();
	}

	public boolean isEditable(String testid) {
		return isEditable(byId(testid));
	}

	public boolean isReadonly(Locator locator) {
		return locator.getAttribute("readonly") != null;
	}

	public boolean isReadonly(String testid) {
		return isReadonly(byId(testid));
	}

	/**
	 * True if the checkbox or radio button is checked.
	 */
	public boolean isChecked(Locator locator) {
		return locator.isChecked();
	}

	public boolean isChecked(String testid) {
		return isChecked(byId(testid));
	}

	/**
	 * The value of an input, textarea or select.
	 */
	public String getValue(Locator locator) {
		return locator.inputValue();
	}

	public String getValue(String testid) {
		return getValue(byId(testid));
	}

	/**
	 * The HTML inside the element (the thing between the tag and the end tag).
	 */
	public String getHtmlText(Locator locator) {
		return locator.innerHTML();
	}

	public String getHtmlText(String testid) {
		return getHtmlText(byId(testid));
	}

	/**
	 * The text of the element as it is rendered, without leading and trailing whitespace.
	 */
	public String getText(Locator locator) {
		return locator.innerText().strip();
	}

	public String getText(String testid) {
		return getText(byId(testid));
	}

	/**
	 * The value of an attribute that must be there.
	 */
	public String getAttribute(Locator locator, String attribute) {
		String value = locator.getAttribute(attribute);
		if(value == null) {
			throw new IllegalStateException("No value for expected attribute " + attribute + " at locator " + locator);
		}
		return value;
	}

	public String getAttribute(String testid, String attribute) {
		return getAttribute(byId(testid), attribute);
	}

	/**
	 * The value of an attribute, or null if the element does not have it.
	 */
	@Nullable
	public String findAttribute(Locator locator, String attribute) {
		return locator.getAttribute(attribute);
	}

	@Nullable
	public String findAttribute(String testid, String attribute) {
		return findAttribute(byId(testid), attribute);
	}

	/**
	 * Checks whether the specified element has a vertical scrollbar.
	 */
	public boolean isScrollbarPresent(Locator locator) {
		return Boolean.TRUE.equals(locator.evaluate("e => e.scrollHeight > e.clientHeight"));
	}

	/**
	 * The computed CSS styles of the element whose names are accepted by the filter.
	 */
	public Map<String, String> getComputedStyles(Locator locator, Predicate<String> filter) {
		@SuppressWarnings("unchecked")
		Map<String, Object> styles = (Map<String, Object>) locator.evaluate("e => { const o = getComputedStyle(e); const r = {}; for(let i = 0; i < o.length; i++) r[o[i]] = o.getPropertyValue(o[i]); return r; }");
		Map<String, String> res = new TreeMap<>();
		for(Map.Entry<String, Object> entry : Objects.requireNonNull(styles).entrySet()) {
			if(filter.test(entry.getKey()))
				res.put(entry.getKey(), String.valueOf(entry.getValue()));
		}
		return res;
	}

	public Map<String, String> getComputedStyles(Locator locator) {
		return getComputedStyles(locator, a -> true);
	}

	/*--------------------------------------------------------------*/
	/*	CODING:	Screenshots.										*/
	/*--------------------------------------------------------------*/

	/**
	 * Saves a screenshot of the page as png.
	 */
	public void screenshot(File screenshotFile) {
		page().screenshot(new Page.ScreenshotOptions().setPath(screenshotFile.toPath()));
	}

	/**
	 * Returns a ScreenInspector: something to play with the actual screen bitmap.
	 */
	public ScreenInspector screenInspector() throws Exception {
		byte[] png = page().screenshot();
		return new ScreenInspector(Objects.requireNonNull(ImageIO.read(new ByteArrayInputStream(png))));
	}

	/*--------------------------------------------------------------*/
	/*	CODING:	DomUI screen(s).									*/
	/*--------------------------------------------------------------*/

	public interface IWdUrlCalculator {
		String updateUrlFor(String prevUrl, @Nullable Locale locale, Class<? extends UrlPage> clz, Object... parameters) throws Exception;
	}

	/**
	 * Sets something that changes the URL {@link #openScreen(Class, Object...)} navigates to,
	 * for instance to add a login. It is forgotten when the test ends.
	 */
	public void setOpenScreenUrlCalculator(@Nullable IWdUrlCalculator calculator) {
		m_openScreenUrlCalculator = calculator;
	}

	public WebDriverConnector openScreen(Class<? extends UrlPage> clz, Object... parameters) throws Exception {
		return openScreen(null, clz, parameters);
	}

	/**
	 * Open the specified screen, and wait for it to be fully loaded.
	 */
	public WebDriverConnector openScreen(@Nullable Locale locale, Class<? extends UrlPage> clz, Object... parameters) throws Exception {
		m_lastTestClass = null;
		m_lastTestPage = null;

		String url = calculatePageURL(locale, clz, parameters);
		IWdUrlCalculator calculator = m_openScreenUrlCalculator;
		if(null != calculator) {
			url = calculator.updateUrlFor(url, locale, clz, parameters);
		}
		navigateToDomUIPage(url);
		m_lastTestPageClass = clz;
		m_lastTestPage = url;
		return this;
	}

	/**
	 * Open the screen unless this test class has it open already.
	 */
	public WebDriverConnector openScreenIf(Object testClass, Class<? extends UrlPage> clz, Object... parameters) throws Exception {
		String url = calculatePageURL(null, clz, parameters);
		if(m_lastTestClass == testClass.getClass() && url.equals(m_lastTestPage)) {
			return this;
		}
		m_lastTestClass = null;
		m_lastTestPage = null;
		navigateToDomUIPage(url);
		m_lastTestClass = testClass.getClass();
		m_lastTestPageClass = clz;
		m_lastTestPage = url;
		return this;
	}

	private void navigateToDomUIPage(String url) {
		LOG.info("Playwright: navigate to " + url);
		Page page = page();
		page.navigate(url);
		page.locator(DOMUI_BODY_SELECTOR).first().waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.ATTACHED));
		String id = page.locator("body").getAttribute("id");
		if(!"_1".equals(id))
			throw new IllegalStateException("Expecting a DomUI screen at " + url + ", but did not get its body");
		waitForIdle();
	}

	public String calculatePageURL(@Nullable Locale locale, Class<? extends UrlPage> clz, Object[] parameters) {
		PageParameters pp = new PageParameters(parameters);
		if(null != locale) {
			pp.addParameter("___locale", locale.toString());
		}
		pp.addParameter("__ts__", String.valueOf(System.nanoTime()));    // Force a new URL every time, to prevent reloading the same page

		//-- If we have a @UIPage annotation: calculate the nice url
		StringBuilder sb = new StringBuilder();
		sb.append(m_applicationURL);
		if(clz.isAnnotationPresent(UIPage.class)) {
			PageUrlMapping pum = new PageUrlMapping();
			pum.appendPage(clz);
			UrlAndParameters uap = pum.getUrlString(clz, pp);
			if(uap != null) {
				sb.append(uap.getUrl());
				pp = uap.getPageParameters();
			} else {
				sb.append(clz.getName()).append(".ui");
			}
		} else {
			sb.append(clz.getName()).append(".ui");
		}
		DomUtil.addUrlParameters(sb, pp, true);
		return sb.toString();
	}

	/**
	 * Reload the page, and wait for DomUI to have rendered it again.
	 */
	public WebDriverConnector refresh() {
		Page page = page();
		page.reload();
		page.locator("body[id='_1']").waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.ATTACHED));
		waitForIdle();
		return this;
	}

	/**
	 * Wait for the specified DomUI screen to be loaded.
	 */
	public WebDriverConnector waitScreen(Class<? extends UrlPage> clz) {
		locator(pageBodySelector(clz)).waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.ATTACHED));
		waitForIdle();
		return this;
	}

	/**
	 * Wait for the specified DomUI screen to be replaced by some other screen, and for that
	 * screen to be there: the old screen's body disappears before the new one is rendered.
	 */
	public WebDriverConnector waitScreenNotPresent(Class<? extends UrlPage> clz) {
		locator(pageBodySelector(clz)).waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.DETACHED));
		locator(DOMUI_BODY_SELECTOR).first().waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.ATTACHED));
		waitForIdle();
		return this;
	}

	static private String pageBodySelector(Class<? extends UrlPage> clz) {
		return "body[" + PAGENAME_PARAMETER + "='" + clz.getName() + "']";
	}

	/**
	 * Wait until the URL is one that is accepted, for at most the default wait timeout.
	 */
	public WebDriverConnector waitUrl(Predicate<String> acceptUrl) {
		return waitUrl(acceptUrl, Duration.ofMillis(m_waitTimeoutMillis));
	}

	/**
	 * Wait until the URL is one that is accepted.
	 */
	public WebDriverConnector waitUrl(Predicate<String> acceptUrl, Duration timeout) {
		page().waitForURL(acceptUrl, new Page.WaitForURLOptions().setTimeout(timeout.toMillis()));
		return this;
	}

	/**
	 * Wait for a max duration to see whether the browser is on a page whose URL contains
	 * the specified part (case-independent). If not this returns false.
	 */
	public boolean isBrowserOnPage(String expectedUrlPart, Duration duration) {
		String part = expectedUrlPart.toLowerCase();
		return isUrlAccepted(url -> url.toLowerCase().contains(part), duration);
	}

	/**
	 * Wait for a max duration to see whether the browser is on the page. If not this returns false.
	 */
	public boolean isBrowserOnPage(Class<? extends UrlPage> page, Duration duration) {
		return isUrlAccepted(url -> isUrlFor(url, page), duration);
	}

	private boolean isUrlAccepted(Predicate<String> acceptUrl, Duration duration) {
		try {
			waitUrl(acceptUrl, duration);
			return true;
		} catch(TimeoutError x) {
			return false;
		}
	}

	/**
	 * Wait for the browser to have moved to some other page than the one opened last.
	 */
	public void waitNewPage() {
		waitNewPage(Duration.ofSeconds(20));
	}

	/**
	 * Wait for the browser to have moved to some other page than the one opened last.
	 */
	public void waitNewPage(Duration duration) {
		Class<? extends UrlPage> lastTestPage = m_lastTestPageClass;
		if(null == lastTestPage)
			throw new IllegalStateException("No page has yet been opened using openScreen() or related");
		waitUrl(url -> !isUrlFor(url, lastTestPage), duration);
	}

	/**
	 * Checks whether the specified URL is an URL for the specified DomUI page. This
	 * only checks the page url, not parameters.
	 */
	static public boolean isUrlFor(String fullUrl, Class<? extends UrlPage> pageClass) {
		String expectedUrlPart = pageClass.getName() + ".ui";
		if(fullUrl.contains(expectedUrlPart))
			return true;

		UIPage pageAnn = pageClass.getAnnotation(UIPage.class);
		if(null == pageAnn)
			return false;
		String path = pageAnn.value();
		if(path.length() == 0)
			return false;

		//-- Matcher: we match from the back to the front. We skip parameter names in the comparison.
		int ix = fullUrl.indexOf('?');						// Do we have query params?
		String url = ix == -1 ? fullUrl : fullUrl.substring(0, ix);	// String query string
		if(url.endsWith("/"))
			url = url.substring(0, url.length() - 1);		// Trim last /

		//-- Split both
		if(path.startsWith("/"))
			path = path.substring(1);
		if(path.endsWith("/"))
			path = path.substring(0, path.length() - 1);
		String[] urlSegments = url.split("/");
		String[] pathSegments = path.split("/");

		if(urlSegments.length < pathSegments.length)
			return false;

		//-- We must have a match for ALL path segments, so walk those.
		int pathIx = pathSegments.length - 1;
		for(int urlIx = urlSegments.length; --urlIx >= 0 && pathIx >= 0;) {
			String uf = urlSegments[urlIx];
			if(uf.contains("{")) {
				//-- Parameter -> assume matched
			} else if(!uf.equals(pathSegments[pathIx])) {
				return false;
			}
			pathIx--;
		}
		return true;
	}

	/*--------------------------------------------------------------*/
	/*	CODING:	Deprecated: explicit waits and element lookups.		*/
	/*	Playwright actions wait by themselves, and assertions	*/
	/*	retry: use expect() instead. These go when the			*/
	/*	Playwright migration is finished.						*/
	/*--------------------------------------------------------------*/

	/**
	 * Waits until the element is present.
	 * @deprecated actions wait by themselves; to check, use {@link #expect(Locator)}.
	 */
	@Deprecated
	public void wait(Locator locator) {
		locator.first().waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.ATTACHED));
	}

	/**
	 * Waits until the element is present.
	 * @deprecated actions wait by themselves; to check, use {@link #expect(String)}.
	 */
	@Deprecated
	public void wait(String testid) {
		wait(byId(testid));
	}

	/**
	 * @deprecated actions wait by themselves; to check, use {@code expect(locator).isVisible()}.
	 */
	@Deprecated
	public void waitForElementVisible(Locator locator) {
		locator.first().waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));
	}

	/**
	 * @deprecated actions wait by themselves; to check, use {@code expect(testid).isVisible()}.
	 */
	@Deprecated
	public void waitForElementVisible(String testid) {
		waitForElementVisible(byId(testid));
	}

	/**
	 * Wait until the element is not present.
	 * @deprecated use {@code expect(locator).not().isAttached()}.
	 */
	@Deprecated
	public WebDriverConnector notPresent(Locator locator) {
		locator.first().waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.DETACHED));
		return this;
	}

	/**
	 * Wait until the element is not present.
	 * @deprecated use {@code expect(testid).not().isAttached()}.
	 */
	@Deprecated
	public WebDriverConnector notPresent(String testid) {
		return notPresent(byId(testid));
	}

	/**
	 * Waits until at least the specified number of elements is present.
	 * @deprecated use {@code expect(locator.nth(count - 1)).isAttached()}, or {@code hasCount()} for an exact count.
	 */
	@Deprecated
	public WebDriverConnector waitMultiplePresent(Locator locator, int count) {
		locator.nth(count - 1).waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.ATTACHED));
		return this;
	}

	/**
	 * @deprecated a locator is lazy, so there is nothing to find: use {@link #locator(String)}.
	 */
	@Deprecated
	@Nullable
	public Locator findElement(Locator locator) {
		return locator.count() == 0 ? null : locator;
	}

	/**
	 * @deprecated a locator is lazy, so there is nothing to find: use {@link #byId(String)}.
	 */
	@Deprecated
	@Nullable
	public Locator findElement(String testid) {
		return findElement(byId(testid));
	}

	/**
	 * @deprecated use {@link #locator(String)} and {@link Locator#all()}.
	 */
	@Deprecated
	public List<Locator> findElements(Locator locator) {
		return locator.all();
	}

	/**
	 * @deprecated a locator is lazy, so there is nothing to get: use {@link #byId(String)}.
	 */
	@Deprecated
	public Locator getElement(Locator locator) {
		if(locator.count() == 0)
			throw new ElementNotFoundException(locator.toString());
		return locator;
	}

	/**
	 * @deprecated a locator is lazy, so there is nothing to get: use {@link #byId(String)}.
	 */
	@Deprecated
	public Locator getElement(String testid) {
		return getElement(byId(testid));
	}

	/**
	 * @deprecated a locator is lazy, so there is nothing to get: use {@link #byId(String, String)}.
	 */
	@Deprecated
	public Locator getElement(String testid, String css) {
		return getElement(byId(testid, css));
	}

	/**
	 * @deprecated a check of a value read once; use the retrying {@link #expect(Locator)} or JUnit's Assert.
	 */
	@Deprecated
	public void assertTrue(String message, boolean condition) {
		Assert.assertTrue(message, condition);
	}

	/**
	 * @deprecated a check of a value read once; use the retrying {@link #expect(Locator)} or JUnit's Assert.
	 */
	@Deprecated
	public void assertTrue(boolean condition) {
		Assert.assertTrue(condition);
	}

	/**
	 * @deprecated a check of a value read once; use the retrying {@link #expect(Locator)} or JUnit's Assert.
	 */
	@Deprecated
	public void assertFalse(String message, boolean condition) {
		Assert.assertFalse(message, condition);
	}

	/**
	 * @deprecated a check of a value read once; use the retrying {@link #expect(Locator)} or JUnit's Assert.
	 */
	@Deprecated
	public void assertFalse(boolean condition) {
		Assert.assertFalse(condition);
	}

	/**
	 * @deprecated a check of a value read once; use the retrying {@link #expect(Locator)} or JUnit's Assert.
	 */
	@Deprecated
	public void assertEquals(@Nullable Object actual, @Nullable Object expected) {
		Assert.assertEquals(actual, expected);
	}

	@NonNull
	@Override
	public String toString() {
		return "WebDriverConnector[" + m_browserModel.getCode() + "]";
	}
}
