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
public class CpCheckbox extends AbstractCpInputControl<Boolean> implements ICpControl<Boolean> {
	public CpCheckbox(PlaywrightConnector wd, Supplier<String> selectorProvider) {
		super(wd, selectorProvider);
	}

	@Override
	public void setValue(@Nullable Boolean value) throws Exception {
		wd().check(inputLocator(), value != null && value.booleanValue());
	}

	public boolean isChecked() {
		return wd().isChecked(inputLocator());
	}

	public void setChecked(boolean v) throws Exception {
		setValue(Boolean.valueOf(v));
	}

	@Override
	@Nullable
	public Boolean getValue() {
		return Boolean.valueOf(isChecked());
	}
}
