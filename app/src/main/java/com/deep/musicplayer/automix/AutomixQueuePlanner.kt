package com.deep.musicplayer.automix

import com.deep.musicplayer.Track

object AutomixQueuePlanner {

    data class SelectedCandidate(
        val track: Track,
        val originalIndex: Int,
        val score: AutomixMatchScore
    )

    /**
     * Finds the best matching candidate track from [upcomingCandidates] for the given [currentTrack].
     * Includes a slight position preference so candidates closer to the top of the queue are chosen if scores are very close.
     */
    fun selectBestNextTrack(
        currentTrack: Track,
        upcomingCandidates: List<Track>
    ): SelectedCandidate? {
        if (upcomingCandidates.isEmpty()) return null
        if (upcomingCandidates.size == 1) {
            val candidate = upcomingCandidates.first()
            val currentAnalysis = AutomixEngine.getOrEstimateAnalysis(currentTrack)
            val candidateAnalysis = AutomixEngine.getOrEstimateAnalysis(candidate)
            val score = AutomixCompatibilityAnalyzer.scoreTransition(currentAnalysis, candidateAnalysis)
            return SelectedCandidate(candidate, 0, score)
        }

        val currentAnalysis = AutomixEngine.getOrEstimateAnalysis(currentTrack)
        var bestCandidate: SelectedCandidate? = null
        var maxEffectiveScore = -1.0

        for ((index, candidate) in upcomingCandidates.withIndex()) {
            val candidateAnalysis = AutomixEngine.getOrEstimateAnalysis(candidate)
            val matchScore = AutomixCompatibilityAnalyzer.scoreTransition(currentAnalysis, candidateAnalysis)

            // Apply slight index decay penalty (0.5% per position) so nearby queue items win ties
            val indexPenalty = index * 0.005
            val effectiveScore = (matchScore.totalScore - indexPenalty).coerceAtLeast(0.0)

            if (effectiveScore > maxEffectiveScore) {
                maxEffectiveScore = effectiveScore
                bestCandidate = SelectedCandidate(
                    track = candidate,
                    originalIndex = index,
                    score = matchScore
                )
            }
        }

        return bestCandidate
    }

    /**
     * Sorts [upcomingCandidates] into an optimal DJ Automix playlist sequence starting from [currentTrack].
     * Uses a greedy nearest-neighbor DJ path algorithm based on BPM & Harmonic Key compatibility.
     */
    fun sortUpcomingQueueForAutomix(
        currentTrack: Track,
        upcomingCandidates: List<Track>
    ): List<Track> {
        if (upcomingCandidates.size <= 1) return upcomingCandidates

        val remaining = upcomingCandidates.toMutableList()
        val sortedSequence = ArrayList<Track>(upcomingCandidates.size)
        var referenceTrack = currentTrack

        while (remaining.isNotEmpty()) {
            val bestNext = selectBestNextTrack(referenceTrack, remaining)
            if (bestNext == null) {
                sortedSequence.addAll(remaining)
                break
            }

            sortedSequence.add(bestNext.track)
            remaining.remove(bestNext.track)
            referenceTrack = bestNext.track
        }

        return sortedSequence
    }
}
