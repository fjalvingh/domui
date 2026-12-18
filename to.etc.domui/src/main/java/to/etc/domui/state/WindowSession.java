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
package to.etc.domui.state;

import org.eclipse.jdt.annotation.NonNull;
import org.eclipse.jdt.annotation.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import to.etc.domui.dom.html.Page;
import to.etc.domui.dom.html.UrlPage;
import to.etc.domui.server.ApplicationRequestHandler;
import to.etc.domui.server.DomApplication;
import to.etc.domui.server.IRequestContext;
import to.etc.domui.server.PageUrlMapping.UrlAndParameters;
import to.etc.domui.server.RequestContextImpl;
import to.etc.domui.trouble.NotLoggedInException;
import to.etc.domui.util.Constants;
import to.etc.domui.util.DomUtil;
import to.etc.domui.util.INewPageInstantiated;
import to.etc.util.FileTool;
import to.etc.util.StringTool;

import jakarta.servlet.http.HttpSession;
import java.io.File;
import java.io.Serializable;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Manages conversations and the shelve stack. A WindowSession is in charge of all conversations
 * within a given window, and maintains all state there.
 *
 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
 * Created on Oct 24, 2008
 */
final public class WindowSession {
	static final Logger LOG = LoggerFactory.getLogger(WindowSession.class);

	@NonNull
	final private AppSession m_appSession;

	@NonNull
	final private String m_windowID;

	final private boolean m_developerMode;

	final private int m_id;

	static private int m_nextId;

	/**
	 * Map of all active conversations, indexed by conversation ID.
	 */
	final private Map<String, ConversationContext> m_conversationMap = new HashMap<>();

	/**
	 * Recently removed conversations.
	 */
	final private Map<String, Long> m_destroyedConversationMap = new HashMap<>();

	/**
	 * The stack of shelved pages; pages that can be returned to easily.
	 */
	private final List<IShelvedEntry> m_shelvedPageStack = new ArrayList<>();

	private int m_nextCid;

	private boolean m_attached;

	@Nullable
	private Class<? extends ConversationContext> m_targetConversationClass;

	@Nullable
	private Class<? extends UrlPage> m_targetPageClass;

	@Nullable
	private IPageParameters m_targetPageParameters;

	@Nullable
	private ConversationContext m_targetConversation;

	@Nullable
	private MoveMode m_targetMode;

	@Nullable
	private String m_targetURL;

	/**
	 * If set then change the URL context part of the page
	 */
	@Nullable
	private String m_urlContext;

	/**
	 * Timestamp of the last time this WindowSession was used by a request. This is used to determine if a WindowSession has expired
	 */
	private long m_lastUsed;

	/**
	 * When an obituary has been received, this contains the ID of the destruction timer for this session. It contains -1 if no destruction timer is active on this window
	 */
	private int m_obituaryTimer = -1;

	/**
	 * The page tag of the last page that had a request for this window session. Used to decide whether an Obituary is out-of-order.
	 */
	private int m_lastRequestedPageTag;

	/**
	 * The map of all attribute objects added to this window session.
	 */
	private Map<String, Object> m_map = Collections.emptyMap();

	public WindowSession(@NonNull final AppSession session) {
		m_appSession = session;
		m_windowID = DomUtil.generateGUID();
		m_id = nextID();
		m_developerMode = session.getApplication().inDevelopmentMode();
	}

	static private synchronized int nextID() {
		return ++m_nextId;
	}

	@NonNull
	final public DomApplication getApplication() {
		return m_appSession.getApplication();
	}

	@NonNull
	final public String getWindowID() {
		return m_windowID;
	}

	/*--------------------------------------------------------------*/
	/*	CODING:	Conversation stack management.						*/
	/*--------------------------------------------------------------*/

	/**
	 * Return a new, unique ID for a conversation in this user's session.
	 */
	synchronized int nextCID() {
		return ++m_nextCid;
	}

	/**
	 * Locate a conversation by ID. Returns null if the conversation is not found.
	 */
	@Nullable
	public ConversationContext findConversation(@NonNull final String cid) throws Exception {
		ConversationContext cc = m_conversationMap.get(cid);
		if(null != cc)
			internalAttachConversations();
		return cc;
	}

	/**
	 * Add a new conversation to the conversation context.
	 */
	void registerConversation(@NonNull final ConversationContext cc, @Nullable String cid) {
		if(cid == null)
			cid = "c" + nextCID();
		cc.initialize(this, cid);
		m_conversationMap.put(cc.getId(), cc);
	}

	/**
	 * Call the "attach" method for all conversations, indicating that a new request
	 * is going to be handled.
	 */
	public void internalAttachConversations() throws Exception {
		if(m_attached)
			return;
		for(ConversationContext cc : m_conversationMap.values())
			cc.internalAttach();
		m_attached = true;
	}

	/**
	 * Detach all conversations, called just before the request is done.
	 */
	public void internalDetachConversations() {
		//		System.out.println("detachConversations called with state="+m_attached);
		if(!m_attached)
			return;
		m_attached = false;
		for(ConversationContext cc : m_conversationMap.values()) {
			try {
				cc.internalDetach();
			} catch(Exception x) {
				LOG.error("Detach exception: " + x, x);
			}
		}
	}

