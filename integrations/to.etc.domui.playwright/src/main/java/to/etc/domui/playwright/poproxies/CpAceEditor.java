package to.etc.domui.playwright.poproxies;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import to.etc.domui.playwright.core.PlaywrightConnector;

import java.util.List;
import java.util.function.Supplier;

@NonNullByDefault
public class CpAceEditor extends AbstractCpComponent implements ICpControl<String> {
	public CpAceEditor(PlaywrightConnector wd, Supplier<String> selectorProvider) {
		super(wd, selectorProvider);
	}

	@Override
	public void setValue(@Nullable String value) {
		wd().page().evaluate("([id, v]) => window[id].setValue(v)", List.of(getActualId(), value == null ? "" : value));
	}

	@Override
	@Nullable
	public String getValue() {
		Object val = wd().page().evaluate("id => window[id].getSession().getValue()", getActualId());
		if(val instanceof String) {
			return (String) val;
		}
		throw new IllegalStateException("Value is not a string?");
	}

	@Override
	public boolean isReadonly() {
		return Boolean.TRUE.equals(wd().page().evaluate("id => window[id].$readOnly === true", getActualId()));
	}

	@Override
	public boolean isDisabled() {
		return isReadonly();
	}

	private String getActualId() {
		String id = locator().getAttribute("id");
		if(id == null) {
			throw new IllegalStateException("The Ace editor " + getSelectorSupplier().get() + " has no id");
		}
		return id;
	}
}
