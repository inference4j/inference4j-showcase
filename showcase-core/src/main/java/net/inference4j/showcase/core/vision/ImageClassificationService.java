package net.inference4j.showcase.core.vision;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import javax.imageio.ImageIO;

import io.github.inference4j.model.ModelSource;
import io.github.inference4j.vision.Classification;
import io.github.inference4j.vision.EfficientNetClassifier;
import io.github.inference4j.vision.ImageClassifier;
import io.github.inference4j.vision.ResNetClassifier;
import net.inference4j.showcase.core.InferenceTimer;
import net.inference4j.showcase.core.LoadedModelCache;
import net.inference4j.showcase.core.ShowcaseErrors.BadRequestException;

public class ImageClassificationService {

	private static final Map<String, Function<ModelSource, ImageClassifier>> FACTORIES = Map.of(
			"resnet", src -> ResNetClassifier.builder().modelSource(src).build(),
			"efficientnet", src -> EfficientNetClassifier.builder().modelSource(src).build());

	private final LoadedModelCache cache;
	private final InferenceTimer timer;

	public ImageClassificationService(LoadedModelCache cache, InferenceTimer timer) {
		this.cache = cache;
		this.timer = timer;
	}

	public List<Classification> classify(InputStream imageStream, String model) throws IOException {
		String resolvedModel = model == null || model.isBlank() ? "resnet" : model;
		var factory = FACTORIES.get(resolvedModel);
		if (factory == null) {
			throw new BadRequestException("Unknown model: " + resolvedModel);
		}
		BufferedImage image = ImageIO.read(imageStream);
		if (image == null) {
			throw new BadRequestException("Unsupported image format");
		}
		ImageClassifier classifier = cache.get(resolvedModel, () -> factory.apply(cache.modelSource()));
		return timer.time("image-classification", resolvedModel, () -> classifier.classify(image, 5));
	}

}