	/**
	 * Dump all conversations and their resident pages.
	 */
	public void dump() {
		System.out.println("  " + this + ": Conversation list");
		for(ConversationContext cc : m_conversationMap.values()) {
			cc.dump();
		}
		System.out.println("  Page shelve");
		for(int i = 0; i < m_shelvedPageStack.size(); i++) {
			IShelvedEntry se = m_shelvedPageStack.get(i);
			System.out.println("  " + i + ": " + se);
		}

//		System.out.println("  ---- Conversation dump end -----");
	}

	/**
	 * @param sessionDestroyed indicates that the HttpSession has been invalidated somehow, possibly logoout
	 */
	void destroyWindow(boolean sessionDestroyed) {
		destroyConversations(sessionDestroyed);
		destroyDevelopmentStateFile();
	}

	/**
	 * Closes all conversations. This discards all screen data and resources.
	 *
	 * @param sessionDestroyed indicates that the HttpSession has been invalidated somehow, possibly logoout
	 */
	void destroyConversations(boolean sessionDestroyed) {
		m_attached = false;
		for(ConversationContext cc : m_conversationMap.values()) {
			try {
				cc.internalDestroy(sessionDestroyed);
			} catch(Exception x) {
				//x.printStackTrace();							// Not much use to log exceptions on teardown
			}
		}
		m_conversationMap.clear();
	}

	void destroyConversation(@NonNull final ConversationContext cc) {
		if(null == m_conversationMap.remove(cc.getId()))
			return;

		//-- Discard all pages used by this from the shelve stack
		for(int i = m_shelvedPageStack.size(); --i >= 0; ) {
			IShelvedEntry she = m_shelvedPageStack.get(i);
			if(she instanceof ShelvedDomUIPage sdp && sdp.getPage().internalGetConversation() == cc) {
				m_shelvedPageStack.remove(i);
			}
		}

		try {
			if(cc.getState() == ConversationState.ATTACHED)
				cc.internalDetach();
		} catch(Exception x) {
			LOG.error("Exception on onDetach() of destroyed conversation", x);
		}
		try {
			cc.internalDestroy(false);
		} catch(Exception x) {
			LOG.error("Exception in onDestroy() of destroyed conversation", x);
		}

		//-- Add to destroyed conversation map.
		m_destroyedConversationMap.put(cc.getId(), Long.valueOf(System.currentTimeMillis()));
	}

	/**
	 * Quickly check if a conversation is (recently) destroyed, this should prevent "event reordering problems" like in etc.to bugzilla bug#3138.
	 */
	public boolean isConversationDestroyed(@NonNull String ccid) {
		boolean isdestroyed = m_destroyedConversationMap.containsKey(ccid);

		//-- Remove entries if it grows too big.
		if(m_destroyedConversationMap.size() > 20) {
			long cts = System.currentTimeMillis() - 5 * 1000;
			for(Iterator<Map.Entry<String, Long>> it = m_destroyedConversationMap.entrySet().iterator(); it.hasNext(); ) {
				Map.Entry<String, Long> me = it.next();
				if(me.getValue().longValue() < cts)
					it.remove();
			}
		}

		return isdestroyed;
	}

	public ConversationContext createConversation(@NonNull final Class<? extends ConversationContext> clz) throws Exception {
		if(clz == null)
			throw new IllegalStateException("Null");
		ConversationContext cc = clz.newInstance();    // FIXME Should do something with injection and stuff.
		m_appSession.getApplication().internalCallConversationCreated(cc);
		return cc;
	}

	public void acceptNewConversation(@NonNull final ConversationContext cc) throws Exception {
		//-- Drop all "old" conversations, then add the new one
//		destroyConversations();							// ORDERED 1
		registerConversation(cc, null);            // ORDERED 2
		cc.internalAttach();                            // ORDERED 3
		m_attached = true;                                // jal 20090108 "Pages were kept ATTACHED, causing exception on re-entry"
	}

	/*--------------------------------------------------------------*/
	/*	CODING:	Shelving and unshelving page handler.				*/
	/*--------------------------------------------------------------*/

	/**
	 * Shelve the current page, then move to the new one.
	 */
	private void shelvePage(@NonNull final Page shelved) {
		if(shelved == null)
			throw new IllegalStateException("Missing current page??");
		m_shelvedPageStack.add(new ShelvedDomUIPage(this, shelved));
	}

	/**
	 * Get the current contents of the shelved page stack.
	 */
	@NonNull
	public List<IShelvedEntry> getShelvedPageStack() {
		return new ArrayList<>(m_shelvedPageStack);
	}

	/**
	 * Goto handling in EXCEPTION handling mode: only Redirect is allowed here.
	 */
	public boolean handleExceptionGoto(@NonNull final RequestContextImpl ctx, @NonNull final Page currentpg, boolean ajax) throws Exception {
		MoveMode targetMode = getTargetMode();
		if(targetMode == null)
			return false;

		switch(targetMode) {
			default:
				throw new IllegalStateException("UIGoto." + targetMode + " is invalid when calling UIGoto from an exception listener");

			case NEW, SUB, REDIRECT, REPLACE:
				break;
		}
		return handleGoto(ctx, currentpg, ajax);
	}

