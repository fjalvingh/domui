package to.etc.domui.playwright.poproxies;

import com.microsoft.playwright.Locator;
import org.eclipse.jdt.annotation.NonNullByDefault;

/**
 * Something on the page that has a single element of its own.
 *
 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
 * Created on 13-12-2022.
 */
@NonNullByDefault
public interface ICpWithElement {
	Locator locator();
}
