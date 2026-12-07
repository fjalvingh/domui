package to.etc.domui.test.ui.maxgraph;

import com.microsoft.playwright.ElementHandle;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Mouse;
import com.microsoft.playwright.options.BoundingBox;
import org.junit.Assert;
import org.junit.Test;
import to.etc.domui.playwright.core.AbstractPlaywrightTest;
import to.etc.domui.playwright.core.UiKey;
import to.etc.domuidemo.pages.components.graph.BasicGraphPage;
import to.etc.domuidemo.pages.components.graph.ChangingGraphPage;
import to.etc.domuidemo.pages.components.graph.EditableGraphPage;
import to.etc.domuidemo.pages.components.graph.ExportGraphPage;
import to.etc.domuidemo.pages.components.graph.GraphEditorPage;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The drawing a {@link to.etc.domui.maxgraph.MaxGraphPanel} makes is not in the page's
 * HTML: the browser asks for the model and builds the SVG from it. So the thing to test
 * is that the SVG arrives, and that what it contains is what the Java model said.
 *
 * The user's gestures in the drawing are done with the mouse at the centre of what they
 * act on, not as clicks on elements: maxGraph takes its events from the canvas around the
 * svg, so Playwright's check that the clicked element itself receives the click does not
 * apply there.
 *
 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
 */
public class ITMaxGraphPanel extends AbstractPlaywrightTest {
	/** Every label in the drawing, in document order. */
	static private final String LABELS = "//div[contains(@class,'ui-mxgr')]//*[local-name()='text']";

	/** The drawing itself: one svg, made once and then changed in place. */
	static private final String DRAWING = "//div[contains(@class,'ui-mxgr')]//*[local-name()='svg']";

	static private String labelXPath(String text) {
		return "//div[contains(@class,'ui-mxgr')]//*[local-name()='text'][normalize-space(text())='" + text + "']";
	}

	private Locator label(String text) {
		return wd().locator(labelXPath(text));
	}

	private Locator ellipseFilled(String color) {
		return wd().locator("//div[contains(@class,'ui-mxgr')]//*[local-name()='ellipse'][@fill='" + color + "']");
	}

	private Locator edges() {
		return wd().locator(EDGES);
	}

	/** Waits for at least this many elements: the nth of them, counting from 1, must be there. */
	private void expectAtLeast(Locator locator, int count) {
		wd().expect(locator.nth(count - 1)).isAttached();
	}

	/** Waits for fewer than this many elements: the nth of them, counting from 1, must be gone. */
	private void expectFewerThan(Locator locator, int count) {
		wd().expect(locator.nth(count - 1)).not().isAttached();
	}

	@Test
	public void theDrawingIsBuiltFromTheModel() throws Exception {
		wd().openScreen(BasicGraphPage.class);

		//-- The five nodes and the two labelled edges of the model on that page.
		expectAtLeast(wd().locator(LABELS), 7);
		wd().expect(label("Order arrives")).isAttached();			// The model's start node,
		wd().expect(label("In stock?")).isAttached();				// its decision,
		wd().expect(label("yes")).isAttached();					// and an edge label.
	}

	/**
	 * A full re-render throws the browser-side instance away and creates it again, so the
	 * drawing has to come back from the model unchanged.
	 */
	@Test
	public void theDrawingSurvivesAFullRefresh() throws Exception {
		wd().openScreen(BasicGraphPage.class);
		expectAtLeast(wd().locator(LABELS), 7);

		wd().refresh();
		expectAtLeast(wd().locator(LABELS), 7);
		wd().expect(label("Order arrives")).isAttached();
	}

	/*----------------------------------------------------------------------*/
	/*	CODING:	The server changing a drawing that is on the screen         */
	/*----------------------------------------------------------------------*/

	/**
	 * The buttons of {@link ChangingGraphPage} change the Java model and nothing else, so
	 * what has to arrive in the browser is a change to the drawing that is there - not a
	 * new drawing. The svg element being the same one afterwards is what says so: a rebuilt
	 * component would have removed it from the page.
	 */
	@Test
	public void theServerChangesTheDrawingInPlace() throws Exception {
		wd().openScreen(ChangingGraphPage.class);
		expectAtLeast(wd().locator(LABELS), 3);               // The hub and its two satellites.
		ElementHandle drawing = wd().locator(DRAWING).elementHandle();

		wd().cmd().click().on("button_Add_a_satellite");
		wd().expect(label("Satellite 3")).isAttached();

		Assert.assertEquals("The drawing must have been changed, not made again",
			Boolean.TRUE, drawing.evaluate("e => e.isConnected"));
	}

