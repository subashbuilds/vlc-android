package org.videolan.vlc.gui.dialogs

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.SeekBar
import com.google.android.material.bottomsheet.BottomSheetBehavior
import org.videolan.tools.Settings
import org.videolan.tools.readableString
import org.videolan.vlc.R
import org.videolan.vlc.databinding.DialogFastplaySpeedBinding
import kotlin.math.abs

/**
 * Picks the playback speed applied while the player is held.
 *
 * The value is stored in the same preference as the settings screen, so it is kept across
 * videos and app restarts.
 */
class FastPlaySpeedDialog : VLCBottomSheetDialogFragment() {

    private lateinit var binding: DialogFastplaySpeedBinding
    private var speed = Settings.fastplaySpeed

    override fun getDefaultState(): Int = BottomSheetBehavior.STATE_EXPANDED

    override fun needToManageOrientation(): Boolean = true

    override fun initialFocusedView(): View = binding.fastplaySpeedSeek

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        binding = DialogFastplaySpeedBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        BottomSheetBehavior.from(view.parent as View).skipCollapsed = true

        binding.fastplaySpeedSeek.progress = nearestSpeedIndex(speed)
        updateValue()
        binding.fastplaySpeedSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                speed = SPEEDS[progress]
                Settings.setFastplaySpeed(requireContext(), speed)
                updateValue()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar) {}

            override fun onStopTrackingTouch(seekBar: SeekBar) {}
        })
    }

    private fun updateValue() {
        val value = speed.readableString() + "x"
        binding.fastplaySpeedValue.text = value
        binding.fastplaySpeedSeek.contentDescription =
                getString(R.string.fastplay_speed_title) + " " + value
    }

    private fun nearestSpeedIndex(value: Float): Int {
        var index = 0
        var distance = Float.MAX_VALUE
        SPEEDS.forEachIndexed { i, candidate ->
            val delta = abs(candidate - value)
            if (delta < distance) {
                index = i
                distance = delta
            }
        }
        return index
    }

    companion object {
        private val SPEEDS = floatArrayOf(1.5f, 2f, 2.5f, 3f, 4f)
    }
}
