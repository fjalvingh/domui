package to.etc.domui.playwright.poproxies;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import to.etc.domui.playwright.core.PlaywrightConnector;

import java.util.function.Supplier;

/**
 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
 * Created on 20-12-21.
 */
@NonNullByDefault
public class CpHtmlInput extends AbstractCpComponent implements ICpControl<String> {
	public CpHtmlInput(PlaywrightConnector connector, Supplier<String> selectorProvider) {
		super(connector, selectorProvider);
	}

	@Override
	public void setValue(@Nullable String value) {
		wd().type(locator(), value == null ? "" : value);
	}

	@Override
	@Nullable
	public String getValue() {
		return wd().getValue(locator());
	}

	@Override
	public boolean isReadonly() {
		return wd().isReadonly(locator());
	}

	@Override
	public boolean isDisabled() {
		return !wd().isEnabled(locator());
	}
}