	/**
	 * This checks whether a new page is to be made resident, instead of the current page.
	 *
	 * @param currentpg The page that is <b>current</b> (the one that issued the MOVE command).
	 */
	public boolean handleGoto(@NonNull final RequestContextImpl ctx, @NonNull final Page currentpg, boolean ajax) throws Exception {
		UIGotoContext gotoCtx = new UIGotoContext(getTargetPageClass(), getTargetPageParameters(), getTargetConversationClass(), getTargetConversation(), getTargetMode(), m_targetURL, ajax,
			currentpg.isDestroyed());
		return internalHandleGoto(ctx, gotoCtx, currentpg, true);
	}

	/**
	 * This gets called after navigation was postponed once on page registered to check exit navigation for existing unsaved changes.
	 *
	 * @param gotoCtx postponed goto context that we are re-invoking
	 */
	public boolean handleGotoOnNavigationCheck(@NonNull final RequestContextImpl ctx, @NonNull final UIGotoContext gotoCtx, Page page) throws Exception {
		return internalHandleGoto(ctx, gotoCtx, page, false);
	}

	private boolean internalHandleGoto(@NonNull final RequestContextImpl ctx, @NonNull final UIGotoContext gotoCtx, @NonNull final Page currentpg, boolean checkNavigation) throws Exception {
		//		System.out.println("GOTO: currentpg=" + currentpg + ", shelved=" + currentpg.isShelved());
		m_targetMode = gotoCtx.getTargetMode();
		m_targetPageClass = gotoCtx.getTargetPageClass();
		m_targetPageParameters = gotoCtx.getTargetPageParameters();
		m_targetConversationClass = gotoCtx.getTargetConversationClass();
		m_targetConversation = gotoCtx.getTargetConversation();
		m_targetURL = gotoCtx.getTargetURL();
		boolean ajax = gotoCtx.isAjax();

		if(m_targetMode == null) {
			return false;
		}

		if(checkNavigation && !currentpg.internalCanLeaveCurrentPageByDomui(gotoCtx)) {
			return false;
		}
		if(getTargetMode() == MoveMode.BACK) {
			// Back requested-> move back, then.
			handleMoveBack(ctx, currentpg, ajax);
			return true;
		}
		if(getTargetMode() == MoveMode.REDIRECT) {
			String tu = m_targetURL;
			if(null == tu)
				throw new IllegalStateException("No URL in redirect?");
			if(tu.startsWith("/")) {
				tu = ctx.getRequestResponse().getHostURL() + tu.substring(1);
			} else if(tu.indexOf(':') == -1) {
				tu = ctx.getRelativePath(tu);                // Make absolute.
			}
			logUser(ctx, currentpg, "GOTO redirect to " + tu);
			generateRedirect(ctx, tu, ajax);
			return true;
		}

		//-- We move somewhere else. Really?
		Class<? extends UrlPage> clz = getTargetPageClass(); // New class set?
		if(clz == null)
			return false;
		// jal 30 augustus 2008 switched off to allow for full re-render of the current page (theme change).
		//		if(clz == pg.getClass())					// Already at that page?
		//			return false;							// Piss off then

		ConversationContext cc = getTargetConversation();
		IPageParameters pp = getTargetPageParameters();
		Constructor<? extends UrlPage> bestpc = null;

		/*
		 *  jal 20131214 Replace handling change. For replace always pop the topmost page first, then enter normal "move" handling.
		 */
		if(getTargetMode() == MoveMode.REPLACE) {
			int cursz = m_shelvedPageStack.size() - 1;        // Last entry on the stack is the one we're replacing
			if(cursz < 0)
				cursz = 0;
			clearShelve(cursz);                                // Drop it
		}

		/*
		 * Look back in the page shelf and check if a compatible page is present there. If so
		 * we move back by destroying the pages "above" the target.
		 */
		//-- Locate the specified page/conversation in the page stack,
		int psix = findInPageStack(cc, clz, pp);
		if(psix != -1) {
			/*
			 * Page found. Is it the current page? If so we just ignore the request.
			 */
			if(psix == m_shelvedPageStack.size() - 1) {
				logUser(ctx, currentpg, "GOTO " + getTargetMode() + " to current page?");
//				return false;
			}

			/*
			 * Entry accepted. Discard all stacked entries *above* the selected thing.
			 */
			clearShelve(psix + 1);
			internalAttachConversations();
			IShelvedEntry xse = m_shelvedPageStack.get(psix);
			if(!(xse instanceof ShelvedDomUIPage))
				throw new IllegalStateException("Shelve entry is not a domui page but " + xse);

			Page currentPage = ((ShelvedDomUIPage) xse).getPage();
			if(currentPage == currentpg) {
				logUser(ctx, currentpg, "GOTO " + getTargetMode() + " to current page - ignored");
				return false;
			}
			logUser(ctx, currentpg, "GOTO " + getTargetMode() + " and unshelve page " + currentPage);

			/*
			 * jal 20100224 The old page is destroyed and we're now running in the "new" page's context! Since
			 * unshelve calls user code - which can access that context using PageContext.getXXX calls- we must
			 * make sure it is correct even though the request was for another page and is almost dying.
			 */
			UIContext.internalSet(currentPage);
			if(gotoCtx.isOnDestroyedPage() && !currentPage.isShelved()) {
				//when we are handling goto on page that was already destroyed, it might be that shelving stack is already taken care of
			} else {
				currentPage.internalUnshelve();
				currentPage.setInjected(false);
			}
			generateRedirect(ctx, currentPage, ajax);
			saveWindowState();
			return true;
		}

		//-- Handle the shelve mode,
		if(getTargetMode() == MoveMode.NEW || mustResetShelve(clz)) {
			clearShelve(0);
		} else if(getTargetMode() == MoveMode.SUB) {
			//-- We're shelving the current page- call all shelve handlers.
			currentpg.internalShelve();
		} else if(getTargetMode() == MoveMode.REPLACE) {
			//-- All has been done already.
		} else
			throw new IllegalStateException("Internal: don't know how to handle shelve mode " + getTargetMode());

		/*
		 * Shite. We need to really move. We need to do context handling here. We
		 * have the following possibilities:
		 * <ul>
		 * 	<li>the old page goes out of scope (it's conversation gets cleared, which also drops the page),</li>
		 *	<li>the new page is connecting to the same conversation as the old page</li>
		 *	<li>the new page has a new conversation; the old conversation is put away (nesting)</li>
		 * </ul>
		 */

		/*
		 * If a new conversation is specified make sure the page class can accept it,
		 * Determine the conversation and the constructor to use for the page.
		 */
		if(cc == null) {
			//-- We need a new conversation of the given type...
			Class<? extends ConversationContext> coclz = getTargetConversationClass();
			if(coclz == null) {
				bestpc = PageMaker.getBestPageConstructor(clz, pp != null); // Get best constructor;
				coclz = PageMaker.getConversationType(bestpc);
			} else {
				//-- Find a constructor for the specified conversation
				bestpc = PageMaker.getPageConstructor(clz, coclz, pp != null);
			}

			//-- Create the conversation to use,
			cc = createConversation(coclz);
			acceptNewConversation(cc);
		} else {
			//-- We JOIN..... Use the conversation specified. The new page class must accept it, of course,
			bestpc = PageMaker.getPageConstructor(clz, cc.getClass(), pp != null);
			//-- Join is acceptable; conversation is ok, and present in 'cc'
		}

		//-- Conversation has been validated now, and it is active. Create and link the new page now.
		if(pp == null)
			pp = new PageParameters();
		Page currentPage = PageMaker.createPageWithContent(bestpc, cc, pp);
		logUser(ctx, currentpg, "GOTO " + getTargetMode() + " to NEW page " + currentPage);
		UIContext.internalSet(currentPage);                    // jal 20100224 Code can run in new page on shelve.
		shelvePage(currentPage);

		//-- Call all of the page's listeners.
		callNewPageCreatedListeners(currentPage);

		//		callNewPageListeners(m_currentPage); 			// jal 20091122 Bug# 605 Move this globally.
		generateRedirect(ctx, currentPage, ajax);
		saveWindowState();
		return true;
	}