	@Test
	public void aCellRemovedInTheModelDisappears() throws Exception {
		wd().openScreen(ChangingGraphPage.class);
		wd().expect(label("Satellite 2")).isAttached();

		wd().cmd().click().on("button_Remove_a_satellite");
		wd().expect(label("Satellite 2")).not().isAttached();
		wd().expect(label("Satellite 1")).isAttached();			// Only the satellite that was removed is gone.
	}

	@Test
	public void aRelabelledCellShowsItsNewLabel() throws Exception {
		wd().openScreen(ChangingGraphPage.class);
		wd().expect(label("Hub")).isAttached();

		wd().cmd().click().on("button_Rename_the_hub");
		wd().expect(label("Hub, renamed")).isAttached();
	}

	@Test
	public void aRestyledCellIsRedrawnInItsNewStyle() throws Exception {
		wd().openScreen(ChangingGraphPage.class);
		wd().expect(ellipseFilled("#dae8fc")).isAttached();

		wd().cmd().click().on("button_Recolour_the_hub");
		wd().expect(ellipseFilled("#f8cecc")).isAttached();
	}

	/*----------------------------------------------------------------------*/
	/*	CODING:	The user changing a drawing, and a server that decides       */
	/*----------------------------------------------------------------------*/

	/**
	 * Dragging a node has to reach the Java model: the page says where the model put it,
	 * which it can only know from the change the browser sent.
	 */
	@Test
	public void draggingANodeMovesItInTheModel() throws Exception {
		wd().openScreen(EditableGraphPage.class);
		wd().expect(label("Drag me 1")).isAttached();

		drag(label("Drag me 1"), 260, 60);
		wd().expect(logLineContaining("Moved Drag me 1")).isAttached();
	}

	/**
	 * A refused deletion has to put the drawing back - the node the browser threw away, and
	 * the edges the browser took with it.
	 */
	@Test
	public void aRefusedDeleteBringsTheCellBack() throws Exception {
		wd().openScreen(EditableGraphPage.class);
		wd().expect(label("The hub stays")).isAttached();
		int edges = edges().count();

		delete(label("The hub stays"));
		wd().expect(logLineContaining("Refused")).isAttached();

		wd().expect(label("The hub stays")).isAttached();				// The hub must be back,
		wd().expect(edges()).hasCount(edges);							// and the edges that went with it too.
	}

	/** And a deletion that is accepted really does remove it, edge and all. */
	@Test
	public void anAcceptedDeleteRemovesTheCell() throws Exception {
		wd().openScreen(EditableGraphPage.class);
		wd().expect(label("Drag me 3")).isAttached();
		int edges = edges().count();

		delete(label("Drag me 3"));
		wd().expect(label("Drag me 3")).not().isAttached();
		wd().expect(logLineContaining("Deleted the edge to Drag me 3")).isAttached();
		expectFewerThan(edges(), edges);								// The edge to it must be gone as well.
	}

	/** What an edge is drawn with; maxGraph uses more than one path per edge, so only counts of it compare. */
	static private final String EDGES = "//div[contains(@class,'ui-mxgr')]//*[local-name()='path'][@fill='none']";

	/** One line of what the page says the model was told. */
	private Locator logLineContaining(String text) {
		return wd().locator("//div[contains(@class,'dm-tut-q')]/div[contains(text(),'" + text + "')]");
	}

	/** Where the centre of what this points at is now. */
	static private double[] centreOf(Locator what) {
		BoundingBox box = what.boundingBox();
		if(null == box)
			throw new IllegalStateException("Not visible: " + what);
		return new double[]{box.x + box.width / 2, box.y + box.height / 2};
	}

	/** Press the mouse on what this points at, move it by dx, dy, and let go. */
	private void drag(Locator what, int dx, int dy) {
		double[] from = centreOf(what);
		Mouse mouse = wd().page().mouse();
		mouse.move(from[0], from[1]);
		mouse.down();
		mouse.move(from[0] + dx, from[1] + dy, new Mouse.MoveOptions().setSteps(10));
		mouse.up();
		wd().waitForIdle();
	}

