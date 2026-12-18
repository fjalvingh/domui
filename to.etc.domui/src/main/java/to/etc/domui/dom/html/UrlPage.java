/*
 * DomUI Java User Interface library
 * Copyright (c) 2010 by Frits Jalvingh, Itris B.V.
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 *
 * This library is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this library; if not, write to the Free Software
 * Foundation, Inc., 51 Franklin Street, Fifth Floor, Boston, MA  02110-1301  USA
 *
 * See the "sponsors" file for a list of supporters.
 *
 * The latest version of DomUI and related code, support and documentation
 * can be found at http://www.domui.org/
 * The contact for the project is Frits Jalvingh <jal@etc.to>.
 */
package to.etc.domui.dom.html;

import com.google.errorprone.annotations.OverridingMethodsMustInvokeSuper;
import org.eclipse.jdt.annotation.NonNull;
import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import to.etc.domui.component.layout.BreadCrumb;
import to.etc.domui.component.layout.Window;
import to.etc.domui.component.layout.title.AppPageTitleBar;
import to.etc.domui.component.misc.MessageFlare;
import to.etc.domui.dom.errors.UIMessage;
import to.etc.domui.dom.html.Page.AsyncMessageLink;
import to.etc.domui.logic.ILogicContext;
import to.etc.domui.logic.LogicContextImpl;
import to.etc.domui.server.DomApplication;
import to.etc.domui.server.IRequestContext;
import to.etc.domui.server.RequestContextImpl;
import to.etc.domui.state.IPageParameters;
import to.etc.domui.state.PageParameters;
import to.etc.domui.state.UIContext;
import to.etc.domui.state.UIGoto;
import to.etc.domui.state.WindowSession;
import to.etc.domui.themes.DefaultThemeVariant;
import to.etc.domui.themes.IThemeVariant;
import to.etc.domui.util.Constants;
import to.etc.domui.util.DomUtil;
import to.etc.webapp.query.IQDataContextSource;
import to.etc.webapp.query.QContextManager;
import to.etc.webapp.query.QDataContext;

import java.util.ArrayList;
import java.util.List;


/**
 * The base for all pages that can be accessed through URL's. This is mostly a
 * dummy class which ensures that all pages/fragments properly extend from DIV,
 * ensuring that the Page logic can replace the "div" tag with a "body" tag for
 * root fragments.
 *
 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
 * Created on Sep 1, 2008
 */
@NonNullByDefault
public class UrlPage extends AbstractPage {
	/** The title for the page in the head's TITLE tag. */
	@Nullable
	private String m_pageTitle;


	final private List<IWebActionListener> m_actionListeners = new ArrayList<>(1);

	/** When set the page will be refreshed when it is being reloaded (unshelved) */
	private boolean m_refreshOnReload;

	public UrlPage() {
	}

	/**
	 * Set the style of the theme to use for the entire page. The normal style is "default", represented
	 * by {@link DefaultThemeVariant#INSTANCE}.
	 */
	public final void setThemeVariant(@NonNull IThemeVariant themeVariant) {
		UIContext.getRequestContext().setThemeVariant(themeVariant);
	}

	/**
	 * Gets called when a page is reloaded (for ROOT pages only).
	 */
	public void onReload() throws Exception {}

	/**
	 * Called when the page gets destroyed (navigation or such).
	 */
	public void onDestroy() throws Exception {}

	public final void internalOnDestroy() throws Exception {
		onDestroy();
	}

	public void onAfterRequest() throws Exception {

	}

	/**
	 * Get the page name used for {@link AppPageTitleBar} and {@link BreadCrumb} related code. To set the head title use the
	 * "title" property.
	 */
	@Nullable
	public String getPageTitle() {
		return m_pageTitle;
	}

	@Override
	@NonNull
	public String getTestRepeatId() {
		return "";
	}

	/**
	 * Set the page name used for {@link AppPageTitleBar} and {@link BreadCrumb} related code. To set the head title use the
	 * "title" property.
	 */
	public void setPageTitle(@Nullable String pageTitle) {
		m_pageTitle = pageTitle;
	}

	/**
	 * Adds javascript to close page window.
	 */
	public void closeWindow() {
		appendJavascript("window.close();");
	}

	/**
	 * In case that stretch layout is used, this needs to be called for UrlPage that does not have already set height on its body (usually case for normal UrlPage that is shown inside new browser popup window - it is not needed for regular subclasses of {@link Window}).
	 */
	protected void fixStretchBody() {
		//Since html and body are not by default 100% anymore we need to make it like this here in order to enable stretch to work.
		//We really need this layout support in domui!).
		appendCreateJS("$(document).ready(function() {$('body').addClass('ui-stretch-body');$('html').height('100%'); " + getCustomUpdatesCallJS() + "});");
	}

	/**
	 * In case that stretch layout is used, for page that does not use default ui-content padding (unkludged),
	 * this needs to be called for UrlPage that does not have already set height on its body.
	 * Usual case is that UrlPage is shown inside new browser popup window - so, it is not needed for regular subclasses of {@link Window}.
	 */
	protected void fixStretchBodyUnkludged() {
		//Since html and body are not by default 100% anymore we need to make it like this here in order to enable stretch to work.
		//We really need this layout support in domui!).
		appendCreateJS("$(document).ready(function() {$('html').height('100%');$('body').height('100%');" + getCustomUpdatesCallJS() + "});");
	}