	/**
	 * Returns TRUE if the target page is a page which can only be on top of the shelve. For now
	 * it checks if the page == the index page.
	 */
	@SuppressWarnings("squid:S1872")    // We cannot use instanceof because classloaders can differ
	private boolean mustResetShelve(@NonNull final Class<? extends UrlPage> clz) {
		Class<?> ac = m_appSession.getApplication().getRootPage();
		if(ac == null)
			return false;

		return clz.getName().equals(ac.getName());
	}

	void generateRedirect(@NonNull RequestContextImpl ctx, @NonNull Page to, boolean ajax) throws Exception {
		generateRedirect(ctx, getPageUrl(ctx, to), ajax);
	}

	/**
	 * The URL of a page as a redirect to it uses it: the page with its parameters, in its conversation. Parameters too
	 * large for a URL are kept in the conversation, and the URL refers to them.
	 */
	@NonNull
	private String getPageUrl(@NonNull RequestContextImpl ctx, @NonNull Page to) throws Exception {
		StringBuilder sb = new StringBuilder();

		//-- Create the path URL
		String urlContext = m_urlContext == null ? ctx.getUrlContextString() : m_urlContext;
		IPageParameters pp = to.getPageParameters();
		UrlAndParameters urlString = m_appSession.getApplication().getPageUrlMapping().getUrlString(to.getBody().getClass(), to.getPageParameters());
		if(null == urlString) {
			sb.append(urlContext).append(to.getBody().getClass().getName()).append('.').append(ctx.getApplication().getUrlExtension());
			String pagePath = ctx.getRelativePath(sb.toString());            // Convert to app URL
			sb.setLength(0);
			sb.append(pagePath);
		} else {
			sb.append(urlString.getUrl());
			pp = urlString.getPageParameters();
		}
		sb.append('?');
		StringTool.encodeURLEncoded(sb, Constants.PARAM_CONVERSATION_ID);
		sb.append('=');
		sb.append(to.getConversation().getFullId());

		//-- If the parameter string is too big we need to keep them in memory.
		if(pp.getDataLength() > 1024) {
			//-- We need a large referral
			to.getConversation().setAttribute("__ORIPP", pp);

			//-- Create an unique hash for the page parameters
			String hashString = pp.calculateHashString();                // The unique hash of a page with these parameters

			PageParameters rpp = new PageParameters();
			pp = rpp;
			rpp.addParameter(Constants.PARAM_POST_CONVERSATION_KEY, hashString);
		}

		//-- Add any parameters
		if(pp != null) {
			DomUtil.addUrlParameters(sb, pp, false);
		}
		return sb.toString();
	}

