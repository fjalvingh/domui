package to.etc.domui.webdriver.poproxies;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import to.etc.domui.webdriver.core.WebDriverConnector;

import java.util.function.Supplier;

@NonNullByDefault
public class CpTextArea extends AbstractCpComponent implements ICpControl<String> {
	public CpTextArea(WebDriverConnector connector, Supplier<String> selectorProvider) {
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
