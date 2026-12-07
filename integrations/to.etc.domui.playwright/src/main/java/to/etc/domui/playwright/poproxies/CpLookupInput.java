package to.etc.domui.playwright.poproxies;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.options.WaitForSelectorState;
import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import to.etc.domui.playwright.core.PlaywrightConnector;

import java.util.List;
import java.util.function.Supplier;

@NonNullByDefault
public class CpLookupInput extends AbstractCpComponent implements ICpControl<String> {
	public CpLookupInput(PlaywrightConnector connector, Supplier<String> selectorProvider) {
		super(connector, selectorProvider);
	}

	public void searchBy(List<SearchPair> val) {
		Locator lookupButton = locator("-lookup");			// FIXME Incorrect
		wd().click(lookupButton);
		for(SearchPair searchPair : val) {
			Locator input = wd().locator(".ui-lui2-dlg *[testid='" + searchPair.getColumn() + "'] INPUT");
			if(!input.isVisible()) {
				wd().click(lookupButton);
			}
			wd().type(input, searchPair.getValue());
		}

		wd().click(wd().locator(".ui-lui2-dlg *[testid='searchButton']"));
		wd().click(wd().locator(".ui-lui2-dlg table td:first-child").first());
		wd().locator(".ui-lui2-dlg").waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.HIDDEN));
	}

	public void searchBy(String column, String value) {
		searchBy(List.of(new SearchPair(column, value)));
	}

	@Override
	public void setValue(@Nullable String value) throws Exception {
		clickClear();
		Locator input = locator("INPUT");
		wd().type(input, value == null ? "" : value);
		input.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.DETACHED));
	}

	private void clickClear() {
		Locator clearBtn = locator("INPUT");				// FIXME Incorrect: this is the input, not the clear button
		if(wd().isEnabled(clearBtn)) {
			wd().click(clearBtn);
			if(!clearBtn.isVisible()) {
				wd().click(clearBtn);
			}
		}
	}

	@Override
	@Nullable
	public String getValue() {
		return wd().getText(locator(".ui-lui-vcell"));
	}

	@Override
	public boolean isReadonly() {
		return false;
	}

	@Override
	public boolean isDisabled() {
		return !wd().isEnabled(locator("-lookup"));					// FIXME Incorrect
	}

	@NonNullByDefault
	public static class SearchPair {
		private final String m_column;

		private final String m_value;

		public SearchPair(String column, String value) {
			m_column = column;
			m_value = value;
		}

		public String getColumn() {
			return m_column;
		}

		public String getValue() {
			return m_value;
		}
	}
}
