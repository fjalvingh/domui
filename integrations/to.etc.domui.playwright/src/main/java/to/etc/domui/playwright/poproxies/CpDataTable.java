package to.etc.domui.playwright.poproxies;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.assertions.LocatorAssertions;
import org.eclipse.jdt.annotation.NonNullByDefault;
import to.etc.domui.playwright.core.PlaywrightConnector;

import java.util.function.Supplier;

@NonNullByDefault
public class CpDataTable<T extends CpDataTableRowBase> extends AbstractCpComponent {
	public CpDataTable(PlaywrightConnector connector, Supplier<String> selectorProvider) {
		super(connector, selectorProvider);
	}

	/**
	 * The DataTable is empty if it has no table inside.
	 */
	public boolean isEmpty() {
		return locator("table").count() == 0;
	}

	/**
	 * Return the number of rows that is currently visible in the data table. This
	 * is NOT the total #of rows available if the component has paging set.
	 */
	public int getVisibleRowCount() {
		return rowLocator().count();
	}

	/**
	 * The rows that are currently visible in the data table.
	 */
	public Locator rowLocator() {
		return locator("tbody > *");
	}

	/**
	 * The retrying assertions for the visible rows: {@code table().expectRows().hasCount(3)}.
	 */
	public LocatorAssertions expectRows() {
		return wd().expect(rowLocator());
	}
}