	/**
	 * The current page replaced its parameters ({@link Page#replacePageParameters(IPageParameters)}): the browser
	 * shows the URL a redirect to the page would now use, without a new history entry, so that a refresh, a bookmark
	 * or a copied URL finds the page with its new parameters.
	 */
	public void internalPageParametersReplaced(@NonNull Page page) throws Exception {
		RequestContextImpl ctx = (RequestContextImpl) UIContext.getRequestContext();
		String url = ApplicationRequestHandler.getBrowserUrl(ctx, getPageUrl(ctx, page));
		page.getBody().appendJavascript("history.replaceState(history.state, '', " + StringTool.strToJavascriptString(url, false) + ");");
		saveWindowState();
	}

	private void generateRedirect(@NonNull final RequestContextImpl ctx, @NonNull final String url, boolean ajax) throws Exception {
		if(ajax)
			ApplicationRequestHandler.generateAjaxRedirect(ctx, url);
		else
			ApplicationRequestHandler.generateHttpRedirect(ctx, url, "Redirecting");
	}

	/**
	 * Moves one shelve entry back. If there's no shelve entry current moves back to the application's index.
	 */
	private void handleMoveBack(@NonNull final RequestContextImpl ctx, @NonNull Page currentpg, boolean ajax) throws Exception {
		int ix = m_shelvedPageStack.size() - 2;
		if(ix < 0) {
			clearShelve(0);                                    // Discard EVERYTHING

			//-- If we have a root page go there, else
			Class<? extends UrlPage> clz = getApplication().getRootPage();
			logUser(ctx, currentpg, "GOTO root page");
			if(clz != null) {
				internalSetNextPage(MoveMode.NEW, getApplication().getRootPage(), null, null, null);
				handleGoto(ctx, currentpg, ajax);
			} else {
				//-- Last resort: move to root of the webapp by redirecting to some URL
				generateRedirect(ctx, ctx.getRelativePath(""), ajax);
			}
			saveWindowState();
			return;
		}

		//-- Unshelve and destroy the topmost thingy, then move back to the then-topmost.
		clearShelve(ix + 1); // Destroy everything above;
		IShelvedEntry se = m_shelvedPageStack.get(ix);        // Get the thing to move to,
		se.activate(ctx, ajax);                                // Activate this page.
		logUser(ctx, currentpg, "Goto shelved page " + se.getURL());
		saveWindowState();
	}

	private void logUser(@NonNull RequestContextImpl ctx, @NonNull Page page, String string) {
		ConversationContext conversation = page.internalGetConversation();
		String cid = conversation == null ? null : conversation.getFullId();
		ctx.getSession().log(new UserLogItem(cid, page.getBody().getClass().getName(), null, null, string));
	}

	/*--------------------------------------------------------------*/
	/*	CODING:	Page to page navigation stuff.						*/
	/*--------------------------------------------------------------*/

	/**
	 * Clear all goto stuff at request start time.
	 */
	public void clearGoto() {
		m_targetConversationClass = null;
		m_targetPageClass = null;
		m_targetPageParameters = null;
		m_targetConversation = null;
		m_targetMode = null;
	}

	public void internalSetNextPage(@NonNull final MoveMode m, @Nullable final Class<? extends UrlPage> clz, @Nullable final ConversationContext cc,
		@Nullable final Class<? extends ConversationContext> ccclz, @Nullable final IPageParameters pp) {
		m_targetMode = m;
		m_targetPageClass = clz;
		m_targetConversationClass = ccclz;
		m_targetPageParameters = pp;
		m_targetConversation = cc;
	}

	public void internalSetRedirect(@NonNull final String targeturl) {
		m_targetMode = MoveMode.REDIRECT;
		m_targetURL = targeturl;
	}

	@Nullable
	public Class<? extends UrlPage> getTargetPageClass() {
		return m_targetPageClass;
	}

	@Nullable
	public IPageParameters getTargetPageParameters() {
		return m_targetPageParameters;
	}

	@Nullable
	public Class<? extends ConversationContext> getTargetConversationClass() {
		return m_targetConversationClass;
	}

	@Nullable
	public ConversationContext getTargetConversation() {
		return m_targetConversation;
	}

	@Nullable
	public MoveMode getTargetMode() {
		return m_targetMode;
	}

	/*--------------------------------------------------------------*/
	/*	CODING:	Page location and creation.							*/
	/*--------------------------------------------------------------*/

	/**
	 * Discards all shelved stuff up to the specified level (inclusive). Calling this
	 * with ix==0 means the entire page shelve and contexts are discarded.
	 */
	private void clearShelve(final int ix) {
		//		System.out.println("CLEARING SHELVE to "+ix);
		if(ix == 0) {
			m_shelvedPageStack.clear();                    // Quickly destroy everything.
			destroyConversations(false);
			return;
		} else if(ix < 0)
			throw new IllegalStateException("?? index is invalid: " + ix);

		/*
		 * Discard top-level entries until we reach the specified level.
		 */
		while(m_shelvedPageStack.size() > ix) {
			IShelvedEntry se = m_shelvedPageStack.remove(m_shelvedPageStack.size() - 1);
			se.discard();
			//			System.out.println("Trying to discard " + se.getPage() + " in conversation " + se.getPage().getConversation());
		}
	}

