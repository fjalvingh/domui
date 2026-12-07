package to.etc.domui.playwright.poproxies;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.assertions.LocatorAssertions;
import org.eclipse.jdt.annotation.NonNullByDefault;
import to.etc.domui.playwright.core.PlaywrightConnector;

/**
 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
 * Created on 09-12-21.
 */
@NonNullByDefault
public class CpDataTableRowBase extends AbstractCpBase implements ICpWithElement {
	private final CpDataTable<?> m_dataTable;

	private final int m_rowIndex;

	public CpDataTableRowBase(CpDataTable<?> dataTable, int rowIndex) {
		super(dataTable.wd());
		m_dataTable = dataTable;
		m_rowIndex = rowIndex;
	}

	public boolean isPresent() {
		return wd().isPresent(locator());
	}

	/**
	 * The row's element.
	 */
	@Override
	public Locator locator() {
		return wd().locator(getSelectorCSS());
	}

	/**
	 * The retrying assertions for the row's element.
	 */
	public LocatorAssertions expect() {
		return wd().expect(locator());
	}

	/**
	 * The cell in the column with this (0-based) index.
	 */
	public Locator cellLocator(int columnIndex) {
		return wd().locator(getCellSelectorCss(columnIndex));
	}

	private String getSelectorCSS() {
		String tableSelector = m_dataTable.getSelectorSupplier().get();
		return tableSelector + " tbody > :nth-child(" + (m_rowIndex + 1) + ")";			// The idiots made it 1 based.
	}

	public String getCellSelectorCss(int columnIndex) {
		return getSelectorCSS() + " > :nth-child(" + (columnIndex + 1) + ")";
	}

	/**
	 * The selector for a component inside one cell of this row. A component whose
	 * testid was set explicitly renders that id as it is, but an id that DomUI
	 * calculated itself is prefixed with the repeat id of the row it sits in
	 * (/r3/lbtn_Order) - and a page object only knows the part after that prefix,
	 * because that part is the same in every row. So: take the plain id when the
	 * cell has it, and otherwise match the end of a repeated one.
	 */
	public String getCellComponentSelectorCss(int columnIndex, String componentTestID) {
		String cellSelector = getCellSelectorCss(columnIndex);
		String exact = cellSelector + " " + PlaywrightConnector.getTestIDSelector(componentTestID);
		if(wd().isPresent(wd().locator(exact)))
			return exact;
		return cellSelector + " *[" + PlaywrightConnector.TESTID_ATTRIBUTE + "$='/" + componentTestID + "']";
	}
}
