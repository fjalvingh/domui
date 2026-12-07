package to.etc.domui.playwright.core;

import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Playwright;
import org.eclipse.jdt.annotation.NonNullByDefault;

/**
 * The browsers the tests can run in, as named in the playwright.browser test property.
 * All of them are the browsers Playwright downloads itself, in the version that
 * belongs to the Playwright release in use, so local and CI runs use the same one.
 */
@NonNullByDefault
public enum BrowserModel {
	CHROMIUM("chrome", true),
	CHROMIUM_HEADED("chrome-desktop", false),
	FIREFOX("firefox", true),
	FIREFOX_HEADED("firefox-desktop", false),
	WEBKIT("webkit", true),
	;

	private final String m_code;

	private final boolean m_headless;

	BrowserModel(String code, boolean headless) {
		m_code = code;
		m_headless = headless;
	}

	public String getCode() {
		return m_code;
	}

	public boolean isHeadless() {
		return m_headless;
	}

	/**
	 * The name of this browser for Playwright's installer ({@code playwright install <name>}).
	 */
	public String getInstallName() {
		switch(this) {
			default:
				throw new IllegalStateException("Unhandled browser model " + this);
			case CHROMIUM:
			case CHROMIUM_HEADED:
				return "chromium";
			case FIREFOX:
			case FIREFOX_HEADED:
				return "firefox";
			case WEBKIT:
				return "webkit";
		}
	}

	public BrowserType getBrowserType(Playwright playwright) {
		switch(this) {
			default:
				throw new IllegalStateException("Unhandled browser model " + this);
			case CHROMIUM:
			case CHROMIUM_HEADED:
				return playwright.chromium();
			case FIREFOX:
			case FIREFOX_HEADED:
				return playwright.firefox();
			case WEBKIT:
				return playwright.webkit();
		}
	}

	public static BrowserModel get(String browserString) {
		for(BrowserModel kind : values()) {
			if(kind.getCode().equalsIgnoreCase(browserString)) {
				return kind;
			}
		}
		throw new IllegalStateException("Unsupported browser [" + browserString + "]; use one of chrome, chrome-desktop, firefox, firefox-desktop or webkit");
	}
}
