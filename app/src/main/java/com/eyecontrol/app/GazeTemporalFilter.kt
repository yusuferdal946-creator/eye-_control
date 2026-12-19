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
        val sample = Sample(x, y, confidence.coerceIn(0f, 1f))
        val previous = samples.lastOrNull()
        samples.addLast(sample)
        while (samples.size > windowSize) samples.removeFirst()

        // Do not make a deliberate, high-confidence saccade wait for the
        // rolling median to catch up. The downstream One Euro filter still
        // limits the cursor jump, while low-confidence spikes remain rejected
        // by the robust median path.
        if (previous != null && sample.confidence >= 0.58f) {
            val movement = kotlin.math.sqrt(
                (sample.x - previous.x) * (sample.x - previous.x) +
                    (sample.y - previous.y) * (sample.y - previous.y)
            )
            if (movement >= 0.14f) {
                return FilteredGaze(sample.x, sample.y, sample.confidence * 0.88f)
            }
        }

        val middle = samples.size / 2
        return FilteredGaze(
            samples.map { it.x }.sorted()[middle],
            samples.map { it.y }.sorted()[middle],
            samples.map { it.confidence }.sorted()[middle]
        )
    }

    @Synchronized
    fun clear() = samples.clear()
}
