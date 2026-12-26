package dev.heyner.tvhome.ask

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import dev.heyner.tvhome.R

/**
 * Pide la clave de un servicio ([EXTRA_KIND]). Usa un EditText del sistema para que funcione el teclado de la TV y
 * el del celular (app Google TV). La clave guardada nunca se vuelve a mostrar.
 */
class ApiKeyActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        val kind = if (intent.getStringExtra(EXTRA_KIND) == KeyKind.TMDB.name) KeyKind.TMDB else KeyKind.CLAUDE
        val tmdb = kind == KeyKind.TMDB
        val store = ApiKeyStore(this, kind)
        val status = label(16f, getString(if (store.hasKey()) R.string.claude_key_saved else R.string.claude_key_missing))
        val input = EditText(this).apply {
            hint = getString(if (tmdb) R.string.tmdb_key_hint else R.string.claude_key_hint)
            // Antes de inputType: después anularía el ocultado de la contraseña.
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            importantForAutofill = android.view.View.IMPORTANT_FOR_AUTOFILL_NO
            isSaveEnabled = false
        }
        val save = button(R.string.claude_key_save) {
            val key = kind.clean(input.text.toString())
            when {
                key == null -> status.setText(if (tmdb) R.string.tmdb_key_invalid else R.string.claude_key_invalid)
                store.save(key) -> { input.text.clear(); finish() }
                else -> status.setText(R.string.claude_key_save_failed)
            }
        }
        val delete = button(R.string.claude_key_delete) {
            store.clear()
            status.setText(R.string.claude_key_missing)
        }
        setContentView(
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Color.rgb(16, 18, 24))
                val h = dp(48)
                val v = dp(27)
                setPadding(h, v, h, v)
                addView(label(24f, getString(if (tmdb) R.string.tmdb_key_title else R.string.claude_key_title)))
                if (tmdb) addView(label(14f, getString(R.string.tmdb_key_help)))
                addView(label(14f, getString(R.string.claude_key_help)))
                addView(input)
                addView(save)
                addView(delete)
                addView(status)
                if (tmdb) addView(label(12f, getString(R.string.tmdb_credits)))
            },
        )
        input.requestFocus()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun label(size: Float, value: String) = TextView(this).apply {
        textSize = size
        text = value
        setTextColor(Color.WHITE)
        setPadding(0, dp(6), 0, dp(6))
    }

    private fun button(text: Int, action: () -> Unit) = Button(this).apply {
        setText(text)
        isAllCaps = false
        setOnClickListener { action() }
    }

    companion object {
        private const val EXTRA_KIND = "kind"

        fun intent(context: Context, kind: KeyKind): Intent =
            Intent(context, ApiKeyActivity::class.java).putExtra(EXTRA_KIND, kind.name)
    }
}
