package dev.mutwakil.androidide.computervision.domain.converter

import dev.mutwakil.androidide.computervision.domain.DetectionScaler
import dev.mutwakil.androidide.computervision.domain.WidgetAnnotationMatcher
import dev.mutwakil.androidide.computervision.domain.WidgetTagParser
import dev.mutwakil.androidide.computervision.domain.model.DetectionLabels
import dev.mutwakil.androidide.computervision.domain.model.DetectionResult
import dev.mutwakil.androidide.computervision.domain.model.ScaledBox
import dev.mutwakil.androidide.computervision.domain.model.SketchRegion

class CanvasTagExtractor(
    private val annotationMatcher: WidgetAnnotationMatcher
) {

    fun extract(
        detections: List<DetectionResult>,
        sourceWidth: Int,
        sourceHeight: Int,
        targetWidth: Int,
        targetHeight: Int
    ): List<ScaledBox> {
        return detections
            .filter { it.isCanvasTag() }
            .map { detection ->
                DetectionScaler.scale(
                    detection,
                    sourceWidth,
                    sourceHeight,
                    targetWidth,
                    targetHeight
                )
            }
    }

    private fun DetectionResult.isCanvasTag(): Boolean {
        val isCanvasRegion = region == null || region == SketchRegion.CANVAS
        if (!isCanvasRegion) return false

        val isYoloWidgetTag = label == DetectionLabels.WIDGET_TAG && WidgetTagParser.extractTag(text) != null
        val isOcrTag = !isYolo && annotationMatcher.isTag(text)

        return isYoloWidgetTag || isOcrTag
    }
}