	///**
	// * This is the root implementation to get the "shared context" for database access. Override this to get
	// * a different "default".
	// * @see to.etc.domui.dom.html.NodeBase#getSharedContext()
	// */
	//@Override
	//@NonNull
	//public QDataContext getSharedContext() throws Exception {
	//	return getSharedContext(QContextManager.DEFAULT);
	//}

	@NonNull
	final public QDataContext getSharedContext(@NonNull String key) throws Exception {
		return getSharedContextFactory(key).getDataContext();
	}

	@Override
	@NonNull
	public IQDataContextSource getSharedContextFactory(@NonNull String key) {
		return QContextManager.getDataContextFactory(key, getPage().getContextContainer(key));
	}

	@Override
	protected void onForceRebuild() {
		super.onForceRebuild();
		getPage().getConversation().setAttribute(LogicContextImpl.class.getName(), null);
	}

	/**
	 * EXPERIMENTAL Returns the business logic context for the current form.
	 */
	@Override
	@NonNull
	public ILogicContext lc() throws Exception {
		ILogicContext lc = (ILogicContext) getPage().getConversation().getAttribute(LogicContextImpl.class.getName());
		if(null == lc) {
			lc = new LogicContextImpl(getSharedContext());
			getPage().getConversation().setAttribute(LogicContextImpl.class.getName(), lc);
		}
		return lc;
	}

	/**
	 * Replace the URL parameters of this page without leaving it; see {@link Page#replacePageParameters(IPageParameters)}.
	 */
	public void replaceUrlParameters(@NonNull IPageParameters parameters) throws Exception {
		getPage().replacePageParameters(parameters);
	}

	/**
	 * Replace the URL parameters of this page without leaving it, given as for {@link PageParameters#PageParameters(Object...)};
	 * see {@link Page#replacePageParameters(IPageParameters)}.
	 */
	public void replaceUrlParameters(@NonNull Object... parameters) throws Exception {
		getPage().replacePageParameters(new PageParameters(parameters));
	}

	public void forceReloadData() throws Exception {
		resetAllSharedContexts();
		DomApplication.get().getInjector().injectPageValues(this, getPage().getPageParameters());    // Force reload of all parameters
		forceRebuild();
	}

	/**
	 * Use this only in cases when you really want to have fresh shared context -> in order to fetch all data fresh from database.
	 */
	public void resetAllSharedContexts() {
		getPage().getConversation().setAttribute(LogicContextImpl.class.getName(), null);            // Destroy any context
		QContextManager.closeSharedContexts(getPage().getConversation());            // Drop all connections
	}

	@Override
	public void componentHandleWebAction(@NonNull RequestContextImpl ctx, @NonNull String action) throws Exception {
		//-- is there a listener for this?
		for(IWebActionListener listener : m_actionListeners) {
			if(listener.onAction(action, ctx))
				return;
		}

		super.componentHandleWebAction(ctx, action);
	}

	public void addListener(IWebActionListener listener) {
		m_actionListeners.add(listener);
	}

	public void removeListener(IWebActionListener listener) {
		m_actionListeners.remove(listener);
	}

	@Override protected void internalUnshelve() throws Exception {
		super.internalUnshelve();
		if(m_refreshOnReload) {
			m_refreshOnReload = false;
			forceReloadData();
		}
	}

	public void refreshOnReload() {
		m_refreshOnReload = true;
	}

	/**
	 * Get all system broadcast messages for the page, and clear that list (empty the postbox).
	 */
	public List<?> getPostboxAndClear() {
		return getPage().getPageMessagesAndClear();
	}

	/**
	 * Returns an asynchronous link that can be used to signal the page when some event occurs,
	 * but which will disappear if the page is destroyed before that happens.
	 */
	public AsyncMessageLink postbox() {
		return getPage().postbox();
	}

	/**
	 * Redirects to URL after specified milliseconds
	 * @param url to redirect to
	 * @param milliseconds after which redirect occurs
	 */
	public void redirectIn(String url, long milliseconds) {
		appendJavascript("setTimeout(function() { window.location.href = \"" + url + "\"; }, " + milliseconds + ");");
	}

	@Override
	@OverridingMethodsMustInvokeSuper
	protected void afterCreateContent() throws Exception {
		super.afterCreateContent();
		IRequestContext requestContext = UIContext.internalGetContext();
		if(null != requestContext) {
			internalHandleSessionUIMessages(requestContext.getWindowSession());
		}
	}

	/**
	 * Shows the single shot UI Message(s) if any are registered inside the session.
	 * If such are found and shown, they are also removed from the session - as single shot means show it once and then clear it.
	 *
	 * @param windowSession stores the single shot messages
	 * @throws Exception
	 */
	public void internalHandleSessionUIMessages(WindowSession windowSession) throws Exception {
		List<UIMessage> ml = (List<UIMessage>) windowSession.getAttribute(UIGoto.SINGLESHOT_MESSAGE);
		if(ml != null) {
			if(!ml.isEmpty()) {
				build();
				for(UIMessage m : ml) {
					if(DomUtil.USERLOG.isDebugEnabled()) {
						String cid = getPage().getPageParameters().getString(Constants.PARAM_CONVERSATION_ID, null);
						DomUtil.USERLOG.debug(cid + ": page reload message = " + m.getMessage());
					}

					MessageFlare mf = MessageFlare.display(this, m);
					mf.setTestID("SingleShotMsg");
				}
			}
			windowSession.setAttribute(UIGoto.SINGLESHOT_MESSAGE, null);
		}
	}
}
