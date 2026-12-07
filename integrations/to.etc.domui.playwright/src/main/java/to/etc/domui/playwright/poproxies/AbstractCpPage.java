package to.etc.domui.playwright.poproxies;

import org.eclipse.jdt.annotation.NonNullByDefault;
import to.etc.domui.dom.html.UrlPage;
import to.etc.domui.playwright.core.PlaywrightConnector;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

@NonNullByDefault
public abstract class AbstractCpPage<T extends UrlPage> implements ICpDriverSource {
	private final PlaywrightConnector m_wd;

	private final Class<T> m_pageClass;

	public AbstractCpPage(PlaywrightConnector wd, Class<T> clazz) {
		m_wd = wd;
		m_pageClass = clazz;
	}

	public void open(Object... parameters) throws Exception {
		wd().openScreen(m_pageClass, parameters);
	}

	/**
	 * Wait for the browser to show this page, after an action that navigates to it. Not
	 * needed after {@link #open(Object...)}, which waits by itself.
	 */
	public void waitScreen() {
		wd().waitScreen(m_pageClass);
	}

	/**
	 * Check the URL in the browser: wait for a short while for it to become the URL of this page.
	 */
	public boolean isBrowserOnThisPage() {
		return wd().isBrowserOnPage(m_pageClass, Duration.ofSeconds(2));
	}

	/**
	 * The parameters in the query string of the browser's URL.
	 */
	public Map<String, String> getPageParameters() throws Exception {
		Map<String, String> map = new LinkedHashMap<>();
		String query = new URI(getCurrentUrl()).getRawQuery();
		if(null == query || query.isEmpty())
			return map;
		for(String pair : query.split("&")) {
			int pos = pair.indexOf('=');
			String name = pos < 0 ? pair : pair.substring(0, pos);
			String value = pos < 0 ? "" : pair.substring(pos + 1);
			map.put(URLDecoder.decode(name, StandardCharsets.UTF_8), URLDecoder.decode(value, StandardCharsets.UTF_8));
		}
		return map;
	}

	public void waitUntilPageUrlContains(String part) {
		wd().waitUrl(url -> url.contains(part));
	}

	public void waitUntilPageUrlDoesNotContain(String part) {
		wd().waitUrl(url -> !url.contains(part));
	}

	public String getCurrentUrl() {
		return wd().getCurrentURL();
	}

	protected Class<T> getPageClass() {
		return m_pageClass;
	}

	@Override
	public PlaywrightConnector wd() {
		return m_wd;
	}
}