	/**
	 * Discards this page from the page shelf. It discards it's conversation(s) if that is no
	 * longer present on the shelf.
	 */
	void discardPage(@NonNull final Page pg) {
		boolean destroyc = true;
		ConversationContext conversation = pg.internalGetConversation();
		for(int i = m_shelvedPageStack.size(); --i >= 0; ) {
			IShelvedEntry se = m_shelvedPageStack.get(i);
			if(se instanceof ShelvedDomUIPage sdp && sdp.getPage().internalGetConversation() == conversation) {
				destroyc = false;
				break;
			}
		}

		if(destroyc) {
			if(null != conversation)
				destroyConversation(conversation); // Forcefully destroy this conversation,
		} else {
			//-- Remove this page from the conversation.
			pg.getConversation().destroyPage(pg);
		}
	}

	/**
	 * Get a valid Page, either from the shelve stack or some other location. If this is for a full page request
	 * the 'papa' parameters are from the request and must be non-null. For an AJAX request the page parameters,
	 * since they are <b>not repeated</b> in an AJAX request, is null.
	 * Also, it can happen that we are handling here AJAX for expired page - in that case we return null as result.
	 */
	@Nullable
	public Page tryToMakeOrGetPage(@NonNull final IRequestContext rctx, String conversationId, @NonNull final Class<? extends UrlPage> clz,
		@Nullable final PageParameters papa, @Nullable final String action)
		throws Exception {
		//-- 1. If a conversation ID is present try to get the page from there,
		//ConversationContext cc = null;
		//String cid = rctx.getParameter(Constants.PARAM_CONVERSATION_ID);
		//if(cid != null) {
		//	CidPair cida = CidPair.decode(cid);
		//	cid = cida.getConversationId();
		//}
		ConversationContext cc = findConversation(conversationId);

		//-- Locate the specified page/conversation in the page stack,
		if(cc != null) {
			int psix = findInPageStack(cc, clz, papa);
			if(psix != -1) {
				//-- Entry accepted. Discard all stacked entries *above* the selected thing.
				clearShelve(psix + 1);
				internalAttachConversations();

				//-- We know this is a DomUI page, no?
				ShelvedDomUIPage sdp = (ShelvedDomUIPage) m_shelvedPageStack.get(psix);
				Page pg = sdp.getPage();
				if(pg.isShelved())
					pg.internalUnshelve();
				saveWindowState();
				return pg;
			}
		}

		/*
		 * None of the shelved thingies accept the current page -> check if this is expired AJAX request.
		 */
		if(action != null && papa == null) {
			return null;
		}

		/*
		 * None of the shelved thingies accept the current page -> discard shelve, then create a new history.
		 */
		clearShelve(0); // ORDERED 1; Discard all shelved entries

		/*
		 * We need to create a new page, always. Find the best constructor and it's conversation.
		 */
		Constructor<? extends UrlPage> bestpc = PageMaker.getBestPageConstructor(clz, true);
		Class<? extends ConversationContext> ccclz = PageMaker.getConversationType(bestpc); // Get the conversation class to use,

		//-- Create the conversation context
		ConversationContext coco = createConversation(ccclz);

		/*
		 * jal 20120522 We use the cid from the URL, because that is the full CID that the browser knows about. If a new CID was
		 * needed, then the URL generated by the server will have the new CID.
		 */
		//-- Since this is a new page we clear ALL existing conversations
		registerConversation(coco, conversationId);                // ORDERED 2
		ConversationContext.LOG.debug("Created conversation=" + coco + " for new page=" + clz);
		internalAttachConversations();                                // ORDERED 3

		//-- Create the page && add to shelve,
		if(null == papa) {
			IllegalStateException ex = new IllegalStateException("Internal: trying to create a page for an AJAX request??");
			//LOG.error("Internal: trying to create a page for an AJAX request??", ex); --useful for developer controlled debugging
			throw ex;
		}
		Page newpg = PageMaker.createPageWithContent(bestpc, coco, papa);
		shelvePage(newpg); // Append the current page to the shelve,

		//-- Call all of the page's listeners.
		callNewPageCreatedListeners(newpg);
		saveWindowState();
		return newpg;
	}

	/**
	 * Call all "new page" listeners when a page is unbuilt or new at this time.
	 */
	private void callNewPageCreatedListeners(@NonNull Page pg) throws Exception {
		getApplication().callNewPageCreatedListeners(pg);
	}

