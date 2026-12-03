package com.miopet.app.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext

/**
 * Speech to text (English) using the phone's own speech recogniser.
 * Returns a function: call it to open the "Speak now" window; the text arrives in [onText].
 */
@Composable
fun rememberDictation(onText: (String) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val latest by rememberUpdatedState(onText)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val t = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!t.isNullOrBlank()) latest(t)
            else Toast.makeText(ctx, "I did not hear anything. Please try again.", Toast.LENGTH_SHORT).show()
        }
    }
    return remember(launcher) {
        {
            val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak now (English)")
            }
            try {
                launcher.launch(i)
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(ctx, "Voice typing is not available on this phone. Use the microphone on your keyboard instead.", Toast.LENGTH_LONG).show()
            }
        }
    }
}
