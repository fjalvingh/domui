package to.etc.domui.webdriver.poproxies;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import to.etc.domui.webdriver.core.WebDriverConnector;

import java.util.function.Supplier;

@NonNullByDefault
public class CpText2 extends AbstractCpInputControl<String> implements ICpControl<String> {
	public CpText2(WebDriverConnector connector, Supplier<String> selectorProvider) {
		super(connector, selectorProvider);
	}

	@Override
	public void setValue(@Nullable String value) {
		wd().type(inputLocator(), value == null ? "" : value);
	}

	@Override
	@Nullable
	public String getValue() {
		return wd().getValue(inputLocator());
	}

	@Override
	protected String getInputSelectorCss() {
		return selectorCss("input");
	}
}
