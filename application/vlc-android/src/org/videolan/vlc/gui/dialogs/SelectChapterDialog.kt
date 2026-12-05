/**
 * **************************************************************************
 * PickTimeFragment.java
 * ****************************************************************************
 * Copyright © 2015 VLC authors and VideoLAN
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program; if not, write to the Free Software
 * Foundation, Inc., 51 Franklin Street, Fifth Floor, Boston MA 02110-1301, USA.
 * ***************************************************************************
 */
package org.videolan.vlc.gui.dialogs

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.widget.NestedScrollView
import androidx.databinding.DataBindingUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
import org.videolan.vlc.R
import org.videolan.vlc.databinding.ChapterListItemBinding
import org.videolan.vlc.gui.video.ChapterTimeline
import org.videolan.vlc.util.TextUtils

class SelectChapterDialog : PlaybackBottomSheetDialogFragment(), IOnChapterSelectedListener {

    companion object {

        fun newInstance(): SelectChapterDialog {
            return SelectChapterDialog()
        }
    }

    private lateinit var chapterList: RecyclerView
    private lateinit var chapterAdapter: ChapterAdapter
    private lateinit var nestedScrollView: NestedScrollView

    override fun initialFocusedView(): View = chapterList

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?,
                              savedInstanceState: Bundle?): View? {
        val view = inflater.inflate(R.layout.dialog_select_chapter, container)
        chapterList = view.findViewById(R.id.chapter_list)
        nestedScrollView = view.findViewById(R.id.chapter_nested_scroll)

        return view
    }

    private fun initChapterList() {
        val svc = playbackService ?: return
        val chapters = svc.getChapters(-1)
        if (chapters == null || chapters.size <= 1) {
            dismiss()
            return
        }

        val chapterData = ChapterTimeline.rows(
                chapters.map { it.name },
                chapters.map { it.timeOffset },
                svc.chapterIdx
        ).map { row ->
            Chapter(TextUtils.formatChapterTitle(requireActivity(), row.index + 1, row.name),
                    row.startLabel, row.isCurrent)
        }

        chapterAdapter = ChapterAdapter(chapterData, svc.chapterIdx, this)

        chapterList.layoutManager = object : LinearLayoutManager(activity, VERTICAL, false) {
            override fun onLayoutCompleted(state: RecyclerView.State?) {
                super.onLayoutCompleted(state)
                svc.chapterIdx.let { position ->
                    //we cannot scroll the recyclerview as its height is wrap_content. We scroll the nestedScrollView instead
                    findViewByPosition(position)?.apply {
                        nestedScrollView.smoothScrollTo(0, y.toInt())
                        requestFocusFromTouch()
                    }
                }
            }
        }
        ViewCompat.setNestedScrollingEnabled(chapterList, false)
        chapterList.adapter = chapterAdapter
    }

    override fun onChapterSelected(position: Int) {
        playbackService?.chapterIdx = position
        dismiss()
    }

    override fun onServiceAvailable() {
        initChapterList()
    }

    override fun onMediaChanged() {
        initChapterList()
        playbackService?.let { chapterAdapter.updateSelectedIndex(it.chapterIdx) }
        chapterList.requestLayout()
    }

    override fun getDefaultState(): Int {
        return STATE_EXPANDED
    }

    override fun needToManageOrientation(): Boolean {
        return true
    }


    data class Chapter(val name: String, val time: String, val isCurrent: Boolean)

    inner class ChapterAdapter(private val chapters: List<Chapter>, private var selectedIndex: Int, private val listener: IOnChapterSelectedListener) : RecyclerView.Adapter<ChapterViewHolder>() {

        /** The playing chapter is pulsed once, not every time it comes back from a scroll. */
        private var currentHighlighted = false

        override fun onBindViewHolder(holder: ChapterViewHolder, position: Int) {
            val chapter = chapters[position]
            holder.binding.chapter = chapter
            holder.binding.selected = selectedIndex == position
            holder.binding.executePendingBindings()
            holder.highlightCurrent(chapter.isCurrent && !currentHighlighted)
            if (chapter.isCurrent) currentHighlighted = true
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ChapterViewHolder {
            val binding = DataBindingUtil.inflate(LayoutInflater.from(parent.context), R.layout.chapter_list_item, parent, false) as ChapterListItemBinding
            return ChapterViewHolder(binding, listener)
        }

        override fun getItemCount(): Int {
            return chapters.size
        }

        fun updateSelectedIndex(newIndex: Int) {
            val oldIndex = selectedIndex
            selectedIndex = newIndex
            currentHighlighted = false
            notifyItemChanged(oldIndex)
            notifyItemChanged(newIndex)
        }
    }

    inner class ChapterViewHolder(var binding: ChapterListItemBinding, private val listener: IOnChapterSelectedListener) : RecyclerView.ViewHolder(binding.root) {

        init {
            binding.holder = this
        }

        fun onClick(@Suppress("UNUSED_PARAMETER") v: View) {
            listener.onChapterSelected(layoutPosition)
        }

        /**
         * Marks the chapter the player is in with a short pulse, on top of the highlight the
         * selected row already has, so the current chapter is found at a glance.
         */
        fun highlightCurrent(animate: Boolean) {
            itemView.animate().cancel()
            itemView.scaleX = 1f
            itemView.scaleY = 1f
            itemView.alpha = 1f
            if (!animate) return
            itemView.animate().scaleX(1.03f).scaleY(1.03f).setDuration(160L)
                    .withEndAction {
                        itemView.animate().scaleX(1f).scaleY(1f).setDuration(200L).start()
                    }
                    .start()
        }
    }
}

interface IOnChapterSelectedListener {
    fun onChapterSelected(position: Int)
}