	/**
	 * Check to see if we can use a page stack entry.
	 */
	@SuppressWarnings("squid:S1872")    // We cannot use instanceof because classloaders can differ
	private int findInPageStack(@Nullable final ConversationContext cc, @NonNull final Class<? extends UrlPage> clz, @Nullable final IPageParameters papa) throws Exception {
		//		if(cc == null) FIXME jal 20090824 Revisit: this is questionable; why can it be null? Has code path from UIGoto-> handleGoto.
		//			throw new IllegalStateException("The conversation cannot be empty here.");
		for(int ix = m_shelvedPageStack.size(); --ix >= 0; ) {
			IShelvedEntry se = m_shelvedPageStack.get(ix);
			if(se instanceof ShelvedDomUIPage sdp) {

				if(!sdp.getPage().getBody().getClass().getName().equals(clz.getName()))    // Of the appropriate type?
					continue;                                    // No -> not acceptable
				if(cc != null && cc != sdp.getPage().getConversation())                // Is in the conversation supplied?
					continue;                                    // No -> not acceptable

				//-- Page AND context are acceptable; check parameters;
				if(papa == null)                                // AJAX request -> page acceptable
					return ix;
				if(papa.equals(sdp.getPage().getPageParameters()))    // New page request -> acceptable if same parameters.
					return ix;
			}
		}
		return -1;                                                // Nothing acceptable
	}

	@SuppressWarnings("squid:S1872")    // We cannot use instanceof because classloaders can differ
	public boolean isPageOnStack(@NonNull final Class<? extends UrlPage> clz, @NonNull final IPageParameters papa) throws Exception {
		for(int ix = m_shelvedPageStack.size(); --ix >= 0; ) {
			IShelvedEntry se = m_shelvedPageStack.get(ix);
			if(se instanceof ShelvedDomUIPage sdp) {
				if(!sdp.getPage().getBody().getClass().getName().equals(clz.getName())) // Of the appropriate type?
					continue;                                    // No -> not acceptable

				//-- Page AND context are acceptable; check parameters;
				if(sdp.getPage().getPageParameters().equals(papa)) // Got a page; must make sure the parameters, if present, are equal.
					return true;
			}
		}
		return false;
	}

	@NonNull
	@Override
	public String toString() {
		return "Window[" + m_id + ":" + m_windowID + "]";
	}

	public long getLastUsed() {
		return m_lastUsed;
	}

	void internalTouched() {
		m_lastUsed = System.currentTimeMillis();
	}

	int getObituaryTimer() {
		return m_obituaryTimer;
	}

	void setObituaryTimer(final int obituaryTimer) {
		m_obituaryTimer = obituaryTimer;
	}

	public void internalSetLastPage(@NonNull final Page page) {
		synchronized(m_appSession) {
			m_lastRequestedPageTag = page.getPageTag();
		}
	}

	int internalGetLastPageTag() {
		synchronized(m_appSession) {
			return m_lastRequestedPageTag;
		}
	}

	/*--------------------------------------------------------------*/
	/*	CODING:	Contained objects map (EXPERIMENTAL)				*/
	/*--------------------------------------------------------------*/

	/**
	 * Set a window attribute.
	 */
	public void setAttribute(@NonNull final String name, @Nullable final Object val) {
		if(m_map.isEmpty())
			m_map = new HashMap<>();
		if(val == null)
			m_map.remove(name);
		else {
			m_map.put(name, val);
		}
	}

	/**
	 * Get a window attribute.
	 */
	@Nullable
	public Object getAttribute(@NonNull final String name) {
		return m_map.get(name);
	}

	/*--------------------------------------------------------------*/
	/*	CODING:	Modifying  the shelve stack.						*/
	/*--------------------------------------------------------------*/

	/**
	 * Add or insert a page to the shelve stack. Used to shelve non DomUI stack entries.
	 */
	public void addShelveEntry(int depth, @NonNull IShelvedEntry entry) {
		if(depth > 0)
			throw new IllegalArgumentException("Depth must be <= 0");
		int ix = m_shelvedPageStack.size() + depth;            // Depth moves index backwards because it is -ve
		if(ix < 0)
			throw new IllegalArgumentException("Depth of " + depth + " invalid: max is " + -m_shelvedPageStack.size());
		m_shelvedPageStack.add(ix, entry);
	}

	/**
	 * This inserts a (possibly new) entry in the page stack. If the same page is already there
	 * nothing happens and this returns false (stack not modified).
	 */
	public boolean insertShelveEntry(int depth, @NonNull Class<? extends UrlPage> clz, @NonNull IPageParameters parameters) throws Exception {
		boolean res = null != insertShelveEntryMain(depth, clz, parameters);
		saveWindowState();
		return res;
	}