	/** Click the mouse at the centre of what this points at. */
	private void clickAt(Locator what) {
		double[] at = centreOf(what);
		wd().page().mouse().click(at[0], at[1]);
		wd().waitForIdle();
	}

	/**
	 * Delete what this locator points at: click it to select, then press Delete. The drawing
	 * only gets key events while it holds the focus, which the click gives it.
	 */
	private void delete(Locator what) {
		clickAt(what);
		wd().press(UiKey.DELETE);
	}

	/*----------------------------------------------------------------------*/
	/*	CODING:	The user adding to a drawing                                */
	/*----------------------------------------------------------------------*/

	/**
	 * A palette item dropped in the drawing is a request, not a cell: what appears is what
	 * the page made of it, with the id the model gave it.
	 */
	@Test
	public void aDroppedPaletteItemBecomesTheNodeThePageMakes() throws Exception {
		wd().openScreen(GraphEditorPage.class);
		wd().expect(label("Start here")).isAttached();

		drag(paletteItem("Done"), 300, 220);
		wd().expect(logLineContaining("Added a done")).isAttached();
		wd().expect(label("Done")).isAttached();						// The node the page made is in the drawing.
	}

	/**
	 * And a connection drawn between two nodes is a request too. It starts from the dot in
	 * the middle of a node, which maxGraph only puts there once the pointer is over it.
	 */
	@Test
	public void aDrawnConnectionBecomesTheEdgeThePageMakes() throws Exception {
		wd().openScreen(GraphEditorPage.class);
		wd().expect(label("Start here")).isAttached();
		drag(paletteItem("Done"), 300, 220);
		wd().expect(label("Done")).isAttached();
		int edges = edges().count();

		connect(label("Start here"), label("Done"));
		wd().expect(logLineContaining("Connected Start here to Done")).isAttached();
		expectAtLeast(edges(), edges + 1);								// The edge the page made is in the drawing.
	}

	/**
	 * And a connection the page will not make is not drawn: there is nothing to take back,
	 * because the browser never made anything.
	 */
	@Test
	public void aConnectionThePageRefusesIsNotDrawn() throws Exception {
		wd().openScreen(GraphEditorPage.class);
		wd().expect(label("Start here")).isAttached();
		drag(paletteItem("Done"), 300, 220);
		wd().expect(label("Done")).isAttached();

		connect(label("Done"), label("Start here"));
		wd().expect(logLineContaining("Refused")).isAttached();
		wd().expect(edges()).hasCount(0);								// Nothing may have been drawn.
	}

	/** Renaming a cell in place is an ordinary change, and goes the ordinary way. */
	@Test
	public void renamingACellInPlaceReachesTheModel() throws Exception {
		wd().openScreen(GraphEditorPage.class);
		wd().expect(label("Start here")).isAttached();

		double[] at = centreOf(label("Start here"));
		Mouse mouse = wd().page().mouse();
		mouse.dblclick(at[0], at[1]);
		wd().page().keyboard().press("ControlOrMeta+A");
		wd().page().keyboard().type("Renamed");

		//-- The editor commits when the drawing is clicked outside of it.
		BoundingBox canvas = wd().locator(CANVAS).boundingBox();
		mouse.click(canvas.x + 20, canvas.y + 20);

		wd().expect(logLineContaining("label")).isAttached();
		wd().expect(label("Renamed")).isAttached();					// The drawing shows the new label.
	}

	/**
	 * Bending an edge is a change to its waypoints. The handle to bend it by sits in the
	 * middle of the edge, where the edge itself is, so selecting and bending are the same
	 * point twice.
	 */
	@Test
	public void bendingAnEdgeReachesTheModel() throws Exception {
		wd().openScreen(EditableGraphPage.class);
		wd().expect(label("The hub stays")).isAttached();

		Locator edge = edges().first();
		clickAt(edge);
		drag(edge, -60, 30);

		wd().expect(logLineContaining("points")).isAttached();
	}

	/*----------------------------------------------------------------------*/
	/*	CODING:	Taking it back again                                        */
	/*----------------------------------------------------------------------*/

