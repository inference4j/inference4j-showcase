package net.inference4j.showcase.core.vision;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Map;

import javax.imageio.ImageIO;

import io.github.inference4j.vision.Colormap;
import io.github.inference4j.vision.DepthAnythingEstimator;
import io.github.inference4j.vision.DepthEstimator;
import io.github.inference4j.vision.DepthMap;
import net.inference4j.showcase.core.BinaryPayload;
import net.inference4j.showcase.core.InferenceTimer;
import net.inference4j.showcase.core.LoadedModelCache;
import net.inference4j.showcase.core.ShowcaseErrors.BadRequestException;

public class DepthEstimationService {

	private final LoadedModelCache cache;
	private final InferenceTimer timer;

	public DepthEstimationService(LoadedModelCache cache, InferenceTimer timer) {
		this.cache = cache;
		this.timer = timer;
	}

	public BinaryPayload estimate(InputStream imageStream, String colormapName) throws IOException {
		BufferedImage image = ImageIO.read(imageStream);
		if (image == null) {
			throw new BadRequestException("Unsupported image format");
		}
		Colormap colormap = parseColormap(colormapName == null || colormapName.isBlank() ? "TURBO" : colormapName);

		DepthEstimator estimator = cache.get("depth-anything",
				() -> DepthAnythingEstimator.builder().modelSource(cache.modelSource()).build());
		DepthMap depth = timer.time("depth-estimation", "depth-anything", () -> estimator.estimate(image));

		BufferedImage rendered = depth.toImage(colormap);
		var out = new ByteArrayOutputStream();
		ImageIO.write(rendered, "png", out);
		return new BinaryPayload(out.toByteArray(), "image/png", Map.of(
				"X-Depth-Min", Float.toString(depth.min()),
				"X-Depth-Max", Float.toString(depth.max())));
	}

	private static Colormap parseColormap(String name) {
		try {
			return Colormap.valueOf(name.toUpperCase(Locale.ROOT));
		}
		catch (IllegalArgumentException e) {
			throw new BadRequestException("Unknown colormap: " + name + ". Expected one of GRAYSCALE, VIRIDIS, TURBO.",
					e);
		}
	}

}
