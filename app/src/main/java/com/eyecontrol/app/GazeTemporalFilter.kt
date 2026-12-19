package com.eyecontrol.app

/** Rolling median filter for noisy camera gaze estimates. */
data class FilteredGaze(val x: Float, val y: Float, val confidence: Float)

class GazeTemporalFilter(private val windowSize: Int = 5) {
    private data class Sample(val x: Float, val y: Float, val confidence: Float)
    private val samples = ArrayDeque<Sample>()

    init {
        require(windowSize >= 3 && windowSize % 2 == 1) {
            "windowSize must be an odd number >= 3"
        }
    }

    @Synchronized
    fun filter(x: Float, y: Float, confidence: Float): FilteredGaze? {
        if (!x.isFinite() || !y.isFinite() || !confidence.isFinite() ||
            x !in 0f..1f || y !in 0f..1f || confidence < 0.16f) return null
        samples.addLast(Sample(x, y, confidence.coerceIn(0f, 1f)))
        while (samples.size > windowSize) samples.removeFirst()
        fun median(values: List<Float>): Float {
            val sorted = values.sorted()
            val middle = sorted.size / 2
            return if (sorted.size % 2 == 0) {
                (sorted[middle - 1] + sorted[middle]) * 0.5f
            } else sorted[middle]
        }
        return FilteredGaze(
            median(samples.map { it.x }),
            median(samples.map { it.y }),
            median(samples.map { it.confidence })
        )
    }

    @Synchronized
    fun clear() = samples.clear()
}