	/**
	 * The point of undo living on the server: the browser threw the node away and has
	 * nothing left to make one from, while the model still has the cell itself. So the node
	 * comes back as the same cell - and, because deleting it deleted the edge that hung on
	 * it, the edge comes back with it, in one step.
	 */
	@Test
	public void undoBringsBackADeletedNodeAndItsEdge() throws Exception {
		wd().openScreen(GraphEditorPage.class);
		wd().expect(label("Start here")).isAttached();
		drag(paletteItem("Done"), 300, 220);
		wd().expect(label("Done")).isAttached();
		connect(label("Start here"), label("Done"));
		wd().expect(logLineContaining("Connected Start here to Done")).isAttached();
		int edges = edges().count();

		delete(label("Done"));
		wd().expect(label("Done")).not().isAttached();
		expectFewerThan(edges(), edges);								// The edge must have gone with it.

		wd().cmd().click().on("button_Undo");
		wd().expect(label("Done")).isAttached();
		wd().expect(edges()).hasCount(edges);							// And both come back together.
	}

	/** What the page made of a palette drop is undone like anything else, and redone again. */
	@Test
	public void undoAndRedoOfAPaletteDrop() throws Exception {
		wd().openScreen(GraphEditorPage.class);
		wd().expect(label("Start here")).isAttached();

		drag(paletteItem("Decision?"), 300, 220);
		wd().expect(label("Decision?")).isAttached();

		wd().cmd().click().on("button_Undo");
		wd().expect(label("Decision?")).not().isAttached();

		wd().cmd().click().on("button_Redo");
		wd().expect(label("Decision?")).isAttached();
		wd().expect(label("Start here")).isAttached();				// The drawing the user started from is never undone away.
	}

	/**
	 * ctrl-Z in the drawing is the same undo: the browser only says the key was pressed, and
	 * what comes back is the ordinary list of changes.
	 */
	@Test
	public void theCtrlZKeystrokeUndoes() throws Exception {
		wd().openScreen(GraphEditorPage.class);
		wd().expect(label("Start here")).isAttached();
		drag(paletteItem("Done"), 300, 220);
		wd().expect(label("Done")).isAttached();

		//-- The drawing only gets key events while it has the focus, which a click in it gives it.
		clickAt(label("Start here"));
		wd().page().keyboard().press("Control+z");
		wd().waitForIdle();

		wd().expect(label("Done")).not().isAttached();
	}

	/*----------------------------------------------------------------------*/
	/*	CODING:	Arranging the drawing                                       */
	/*----------------------------------------------------------------------*/

	/**
	 * A layout runs in the browser, but what it moves has to reach the model - so the page
	 * hears about the same geometry changes it hears about when a user drags a node.
	 */
	@Test
	public void arrangingReportsWhereEverythingEndedUp() throws Exception {
		wd().openScreen(GraphEditorPage.class);
		wd().expect(label("Start here")).isAttached();
		drag(paletteItem("Task"), 320, 240);
		wd().expect(logLineContaining("Added a task")).isAttached();

		wd().cmd().click().on("button_Arrange");
		wd().expect(logLineContaining("Changed: geometry of Start here")).isAttached();
		wd().expect(logLineContaining("Changed: geometry of Task")).isAttached();
	}

	/**
	 * The drawing on {@link ChangingGraphPage} may not be touched by the user at all, and is
	 * arranged all the same - and the model keeps where the layout put things, which is what
	 * a full refresh proves: it rebuilds the drawing from the model.
	 */
	@Test
	public void aReadOnlyDrawingIsArrangedAndTheModelKeepsIt() throws Exception {
		wd().openScreen(ChangingGraphPage.class);
		wd().expect(label("Hub")).isAttached();
		BoundingBox before = label("Hub").boundingBox();

		wd().cmd().click().on("button_Arrange");
		wd().page().waitForFunction("([xp, x, y]) => {"
			+ " const e = document.evaluate(xp, document, null, XPathResult.FIRST_ORDERED_NODE_TYPE, null).singleNodeValue;"
			+ " if(!e) return false;"
			+ " const r = e.getBoundingClientRect();"
			+ " return Math.abs(r.x - x) > 0.5 || Math.abs(r.y - y) > 0.5; }",
			List.of(labelXPath("Hub"), Double.valueOf(before.x), Double.valueOf(before.y)));
		BoundingBox arranged = label("Hub").boundingBox();

		wd().refresh();
		wd().expect(label("Hub")).isAttached();
		BoundingBox rebuilt = label("Hub").boundingBox();
		Assert.assertTrue("The drawing must come back where the layout left it, not where it started"
				+ " (was " + before.x + "," + before.y + ", arranged to " + arranged.x + "," + arranged.y + ", rebuilt at " + rebuilt.x + "," + rebuilt.y + ")",
			Math.abs(arranged.x - rebuilt.x) <= 3 && Math.abs(arranged.y - rebuilt.y) <= 3);
	}

