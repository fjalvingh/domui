package to.etc.domui.playwright.poproxies;

import org.eclipse.jdt.annotation.NonNull;
import to.etc.domui.playwright.core.PlaywrightConnector;

/**
 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
 * Created on 09-12-21.
 */
public interface ICpDriverSource {
	@NonNull
	PlaywrightConnector wd();
}
