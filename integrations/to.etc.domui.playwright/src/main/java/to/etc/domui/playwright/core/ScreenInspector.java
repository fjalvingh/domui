package to.etc.domui.playwright.core;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.options.BoundingBox;
import org.eclipse.jdt.annotation.NonNullByDefault;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

/**
 * A picture of the browser's viewport, taken once, from which the pictures of elements can
 * be cut. Positions are those of the moment the inspector was asked for.
 *
 * @author <a href="mailto:jal@etc.to">Frits Jalvingh</a>
 * Created on 25-8-17.
 */
@NonNullByDefault
final public class ScreenInspector {
	private final BufferedImage m_image;

	public ScreenInspector(BufferedImage image) {
		m_image = image;
	}

	/**
	 * Returns the part of the screen picture that the element covers. An element that is
	 * partly off-screen is truncated; one that is wholly off-screen is an error.
	 */
	public BufferedImage elementScreenshot(Locator element) {
		BoundingBox box = element.boundingBox();
		if(null == box)
			throw new IllegalStateException("CANNOT TAKE SCREENSHOT: " + element + " is not visible");
		int sx = (int) Math.round(box.x);
		int sy = (int) Math.round(box.y);
		int ex = Math.min((int) Math.round(box.x + box.width), m_image.getWidth());
		int ey = Math.min((int) Math.round(box.y + box.height), m_image.getHeight());
		if(sx < 0 || sy < 0 || sx >= ex || sy >= ey)
			throw new IllegalStateException("CANNOT TAKE SCREENSHOT: " + element + " at (" + box.x + "," + box.y + ") size " + box.width + "x" + box.height
				+ " is not within the screen boundaries (" + m_image.getWidth() + "x" + m_image.getHeight() + ")");
		if(ex - sx < box.width || ey - sy < box.height)
			System.err.println("WARNING: snapshot of " + element + " has been truncated because part of it is off-screen");
		return m_image.getSubimage(sx, sy, ex - sx, ey - sy);
	}

	public BufferedImage getScreenImage() {
		return m_image;
	}

	/**
	 * Get a color histogram for the most used colors.
	 * @param bi
	 * @param max
	 * @return
	 */
	static public int[][] getMostUsedColors(BufferedImage bi, int max) {
		final int bitshft = 3;
		final int bitrest = 8 - bitshft;
		final int bitmask = (1 << bitshft) - 1;
		final int restmask = (1 << bitrest) - 1;

		int percolor = 1 << bitrest;
		int buckets = percolor * percolor * percolor;
		int[] histogram = new int[buckets];

		int width = bi.getWidth();
		int height = bi.getHeight();
		for(int y = height; --y >= 0;) {
			for(int x = width; --x >= 0;) {
				int pixel = bi.getRGB(x, y);
				int b = pixel & 0xff;
				pixel = pixel >> 8;
				int g = pixel & 0xff;
				pixel = pixel >> 8;
				int r = pixel & 0xff;

				int index = ((r & ~bitmask) << (2*bitrest - bitshft))
					| ((g & ~bitmask) << (bitrest - bitshft))
					| ((b & ~bitmask) >> bitshft)
					;
				histogram[index]++;
			}
		}

		//for(int i = 0; i < histogram.length; i++) {
		//	if(histogram[i] > 0) {
		//		System.out.println("$$ " + Integer.toString(i, 16) + "   " + histogram[i]);
		//	}
		//}

		//-- Now get the largest #of colors.
		int[] indexArray = new int[max];
		for(int i = 0; i < buckets; i++) {
			insertBucket(histogram, i, indexArray);
		}

		int[][] result = new int[max][2];
		for(int i = 0; i < indexArray.length; i++) {
			int color = indexArray[i];
			int b = (color & restmask) << bitshft;
			color = color >> bitrest;
			int g = (color & restmask) << bitshft;
			int r = (color >> bitrest) << bitshft;

			result[i][0] = (r << 16) | (g << 8) | b;
			result[i][1] = histogram[indexArray[i]];
		}
		return result;
	}

	private static void insertBucket(int[] histogram, int bucketIndex, int[] indexArray) {
		int cur = histogram[bucketIndex];
		for(int i = 0; i < indexArray.length; i++) {
			if(cur > histogram[indexArray[i]]) {
				System.arraycopy(indexArray, i, indexArray, i+1, indexArray.length - i - 1);
				indexArray[i] = bucketIndex;
				return;
			}
		}
	}
}
