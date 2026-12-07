package to.etc.domui.test.ui.componenterrors;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.options.BoundingBox;
import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.junit.Assert;
import org.junit.Before;
import to.etc.domui.test.ui.imagehelper.ImageHelper;
import to.etc.domui.playwright.core.AbstractSinglePagePlaywrightTest;
import to.etc.domui.playwright.core.ScreenInspector;
import to.etc.domui.playwright.core.PlaywrightConnector;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Base class for tests that check the layout of a form by inspecting a screenshot
 * of it. Every test gets a new browser page, so the screen and its screenshot are
 * made once per test.
 *
 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
 * Created on 12-9-17.
 */
@NonNullByDefault
abstract public class AbstractLayoutTest extends AbstractSinglePagePlaywrightTest {
	/** XPath to the nearest ancestor that is a form label/control pair, from either form layouter. */
	static private final String PARENT_PAIR_XPATH = "xpath=ancestor::*["
		+ "contains(concat(' ', normalize-space(@class), ' '), ' ui-f5-pair ')"
		+ " or contains(concat(' ', normalize-space(@class), ' '), ' ui-f4-row ')][1]";

	@Nullable
	private ScreenInspector m_inspector;

	/**
	 * Opens the screen to test. This is not annotated with @Before here: JUnit does not
	 * run an overriding method that lacks the annotation, so {@link #setUpForm()} calls it.
	 */
	@Override
	abstract public void initializeScreen() throws Exception;

	@Before
	public void setUpForm() throws Exception {
		initializeScreen();
	}

	/**
	 * The screenshot of the screen as it is after {@link #initializeScreen()}, taken the
	 * first time a test asks for it.
	 */
	protected final ScreenInspector si() throws Exception {
		ScreenInspector si = m_inspector;
		if(null == si) {
			si = wd().screenInspector();
			saveImage(si.getScreenImage(), "screenInspector", "Inspected screen");
			m_inspector = si;
		}
		return si;
	}

	public void checkBaseLine(String testID, String componentInputCSS) throws Exception {
		PlaywrightConnector wd = wd();
		Locator comp = wd.byId(testID, componentInputCSS);
		Locator row = getParentPair(comp);
		if(null == row) {
			Assert.fail("The form's label/control pair cannot be located for testid " + testID);
			throw new IllegalStateException();								// Satisfy nullchecking
		}
		Locator label = row.locator("label").first();

		BufferedImage ssComponent = si().elementScreenshot(comp);
		int blComp = ImageHelper.findBaseLine(ssComponent);
		saveBi(ssComponent, blComp, "component-screenshot", "The component");
		int blCompAbs = top(comp) + blComp;

		BufferedImage ssLabel = si().elementScreenshot(label);
		int blLabel = ImageHelper.findBaseLine(ssLabel);
		int blLabelAbs = top(label) + blLabel;
		saveBi(ssLabel, blLabel, "label-screenshot", "The label");

		if(blCompAbs == blLabelAbs)
			return;

		//-- Create an image showing the problem
		BufferedImage biRow = si().elementScreenshot(row);

		BufferedImage r = new BufferedImage(biRow.getWidth(), biRow.getHeight(), BufferedImage.TYPE_INT_ARGB);
		Graphics rg = r.getGraphics();
		rg.drawImage(biRow, 0, 0, biRow.getWidth(), biRow.getHeight(), null);
		rg.dispose();
		biRow = r;

		int rowTop = top(row);
		int relComp = blCompAbs - rowTop;
		int relLabel = blLabelAbs - rowTop;
		int labelWidth = (int) box(label).width;

		Graphics2D graphics = (Graphics2D) biRow.getGraphics();
		graphics.setStroke(new BasicStroke(1));
		graphics.setColor(Color.RED);
		graphics.drawLine(labelWidth, relComp, biRow.getWidth() - 1, relComp);

		graphics.setColor(Color.GREEN);
		graphics.drawLine(0, relLabel, labelWidth, relLabel);
		graphics.dispose();

		saveImage(biRow, "baseline", "The baseline between both elements");

		//-- Dump properties for label and control
		Map<String, String> labelStyles = wd.getComputedStyles(label, a -> !a.startsWith("-"));
		System.out.println("label styles = " + labelStyles);
		Map<String, String> compStyles = wd.getComputedStyles(comp, a -> !a.startsWith("-"));
		System.out.println("comp styles = " + compStyles);

		StringBuilder sb = new StringBuilder();
		Set<String> names = new TreeSet<>(compStyles.keySet());
		names.addAll(labelStyles.keySet());
		sb.append(String.format("%-20s %-40s %-40s\n", "css property", "label value", "component value"));
		for(String name : names) {
			sb.append(String.format("%-20s %-40s %-40s\n", name, labelStyles.get(name), compStyles.get(name)));
		}
		allureText(sb.toString(), "computed css styles");

		Assert.fail("The baseline for the first element is " + ImageHelper.distance(blCompAbs, blLabelAbs) + " the second");
	}

	/**
	 * The label of the form row that contains the element.
	 */
	static public Locator findFormLabelFor(Locator element) {
		Locator row = getParentPair(element);
		if(null == row) {
			Assert.fail("The form's label/control pair cannot be located for the element");
			throw new IllegalStateException();
		}
		return row.locator("label").first();
	}

	/**
	 * Find the form row containing the element passed: the div with class ui-f5-pair
	 * that the {@link to.etc.domui.component2.form4.ResponsiveFormLayouter} makes, or
	 * the tr with class ui-f4-row from the {@link to.etc.domui.component2.form4.TableFormLayouter}.
	 * Returns null if the element is not inside a form.
	 */
	@Nullable
	public static Locator getParentPair(Locator comp) {
		Locator pair = comp.locator(PARENT_PAIR_XPATH);
		return pair.count() == 0 ? null : pair;
	}

	/**
	 * The element's position and size on the page; it must be visible.
	 */
	static public BoundingBox box(Locator element) {
		BoundingBox box = element.boundingBox();
		if(null == box)
			throw new IllegalStateException("The element is not visible: " + element);
		return box;
	}

	static private int top(Locator element) {
		return (int) box(element).y;
	}

	private void saveBi(BufferedImage biAll, int relOne, String baseName, String desc) throws IOException {
		Graphics2D graphics = (Graphics2D) biAll.getGraphics();
		graphics.setStroke(new BasicStroke(1));
		graphics.setColor(Color.RED);
		graphics.drawLine(0, relOne, biAll.getWidth() - 1, relOne);
		saveImage(biAll, baseName, desc);
	}
}
