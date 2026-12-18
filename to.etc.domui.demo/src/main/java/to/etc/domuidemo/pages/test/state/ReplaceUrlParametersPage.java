package to.etc.domuidemo.pages.test.state;

import org.eclipse.jdt.annotation.Nullable;
import to.etc.domui.annotations.UIUrlParameter;
import to.etc.domui.component.buttons.DefaultButton;
import to.etc.domui.component.layout.ContentPanel;
import to.etc.domui.dom.html.Div;
import to.etc.domui.dom.html.HTag;
import to.etc.domui.dom.html.UrlPage;
import to.etc.domui.state.UIGoto;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * A page replaces its URL parameters without leaving the page, as a page does after it saved a new record. Check by
 * hand: after "Replace the parameters" the browser shows the new URL and the instance number stays the same; a
 * browser refresh finds the same instance (the counter keeps its value); "Open a sub page" and back shows the new
 * URL; browser Back goes to the page before this one, as replacing adds no history entry; "Replace with a large
 * parameter" does the same for parameters too large for a URL.
 */
public class ReplaceUrlParametersPage extends UrlPage {
	private static final AtomicInteger INSTANCES = new AtomicInteger();

	private final int m_instance = INSTANCES.incrementAndGet();

	private int m_clicks;

	@Nullable
	private String m_id;

	@Nullable
	private String m_big;

	private final Div m_state = new Div();

	@Override
	public void createContent() throws Exception {
		ContentPanel cp = new ContentPanel();
		add(cp);
		cp.add(new HTag(1, "Replacing the URL parameters of a page"));
		cp.add(m_state);
		showState();

		DefaultButton countB = new DefaultButton("Count", () -> {
			m_clicks++;
			showState();
		});
		countB.setTestID("count");
		cp.add(countB);

		DefaultButton replaceB = new DefaultButton("Replace the parameters", () -> replace(null));
		replaceB.setTestID("replace");
		cp.add(replaceB);

		DefaultButton largeB = new DefaultButton("Replace with a large parameter", () -> replace("x".repeat(2000)));
		largeB.setTestID("large");
		cp.add(largeB);

		DefaultButton subB = new DefaultButton("Open a sub page", () -> UIGoto.moveSub(ReplaceUrlParametersSubPage.class));
		subB.setTestID("sub");
		cp.add(subB);
	}

	private void replace(@Nullable String big) throws Exception {
		String id = String.valueOf(m_instance * 1000 + ++m_clicks);
		if(null == big)
			replaceUrlParameters("id", id);
		else
			replaceUrlParameters("id", id, "big", big);
		m_id = id;
		m_big = big;
		showState();
	}

	private void showState() {
		m_state.removeAllChildren();
		String big = m_big;
		m_state.add("Instance " + m_instance + ", counter " + m_clicks + ", parameter id=" + m_id + (null == big ? "" : ", parameter big of " + big.length() + " characters"));
	}

	@UIUrlParameter(name = "id", mandatory = false)
	@Nullable
	public String getId() {
		return m_id;
	}

	public void setId(@Nullable String id) {
		m_id = id;
	}

	@UIUrlParameter(name = "big", mandatory = false)
	@Nullable
	public String getBig() {
		return m_big;
	}

	public void setBig(@Nullable String big) {
		m_big = big;
	}
}
