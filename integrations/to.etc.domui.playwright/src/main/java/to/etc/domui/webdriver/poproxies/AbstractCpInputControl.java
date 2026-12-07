package to.etc.domui.webdriver.poproxies;

import org.eclipse.jdt.annotation.NonNullByDefault;
import to.etc.domui.webdriver.core.WebDriverConnector;

import java.util.function.Supplier;

/**
 * The base class for controls that encapsulate HTML input tags.
 *
 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
 * Created on 24-12-21.
 */
@NonNullByDefault
abstract public class AbstractCpInputControl<T> extends AbstractCpComponent implements ICpControl<T> {
	public AbstractCpInputControl(WebDriverConnector wd, Supplier<String> selectorProvider) {
		super(wd, selectorProvider);
	}

	public void click() {
		wd().click(inputLocator());
	}

	@Override
	public boolean isDisabled() {
		return !wd().isEnabled(inputLocator());
	}

	@Override
	public boolean isReadonly() {
		return wd().isReadonly(inputLocator());
	}
}
