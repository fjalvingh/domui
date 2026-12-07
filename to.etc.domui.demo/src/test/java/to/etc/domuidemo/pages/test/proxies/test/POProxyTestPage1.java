package to.etc.domuidemo.pages.test.proxies.test;

import to.etc.domui.playwright.core.PlaywrightConnector;
import to.etc.domui.playwright.poproxies.CpNodeAsText;

public class POProxyTestPage1 extends POProxyTestPage1Base {
    private CpNodeAsText m_defaultButtonValue;
    private CpNodeAsText m_smallImgButtonValue;

    public POProxyTestPage1(PlaywrightConnector connector) {
        super(connector);
        m_defaultButtonValue = new CpNodeAsText(connector, () -> PlaywrightConnector.getTestIDSelector("defbtn_v"));
        m_smallImgButtonValue = new CpNodeAsText(connector, () -> PlaywrightConnector.getTestIDSelector("sib_v"));
    }

    public CpNodeAsText getDefaultButtonValue() {
        return m_defaultButtonValue;
    }

    public CpNodeAsText getSmallImgButtonValue() {
        return m_smallImgButtonValue;
    }
}

