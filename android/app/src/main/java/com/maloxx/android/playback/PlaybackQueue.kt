package com.maloxx.android.playback

import com.maloxx.android.data.model.Song

enum class RepeatMode {
    OFF, ALL, ONE;

    val next: RepeatMode
        get() = when (this) {
            OFF -> ALL
            ALL -> ONE
            ONE -> OFF
        }

    val title: String
        get() = when (this) {
            OFF -> "循环关闭"
            ALL -> "列表循环"
            ONE -> "单曲循环"
        }
}

/**
 * Queue state machine with optional shuffle. Ported from
 * MeloX/Core/Playback/PlaybackQueue.swift.
 */
class PlaybackQueue {
    var songs: List<Song> = emptyList()
        private set
    var currentIndex: Int = 0
        private set
    var isShuffled: Boolean = false
        private set

    private var shuffledOrder: List<Int> = emptyList()
    private var shuffledPosition: Int = 0

    val currentSong: Song?
        get() = songs.getOrNull(currentIndex)

    val persistedShuffleOrder: List<Int> get() = shuffledOrder

    fun restore(songs: List<Song>, currentIndex: Int, isShuffled: Boolean, shuffledOrder: List<Int>) {
        this.songs = songs
        this.currentIndex = if (songs.isEmpty()) 0 else currentIndex.coerceIn(0, songs.size - 1)
        this.isShuffled = isShuffled

        when {
            isShuffled && isValidShuffleOrder(shuffledOrder) -> {
                this.shuffledOrder = shuffledOrder
                shuffledPosition = shuffledOrder.indexOf(this.currentIndex).takeIf { it >= 0 } ?: 0
            }
            isShuffled -> rebuildShuffleOrder()
            else -> {
                this.shuffledOrder = emptyList()
                shuffledPosition = 0
            }
        }
    }

    fun replace(songs: List<Song>, startingAt index: Int) {
        this.songs = songs
        currentIndex = if (songs.isEmpty()) 0 else index.coerceIn(0, songs.size - 1)
        if (isShuffled) rebuildShuffleOrder()
    }

    fun select(index: Int): Boolean {
        if (index !in songs.indices) return false
        currentIndex = index
        alignShufflePosition()
        return true
    }

    fun move(offset: Int, wraps: Boolean): Boolean {
        val order = if (isShuffled) shuffledOrder else songs.indices.toList()
        if (order.isEmpty()) return false
        val position = if (isShuffled) shuffledPosition else currentIndex
        var destination = position + offset
        when {
            destination in order.indices -> { /* keep */ }
            wraps -> destination = if (offset > 0) 0 else order.size - 1
            else -> return false
        }
        if (isShuffled) {
            shuffledPosition = destination
            currentIndex = order[destination]
        } else {
            currentIndex = destination
        }
        return true
    }

    fun toggleShuffle() {
        isShuffled = !isShuffled
        if (isShuffled) rebuildShuffleOrder()
        else {
            shuffledOrder = emptyList()
            shuffledPosition = 0
        }
    }

    private fun rebuildShuffleOrder() {
        if (currentIndex !in songs.indices) {
            shuffledOrder = emptyList()
            shuffledPosition = 0
            return
        }
        val rest = (songs.indices - currentIndex).toMutableList()
        rest.shuffle()
        shuffledOrder = listOf(currentIndex) + rest
        shuffledPosition = 0
    }

    private fun alignShufflePosition() {
        if (!isShuffled) return
        val position = shuffledOrder.indexOf(currentIndex)
        if (position >= 0) shuffledPosition = position else rebuildShuffleOrder()
    }

    private fun isValidShuffleOrder(order: List<Int>): Boolean =
        order.size == songs.size && order.toSet() == songs.indices.toSet()
}
