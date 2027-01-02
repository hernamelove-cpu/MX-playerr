package xyz.mpv.rex.ui.player.controls

import android.app.AlertDialog
import android.content.Context
import android.view.MotionEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import `is`.xyz.mpv.MPVLib

/** Stereo width and voice boost, added as labelled filters so other audio filters are left alone. */
object AudioFx {
  private const val WIDTH = "fx_width"
  private const val VOICE = "fx_voice"

  private fun prefs(context: Context) = context.getSharedPreferences("audio_fx", Context.MODE_PRIVATE)

  private fun set(label: String, filter: String?) {
    runCatching {
      if (filter == null) {
        MPVLib.command("af", "remove", "@$label")
      } else {
        // Adding with the same label replaces the earlier setting
        MPVLib.command("af", "add", "@$label:lavfi=[$filter]")
      }
    }
  }

  /** width: 0 to 10 extra steps. voice: 0 to 10 dB. */
  fun apply(context: Context) {
    val width = prefs(context).getInt("width", 0)
    val voice = prefs(context).getInt("voice", 0)
    set(WIDTH, if (width == 0) null else "extrastereo=m=${1 + width / 10.0}:c=1")
    set(VOICE, if (voice == 0) null else "equalizer=f=2500:width_type=o:width=2:g=$voice")
  }

  private fun bypass() {
    set(WIDTH, null)
    set(VOICE, null)
  }

  /** A plain Android dialog, so it stays open when the player controls hide. */
  fun show(context: Context) {
    val layout = LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      setPadding(48, 24, 48, 0)
    }

    fun slider(title: String, key: String) {
      val label = TextView(context)
      val bar = SeekBar(context).apply {
        max = 10
        progress = prefs(context).getInt(key, 0)
      }
      label.text = "$title: ${bar.progress}"
      bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(seekBar: SeekBar?, value: Int, fromUser: Boolean) {
          label.text = "$title: $value"
        }

        override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit

        override fun onStopTrackingTouch(seekBar: SeekBar?) {
          prefs(context).edit().putInt(key, bar.progress).apply()
          apply(context)
          val active = runCatching { MPVLib.getPropertyString("af") }.getOrNull().orEmpty()
          if (bar.progress > 0 && !active.contains("fx_$key")) {
            Toast.makeText(context, "This filter is not available in the player", Toast.LENGTH_LONG).show()
          }
        }
      })
      layout.addView(label)
      layout.addView(bar)
    }

    slider("Stereo width", "width")
    slider("Voice boost", "voice")

    val compare = Button(context).apply {
      text = "Hold to hear without effects"
      setOnTouchListener { view, event ->
        when (event.action) {
          MotionEvent.ACTION_DOWN -> bypass()
          MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
            apply(context)
            view.performClick()
          }
        }
        true
      }
    }
    layout.addView(compare)

    AlertDialog.Builder(context, android.R.style.Theme_DeviceDefault_Dialog_Alert)
      .setTitle("Audio FX")
      .setView(layout)
      .setPositiveButton("Done", null)
      .setNeutralButton("Reset") { _, _ ->
        prefs(context).edit().clear().apply()
        bypass()
      }
      .show()
  }
}