	/**
	 * This inserts a (possibly new) entry in the page stack. If the same page is already there
	 * nothing happens and this returns false (stack not modified).
	 */
	@Nullable
	private Page insertShelveEntryMain(int depth, @NonNull Class<? extends UrlPage> clz, @NonNull IPageParameters parameters) throws Exception {
		if(isPageOnStack(clz, parameters))
			return null;

		//-- We need to create a page.
		Constructor<? extends UrlPage> bestpc = PageMaker.getBestPageConstructor(clz, true);
		Class<? extends ConversationContext> ccclz = PageMaker.getConversationType(bestpc);    // Get the conversation class to use,
		ConversationContext coco = createConversation(ccclz);
		boolean ok = false;
		Page prevpage = UIContext.internalGetPage();
		try {
			registerConversation(coco, null);                        // ORDERED 2
			ConversationContext.LOG.debug("Created conversation=" + coco + " for new page=" + clz);
			internalAttachConversations();                            // ORDERED 3
			if(coco.getState() == ConversationState.DETACHED)        // Be very sure we're attached.
				coco.internalAttach();

			//-- Create the page && add to shelve,
			Page newpg = PageMaker.createPageWithContent(bestpc, coco, parameters);

			if(depth > 0)
				throw new IllegalArgumentException("Depth must be <= 0");
			int ix = m_shelvedPageStack.size() + depth;            // Depth moves index backwards because it is -ve
			if(ix < 0)
				throw new IllegalArgumentException("Depth of " + depth + " invalid: max is " + -m_shelvedPageStack.size());
			m_shelvedPageStack.add(ix, new ShelvedDomUIPage(this, newpg));

			getApplication().getInjector().injectPageValues(newpg.getBody(), parameters);
			newpg.setInjected(true);
			UIContext.internalSet(newpg);
			newpg.internalFullBuild();                                // 20130411 jal Page must be built before stacking it.

			//-- Call the "new page" listeners (20180419 lack of this caused page bars to disappear at reload time)
			for(INewPageInstantiated npi : m_appSession.getApplication().getNewPageInstantiatedListeners())
				npi.newPageBuilt(newpg.getBody());

			//-- Call all of the page's listeners.
			callNewPageCreatedListeners(newpg);
			newpg.internalShelve();
			ok = true;
			return newpg;
		} finally {
			UIContext.internalSet(prevpage);
			try {
				if(!ok) {
					destroyConversation(coco);

				}
			} catch(Exception x) {
				LOG.error("shelve end failed: " + x, x);
			}
		}
	}


	/*--------------------------------------------------------------*/
	/*	CODING:	Developer mode save/restore state during reloads.	*/
	/*--------------------------------------------------------------*/

	/**
	 * Get all the pages from the shelf stack, and return them as a string based structure for later reload.
	 */
	@NonNull
	List<SavedPage> getSavedPageList() {
		List<SavedPage> res = new ArrayList<>(m_shelvedPageStack.size());
		for(IShelvedEntry se : m_shelvedPageStack) {
			if(se instanceof ShelvedDomUIPage dp) {
				res.add(new SavedPage(dp.getPage().getBody().getClass().getName(), dp.getPage().getPageParameters()));
			}
		}
		return res;
	}

	/**
	 * This will try to resurrect a set of windows from a previously stored stack.
	 */
	@Nullable
	public String internalAttemptReload(@NonNull HttpSession hs, @NonNull Class<? extends UrlPage> clz2, @NonNull PageParameters pageParameters, @NonNull String oldWindowId) {
		SavedWindow sw = (SavedWindow) hs.getAttribute(oldWindowId);
		List<SavedPage> list;
		if(null != sw) {
			hs.removeAttribute(oldWindowId);                                // Remove this after restore
			list = sw.getPageList();
			LOG.info("arh: reload " + oldWindowId + " using session state " + sw);
		} else {
			//-- Can we get it from the state file?
			if(!m_developerMode)
				return null;
			File f = getStateFile(oldWindowId);
			if(!f.exists())
				return null;
			try {
				list = (List<SavedPage>) FileTool.loadSerialized(f);
				if(null == list)
					return null;
			} catch(Exception x) {
				return null;
			} finally {
				FileTool.closeAll(f);                                        // Always remove the file
			}
			LOG.info("arh: reload " + oldWindowId + " using file " + f + ", " + list);
		}

		String conversationId = null;
		try {
			internalAttachConversations();
			for(SavedPage sp : list) {
				try {
					//-- 1. Load the class by name.
					Class<? extends UrlPage> clz = m_appSession.getApplication().loadPageClass(sp.getClassName());

					//-- 2. Insert @ location [0]
					Page pg = insertShelveEntryMain(0, clz, sp.getParameters());
					if(null != pg && clz2.getName().equals(sp.getClassName()) && sp.getParameters().equals(pageParameters)) {
						ConversationContext cc = pg.internalGetConversation();
						if(null != cc)
							conversationId = cc.getId();
					}
				} catch(NotLoggedInException x) {
					LOG.info("domui: developer page reload failed because a login is needed");
				} catch(Exception x) {
					LOG.error("domui: developer page reload failed: " + x, x);
					LOG.info("Cannot reload " + sp.getClassName() + ": " + x);
				}
			}
			saveWindowState();                                // Save new window's state
			return conversationId;
		} catch(Exception x) {
			LOG.warn("domui: developer reload failed: " + x, x);
			return null;
		} finally {
			internalDetachConversations();
		}
	}

	/**
	 * Get the name for the window state file of a given session ID.
	 */
	@NonNull
	static private File getStateFile(@NonNull String sessionID) {
		File tmpdir = FileTool.getTmpDir();
		return new File(tmpdir, "domui-session-" + sessionID);
	}

	/**
	 * Saves the current shelve to a tempfile if we're running in development mode, so that the
	 * window state can be restored after server start/stop.
	 */
	private void saveWindowState() {
		if(!m_developerMode)
			return;
		try {
			FileTool.saveSerialized(getStateFile(getWindowID()), (Serializable) getSavedPageList());
		} catch(Exception x) {
			LOG.error("Failed to save developer mode window state: " + x, x);
		}
	}

	private void destroyDevelopmentStateFile() {
		if(!m_developerMode)
			return;
		File sf = getStateFile(getWindowID());
		if(sf.exists()) {
			FileTool.delete(sf);
		}
	}
}