	/*----------------------------------------------------------------------*/
	/*	CODING:	A picture of the drawing                                    */
	/*----------------------------------------------------------------------*/

	/**
	 * A picture is made in the browser and posted back, so what proves it arrived is the
	 * page showing what it got: a file this server now has, served back to the browser as
	 * an image. If the bytes were not a png, that image would not load.
	 */
	@Test
	public void aPngArrivesAtTheServer() throws Exception {
		wd().openScreen(ExportGraphPage.class);
		wd().expect(label("Order arrives")).isAttached();

		wd().cmd().click().on("button_Send_the_PNG_here");
		wd().expect(exportedLineContaining("The png arrived here")).isAttached();
		waitForExportedImageToLoad();
	}

	/** The same, in the other format: an svg document, served back and drawn. */
	@Test
	public void anSvgArrivesAtTheServer() throws Exception {
		wd().openScreen(ExportGraphPage.class);
		wd().expect(label("Order arrives")).isAttached();

		wd().cmd().click().on("button_Send_the_SVG_here");
		wd().expect(exportedLineContaining("The svg arrived here")).isAttached();
		waitForExportedImageToLoad();
	}

	/**
	 * The picture is of the drawing as it is at that moment, not of the model as the page
	 * built it: dragging a node further out makes the next picture wider.
	 */
	@Test
	public void aPictureIsOfTheDrawingAsItIsNow() throws Exception {
		wd().openScreen(ExportGraphPage.class);
		wd().expect(label("Ship it")).isAttached();

		wd().cmd().click().on("button_Send_the_PNG_here");
		wd().expect(exportedLineContaining("The png arrived here")).isAttached();
		int before = exportedWidth();
		Assert.assertTrue("The picture must have a size", before > 0);

		drag(label("Ship it"), 200, 0);
		wd().cmd().click().on("button_Send_the_PNG_here");
		wd().page().waitForFunction("before => {"
			+ " const p = document.querySelector(\"*[testid='exported'] p\");"
			+ " const m = p && /(\\d+) by /.exec(p.textContent);"
			+ " return m != null && parseInt(m[1]) > before; }", Integer.valueOf(before));
	}

	private Locator exportedLineContaining(String text) {
		return wd().locator("//div[@testid='exported']//p[contains(text(),'" + text + "')]");
	}

	/** How wide the picture that came back is, as the page reports it. */
	private int exportedWidth() {
		Matcher matcher = Pattern.compile("(\\d+) by ").matcher(wd().getText(wd().locator("*[testid='exported'] p")));
		return matcher.find() ? Integer.parseInt(matcher.group(1)) : 0;
	}

	/**
	 * Waits until the browser has loaded the image the server served: a picture that did not
	 * arrive, or arrived broken, stays zero wide.
	 */
	private void waitForExportedImageToLoad() {
		wd().page().waitForFunction("() => { const i = document.querySelector(\"*[testid='exported'] img\"); return i != null && i.naturalWidth > 0; }");
	}

	static private final String CANVAS = ".ui-mxgr-canvas";

	private Locator paletteItem(String label) {
		return wd().locator("//div[contains(@class,'ui-mxgr-pi')][normalize-space(text())='" + label + "']");
	}


	/**
	 * Draw a connection from one node to another. The dot that starts it appears only while
	 * the pointer is over the node, and maxGraph needs a move onto the dot itself before it
	 * counts as the thing being dragged.
	 */
	private void connect(Locator from, Locator to) {
		double[] source = centreOf(from);
		Mouse mouse = wd().page().mouse();
		mouse.move(source[0], source[1]);
		mouse.move(source[0] + 1, source[1] + 1);
		double[] icon = centreOf(wd().locator("//div[contains(@class,'ui-mxgr-canvas')]//*[local-name()='image']"));
		double[] target = centreOf(to);
		mouse.move(icon[0], icon[1]);
		mouse.down();
		mouse.move(target[0], target[1], new Mouse.MoveOptions().setSteps(10));
		mouse.up();
		wd().waitForIdle();
	}
}
