package to.etc.domuidemo.pages.test.state;

import to.etc.domui.component.buttons.DefaultButton;
import to.etc.domui.component.layout.ContentPanel;
import to.etc.domui.dom.html.HTag;
import to.etc.domui.dom.html.UrlPage;
import to.etc.domui.state.UIGoto;

/**
 * A page shown after {@link ReplaceUrlParametersPage}, to go back to it: the URL then has the replaced parameters.
 */
public class ReplaceUrlParametersSubPage extends UrlPage {
	@Override
	public void createContent() throws Exception {
		ContentPanel cp = new ContentPanel();
		add(cp);
		cp.add(new HTag(1, "A sub page"));
		DefaultButton backB = new DefaultButton("Back", UIGoto::back);
		backB.setTestID("back");
		cp.add(backB);
	}
}
