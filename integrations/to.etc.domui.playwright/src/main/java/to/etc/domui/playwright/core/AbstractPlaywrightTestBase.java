package to.etc.domui.playwright.core;

import org.eclipse.jdt.annotation.NonNull;
import org.junit.Rule;
import org.junit.rules.TestName;
import to.etc.domui.playwright.poproxies.AbstractCpComponent;
import to.etc.domui.playwright.poproxies.ICpWithElement;
import to.etc.function.IExecute;
import to.etc.util.FileTool;
import to.etc.util.StringTool;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.time.Duration;

/**
 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
 * Created on 14-12-2022.
 */
@SuppressWarnings({"squid:S5443", "squid:S1172"})
abstract public class AbstractPlaywrightTestBase {
	@Rule
	public TestName m_testName = new TestName();

	@Rule
	public JUnitTestCompletedRule m_failRule = new JUnitTestCompletedRule(this);

	abstract PlaywrightConnector wd();

	protected PlaywrightCommandBuilder c() {
		return wd().cmd();
	}

	@NonNull
	public static String prefix(int len) {
		return StringTool.getRandomStringWithPrefix(len, "wd_");
	}

	/**
	 * This gets called, much like an @After method, when a test fails. But
	 * this gets called AFTER @After, and is mainly used to allow calling
	 * a screenshot method on a not-yet-closed browser.
	 */
	public void internalClosePerTestResources() {
	}

	@NonNull
	private File getSnapshotName(String baseName) {
		String reportName = getClass().getSimpleName() + "_" + m_testName.getMethodName() + "-" + baseName + ".png";
		return new File(findTestReportDir(), reportName);
	}

	public void saveImage(BufferedImage bi, String baseName, String description) throws IOException {
		ByteArrayOutputStream bos = new ByteArrayOutputStream();
		ImageIO.write(bi, "png", bos);
		byte[] bytes = bos.toByteArray();
		allureAttachment(bytes, description);
		try(FileOutputStream fos = new FileOutputStream(getSnapshotName(baseName))) {
			fos.write(bytes);
		}
	}

	/**
	 * Creates a snapshot of the current screen inside the test report directory.
	 */
	public void snapshot(String description) throws IOException {
		String reportName = getClass().getSimpleName() + "_" + m_testName.getMethodName() + ".png";
		File out = new File(findTestReportDir(), reportName);
		wd().screenshot(out);
		System.out.println("snapshot taken as " + out.getAbsolutePath());
		allureAttachment(FileTool.readFileAsByteArray(out), description);
	}

	/**
	 * Saves the Playwright trace of this test inside the test report directory, if one is being
	 * recorded (test property playwright.trace).
	 */
	public void saveTrace() {
		String reportName = getClass().getSimpleName() + "_" + m_testName.getMethodName() + "-trace.zip";
		File out = new File(findTestReportDir(), reportName);
		if(wd().saveTrace(out.toPath()))
			System.out.println("trace saved as " + out.getAbsolutePath());
	}

	public File findTestReportDir() {
		File f = new File("target/failsafe-reports");
		if(f.exists() && f.isDirectory())
			return f;

		f = new File("target/surefire-reports");
		if(f.exists() && f.isDirectory())
			return f;

		f = new File("/tmp/testoutput");
		f.mkdirs();
		return f;
	}

	//@Attachment(value = "{method} {1}", type = "image/png")
	public byte[] allureAttachment(byte[] image, String description) {
		return image;
	}

	//@Attachment(value = "{1}", type="text/plain")
	public String allureText(String data, String description) {
		return data;
	}

	/**
	 * Executes some actions, and then waits until the specified element is
	 * updated as result of those actions.
	 */
	public void waitForRefreshOf(AbstractCpComponent component, Duration duration, IExecute action) throws Exception {
		wd().waitForRefreshOf(component, duration, action);
	}

	/**
	 * Executes some actions, and then waits until the specified element is
	 * updated as result of those actions.
	 */
	public void waitForRefreshOf(ICpWithElement component, Duration duration, IExecute action) throws Exception {
		wd().waitForRefreshOf(component, duration, action);
	}
}
